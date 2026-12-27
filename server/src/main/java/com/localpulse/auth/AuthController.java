package com.localpulse.auth;

import java.util.Map;

import com.localpulse.common.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuthController {

    private static final String INDIAN_MOBILE = "\\+91[6-9]\\d{9}";

    private final OtpService otp;
    private final AccountService accounts;
    private final TokenService tokens;
    private final boolean demo;
    private final boolean showcase;

    AuthController(OtpService otp, AccountService accounts, TokenService tokens, Environment environment) {
        this.otp = otp;
        this.accounts = accounts;
        this.tokens = tokens;
        this.demo = environment.acceptsProfiles(Profiles.of("demo"));
        this.showcase = environment.acceptsProfiles(Profiles.of("showcase"));
        if (demo && showcase) {
            // Demo secrets are public and demo codes are shown on screen.
            throw new IllegalStateException("Use the demo profile at home or the showcase profile online, never both.");
        }
    }

    record OtpRequest(@NotNull @Pattern(regexp = INDIAN_MOBILE, message = "must look like +919876543210") String phone) {
    }

    record VerifyRequest(@NotNull @Pattern(regexp = INDIAN_MOBILE) String phone,
            @NotNull @Pattern(regexp = "\\d{6}") String code) {
    }

    record Token(String token) {
    }

    @GetMapping("/api/config")
    Map<String, Object> config() {
        return Map.of("demo", demo || showcase, "guests", showcase);
    }

    @PostMapping("/api/auth/otp")
    Map<String, Object> requestOtp(@Valid @RequestBody OtpRequest body, HttpServletRequest request) {
        if (showcase) {
            throw ApiException.badRequest("This is a showcase. Continue as a guest instead.");
        }
        String code = otp.issue(body.phone(), request.getRemoteAddr());
        return demo ? Map.of("sent", true, "demoCode", code) : Map.of("sent", true);
    }

    @PostMapping("/api/auth/verify")
    Token verify(@Valid @RequestBody VerifyRequest body) {
        otp.verify(body.phone(), body.code());
        return new Token(tokens.issue(accounts.signIn(body.phone())));
    }
}
