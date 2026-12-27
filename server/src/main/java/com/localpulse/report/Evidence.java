package com.localpulse.report;

import java.time.Instant;
import java.util.UUID;

import com.localpulse.common.Stance;
import com.localpulse.integrity.ConsensusEngine;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.trust.Trust;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** What one user says about one report, with the weight they had when they said it. */
@Entity
public class Evidence {

    @Id
    private UUID id;
    private UUID reportId;
    private UUID userId;
    @Enumerated(EnumType.STRING)
    private Stance stance;
    private double weight;
    private boolean established;
    private boolean moderator;
    @Enumerated(EnumType.STRING)
    private LocationCheck.Result locationCheck;
    @Column(name = "distance_m")
    private Integer distanceM;
    private boolean afterSettled;
    private Instant createdAt;
    private Instant seenAt;

    protected Evidence() {
    }

    Evidence(UUID reportId, UUID userId) {
        this.id = UUID.randomUUID();
        this.reportId = reportId;
        this.userId = userId;
    }

    void set(Stance stance, Trust trust, LocationCheck.Outcome location, boolean afterSettled, Instant now,
            Instant seenAt) {
        this.stance = stance;
        this.weight = trust.weight();
        this.established = trust.established();
        this.moderator = trust.moderator();
        this.locationCheck = location.result();
        this.distanceM = location.distanceM();
        this.afterSettled = afterSettled;
        this.createdAt = now;
        this.seenAt = seenAt;
    }

    boolean counts() {
        return locationCheck.counts();
    }

    ConsensusEngine.Vote toVote() {
        return new ConsensusEngine.Vote(stance, weight, established, moderator);
    }

    public UUID getReportId() {
        return reportId;
    }

    public UUID getUserId() {
        return userId;
    }

    public Stance getStance() {
        return stance;
    }

    public LocationCheck.Result getLocationCheck() {
        return locationCheck;
    }

    public boolean isAfterSettled() {
        return afterSettled;
    }
}
