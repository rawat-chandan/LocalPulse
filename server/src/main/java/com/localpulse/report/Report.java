package com.localpulse.report;

import java.time.Instant;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.integrity.ConsensusEngine;
import com.localpulse.integrity.ScheduleCheck;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** One claim about the railway. Several users saying the same thing share one report. */
@Entity
public class Report {

    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    private ReportType type;
    private String lineId;
    private String stationId;
    private String serviceId;
    private Integer platform;
    private Integer delayMinutes;
    private String note;
    private Integer waterLevel;
    private String claimKey;
    @Enumerated(EnumType.STRING)
    private ReportStatus status;
    @Enumerated(EnumType.STRING)
    private ScheduleCheck.Result scheduleCheck;
    private double support;
    private double oppose;
    private boolean confirmBurst;
    private boolean denyBurst;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant settledAt;
    private Instant clearedAt;

    protected Report() {
    }

    Report(NewReport input, String claimKey, ScheduleCheck.Result scheduleCheck, Instant now) {
        this.id = UUID.randomUUID();
        this.type = input.type();
        this.lineId = input.lineId();
        this.stationId = input.stationId();
        this.serviceId = input.serviceId();
        this.platform = input.platform();
        this.delayMinutes = input.delayMinutes();
        this.note = input.note() == null || input.note().isBlank() ? null : input.note().strip();
        this.waterLevel = input.waterLevel();
        this.claimKey = claimKey;
        this.status = ReportStatus.UNVERIFIED;
        this.scheduleCheck = scheduleCheck;
        this.createdAt = now;
        this.expiresAt = now.plus(input.type().lifetime());
    }

    void applyTally(ConsensusEngine.Tally tally, Instant now) {
        support = tally.support();
        oppose = tally.oppose();
        status = switch (tally.verdict()) {
            case OPEN -> ReportStatus.UNVERIFIED;
            case DISPUTED -> ReportStatus.DISPUTED;
            case VERIFIED -> ReportStatus.VERIFIED;
            case REJECTED -> ReportStatus.REJECTED;
        };
        if (status.settled()) {
            settledAt = now;
        }
    }

    void clear(Instant now) {
        status = ReportStatus.CLEARED;
        clearedAt = now;
    }

    void flagBurst(boolean confirm, boolean deny) {
        // A flag stays on, otherwise a burst could wait out the window and count after all.
        confirmBurst |= confirm;
        denyBurst |= deny;
    }

    boolean live(Instant now) {
        return expiresAt.isAfter(now) && status != ReportStatus.REJECTED && status != ReportStatus.CLEARED;
    }

    public UUID getId() {
        return id;
    }

    public ReportType getType() {
        return type;
    }

    public String getLineId() {
        return lineId;
    }

    public String getStationId() {
        return stationId;
    }

    public String getServiceId() {
        return serviceId;
    }

    public Integer getPlatform() {
        return platform;
    }

    public Integer getDelayMinutes() {
        return delayMinutes;
    }

    public String getNote() {
        return note;
    }

    public Integer getWaterLevel() {
        return waterLevel;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public ScheduleCheck.Result getScheduleCheck() {
        return scheduleCheck;
    }

    public double getSupport() {
        return support;
    }

    public double getOppose() {
        return oppose;
    }

    public boolean isConfirmBurst() {
        return confirmBurst;
    }

    public boolean isDenyBurst() {
        return denyBurst;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
