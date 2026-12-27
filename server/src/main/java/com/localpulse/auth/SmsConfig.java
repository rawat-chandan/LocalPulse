package com.localpulse.auth;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
class SmsConfig {

    /** Demo only: writes the code to the log. Without the demo profile, startup fails until a real sender exists. */
    @Bean
    @Profile("demo")
    @ConditionalOnMissingBean
    OtpSender loggingOtpSender() {
        return (phone, code) -> LoggerFactory.getLogger(OtpSender.class).info("Demo OTP is {}", code);
    }

    /** The showcase has guests instead of phone numbers. */
    @Bean
    @Profile("showcase & !demo")
    @ConditionalOnMissingBean
    OtpSender noOtpSender() {
        return (phone, code) -> {
            throw new IllegalStateException("The showcase sends no codes.");
        };
    }
}
