package com.localpulse.integrity;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param stationRadiusM  how close a user must be to a station
 * @param maxAccuracyM    GPS readings vaguer than this are ignored
 * @param maxSpeedKmh     faster movement between two reports means a faked location
 * @param burstWindow     how far back to look for a burst
 * @param burstAccounts   distinct accounts saying the same thing within the window that make a burst
 * @param burstNewShare   share of those that must be new accounts
 * @param newAccountCap   most weight all new accounts together can add to one side of a report
 * @param settleThreshold weight lead that settles a report; kept above the cap on purpose
 */
@ConfigurationProperties("localpulse.integrity")
public record IntegrityProperties(double stationRadiusM, double maxAccuracyM, double maxSpeedKmh,
        Duration burstWindow, int burstAccounts, double burstNewShare, double newAccountCap,
        double settleThreshold) {

    public IntegrityProperties {
        if (newAccountCap >= settleThreshold) {
            throw new IllegalArgumentException("new-account-cap must stay below settle-threshold");
        }
    }
}
