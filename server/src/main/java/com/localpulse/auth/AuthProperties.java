package com.localpulse.auth;

import java.time.Duration;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("localpulse.auth")
public record AuthProperties(
        @Size(min = 32, message = "set JWT_SECRET to at least 32 characters") String jwtSecret,
        @NotBlank(message = "set PHONE_PEPPER") String phonePepper,
        Duration tokenTtl,
        Duration otpTtl,
        List<String> moderatorPhones) {
}
