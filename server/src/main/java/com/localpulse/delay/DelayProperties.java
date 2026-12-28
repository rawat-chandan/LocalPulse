package com.localpulse.delay;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param url     where the delay model runs; empty turns forecasts off
 * @param key     sent along when the model can be reached from the internet; empty sends nothing
 * @param timeout how long a page may wait for it
 * @param cache   how long a forecast is reused
 * @param retry   how long to leave the model alone after it failed
 */
@ConfigurationProperties("localpulse.delay")
public record DelayProperties(String url, String key, Duration timeout, Duration cache, Duration retry) {
}
