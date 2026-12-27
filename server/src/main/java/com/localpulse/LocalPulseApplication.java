package com.localpulse;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LocalPulseApplication {

    public static void main(String[] args) {
        SpringApplication.run(LocalPulseApplication.class, args);
    }

    /** Everything that needs the time takes this clock, so tests can move it. */
    @Bean
    Clock clock(@Value("${localpulse.zone}") ZoneId zone) {
        return Clock.system(zone);
    }
}
