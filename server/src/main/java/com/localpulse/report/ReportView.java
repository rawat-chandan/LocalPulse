package com.localpulse.report;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.integrity.ScheduleCheck;

/**
 * @param credibility 0 to 100, from the trust weight on each side
 * @param suspicious  many new accounts said this at the same moment
 * @param mine        what the signed-in user said, if anything
 * @param train       the train it is about, or null when it is about all of them
 */
public record ReportView(UUID id, ReportType type, String lineId, String stationId, String serviceId,
        Integer platform, Integer delayMinutes, String note, Integer waterLevel, ReportStatus status, int credibility,
        double priority, int confirmations, int denials, boolean suspicious, ScheduleCheck.Result scheduleCheck,
        Instant createdAt, Instant expiresAt, Mine mine, Train train) {

    public record Mine(Stance stance, boolean counted, LocationCheck.Result locationCheck) {
    }

    /** @param due its minute of the day at this station */
    public record Train(String destination, int due) {
    }

    static ReportView of(Report report, List<Evidence> evidence, UUID viewer, Instant now, Train train) {
        return new ReportView(report.getId(), report.getType(), report.getLineId(), report.getStationId(),
                report.getServiceId(), report.getPlatform(), report.getDelayMinutes(), report.getNote(), report.getWaterLevel(),
                report.getStatus(), (int) Math.round(Ranking.credibility(report) * 100), Ranking.priority(report, now),
                count(evidence, Stance.CONFIRM), count(evidence, Stance.DENY), report.isConfirmBurst(),
                report.getScheduleCheck(), report.getCreatedAt(), report.getExpiresAt(),
                evidence.stream().filter(item -> item.getUserId().equals(viewer)).findFirst()
                        .map(item -> new Mine(item.getStance(), item.counts(), item.getLocationCheck()))
                        .orElse(null),
                train);
    }

    private static int count(List<Evidence> evidence, Stance stance) {
        return (int) evidence.stream().filter(item -> item.counts() && item.getStance() == stance).count();
    }
}
