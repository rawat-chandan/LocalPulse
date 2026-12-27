package com.localpulse.common;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Fixed-window limiter. The script keeps INCR and EXPIRE atomic, so a key can never lose its expiry. */
@Component
public class RateLimiter {

    private static final RedisScript<Long> HIT = RedisScript.of("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void check(String key, int limit, Duration window) {
        Long hits = redis.execute(HIT, List.of("rate:" + key), String.valueOf(window.toMillis()));
        if (hits != null && hits > limit) {
            throw ApiException.tooMany("Too many requests. Please try again later.");
        }
    }
}
