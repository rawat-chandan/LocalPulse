package com.localpulse.common;

import java.time.Duration;

/** How serious each kind of report is, and how long it stays relevant. */
public enum ReportType {
    MEGA_BLOCK(1.0, Duration.ofHours(6), false),
    WATERLOGGING(0.95, Duration.ofHours(3), false),
    CANCELLED(0.9, Duration.ofMinutes(60), true),
    TRAIN_NOT_ARRIVED(0.8, Duration.ofMinutes(45), true),
    DELAY(0.7, Duration.ofMinutes(45), true),
    PLATFORM_CHANGE(0.7, Duration.ofMinutes(30), false),
    PLATFORM_ISSUE(0.6, Duration.ofHours(3), false),
    OTHER(0.4, Duration.ofMinutes(60), false);

    private final double severity;
    private final Duration lifetime;
    private final boolean aboutTrains;

    ReportType(double severity, Duration lifetime, boolean aboutTrains) {
        this.severity = severity;
        this.lifetime = lifetime;
        this.aboutTrains = aboutTrains;
    }

    public double severity() {
        return severity;
    }

    public Duration lifetime() {
        return lifetime;
    }

    /** True when the timetable can say something about the claim. It lists no mega blocks. */
    public boolean aboutTrains() {
        return aboutTrains;
    }

    /** True when the claim fails as soon as someone is seen on board the train. */
    public boolean deniedBySighting() {
        return this == CANCELLED || this == TRAIN_NOT_ARRIVED;
    }
}
