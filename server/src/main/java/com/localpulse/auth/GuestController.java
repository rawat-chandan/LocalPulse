package com.localpulse.auth;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import com.localpulse.common.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in for the public showcase. Showing codes on screen there would let anyone in as any number, so nobody types a
 * number at all. Each guest is a new account, with the weight of a new account.
 */
@RestController
@Profile("showcase")
class GuestController {

    private final UserRepository users;
    private final TokenService tokens;
    private final RateLimiter limiter;
    private final Clock clock;

    GuestController(UserRepository users, TokenService tokens, RateLimiter limiter, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.limiter = limiter;
        this.clock = clock;
    }

    @PostMapping("/api/auth/guest")
    AuthController.Token guest(HttpServletRequest request) {
        limiter.check("guest:" + request.getRemoteAddr(), 10, Duration.ofHours(1));
        return new AuthController.Token(tokens.issue(
                users.save(new AppUser("guest-" + UUID.randomUUID(), Role.COMMUTER, clock.instant()))));
    }
}
