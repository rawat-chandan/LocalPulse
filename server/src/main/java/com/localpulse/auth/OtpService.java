package com.localpulse.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;

import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
public class OtpService {

    private static final int MAX_ATTEMPTS = 5;

    /** Returns the stored hash, or nil once the attempts are used up. */
    private static final RedisScript<String> READ_WITH_ATTEMPT = RedisScript.of("""
            local hash = redis.call('HGET', KEYS[1], 'hash')
            if not hash then return nil end
            if redis.call('HINCRBY', KEYS[1], 'attempts', 1) > tonumber(ARGV[1]) then
                redis.call('DEL', KEYS[1])
                return nil
            end
            return hash
            """, String.class);

    private static final RedisScript<Long> STORE = RedisScript.of("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'hash', ARGV[1], 'attempts', 0)
            return redis.call('PEXPIRE', KEYS[1], ARGV[2])
            """, Long.class);

    private final SecureRandom random = new SecureRandom();
    private final StringRedisTemplate redis;
    private final RateLimiter limiter;
    private final PhoneHasher hasher;
    private final OtpSender sender;
    private final AuthProperties properties;

    public OtpService(StringRedisTemplate redis, RateLimiter limiter, PhoneHasher hasher, OtpSender sender,
            AuthProperties properties) {
        this.redis = redis;
        this.limiter = limiter;
        this.hasher = hasher;
        this.sender = sender;
        this.properties = properties;
    }

    public String issue(String phone, String clientIp) {
        String phoneHash = hasher.hash(phone);
        limiter.check("otp:ip:" + clientIp, 20, Duration.ofHours(1));
        limiter.check("otp:phone:" + phoneHash, 3, Duration.ofMinutes(10));

        String code = "%06d".formatted(random.nextInt(1_000_000));
        redis.execute(STORE, List.of(key(phoneHash)), hasher.hash(phone + ":" + code),
                String.valueOf(properties.otpTtl().toMillis()));
        sender.send(phone, code);
        return code;
    }

    public void verify(String phone, String code) {
        String key = key(hasher.hash(phone));
        String expected = redis.execute(READ_WITH_ATTEMPT, List.of(key), String.valueOf(MAX_ATTEMPTS));
        boolean matches = expected != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                hasher.hash(phone + ":" + code).getBytes(StandardCharsets.UTF_8));
        // The delete decides the winner when the same code is submitted twice at once.
        if (!matches || !Boolean.TRUE.equals(redis.delete(key))) {
            throw ApiException.badRequest("That code is wrong or has expired.");
        }
    }

    private static String key(String phoneHash) {
        return "otp:" + phoneHash;
    }
}
