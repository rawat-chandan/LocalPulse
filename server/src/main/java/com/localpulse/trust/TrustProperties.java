package com.localpulse.trust;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param newAccountWeight   weight of an account with no history
 * @param confidenceConstant how many settled reports it takes to reach half of full confidence
 * @param wrongPenalty       how many correct reports one wrong report cancels
 * @param burstPenalty       the same, for a wrong report that was part of a coordinated burst
 * @param halfLife           how long until old history counts half
 * @param dailyCreditLimit   most correct reports credited per user in 24 hours, so trust cannot be farmed fast
 * @param establishedWeight  weight from which an account stops being treated as new
 */
@ConfigurationProperties("localpulse.trust")
public record TrustProperties(double newAccountWeight, double confidenceConstant, double wrongPenalty,
        double burstPenalty, Duration halfLife, int dailyCreditLimit, double establishedWeight) {
}
