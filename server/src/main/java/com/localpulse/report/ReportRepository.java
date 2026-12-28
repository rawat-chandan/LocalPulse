package com.localpulse.report;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.localpulse.common.ReportType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReportRepository extends JpaRepository<Report, UUID> {

    /** The parts of a report that never change, so they are safe to read before taking the lock. */
    record Topic(String stationId, ReportType type) {
    }

    List<Report> findTop20ByAuthorIdOrderByCreatedAtDesc(UUID authorId);

    @Query("select new com.localpulse.report.ReportRepository$Topic(r.stationId, r.type) from Report r where r.id = :id")
    Optional<Topic> findTopic(UUID id);

    @Query("""
            select r from Report r where r.claimKey = :claimKey and r.expiresAt > :now
            and r.status not in (com.localpulse.report.ReportStatus.REJECTED, com.localpulse.report.ReportStatus.CLEARED)
            """)
    Optional<Report> findLiveClaim(String claimKey, Instant now);

    /** Whether commuters closed this claim after the given moment. */
    @Query("""
            select count(r) > 0 from Report r where r.claimKey = :claimKey and (r.clearedAt > :moment
            or (r.status = com.localpulse.report.ReportStatus.REJECTED and r.settledAt > :moment))
            """)
    boolean endedSince(String claimKey, Instant moment);

    @Query("""
            select r from Report r where r.stationId = :stationId and r.type = :type and r.expiresAt > :now
            and r.settledAt is null
            """)
    List<Report> findOpen(String stationId, ReportType type, Instant now);

    @Query("""
            select r from Report r where r.serviceId = :serviceId and r.stationId = :stationId and r.type = :type
            and r.expiresAt > :now and r.settledAt is null
            """)
    List<Report> findOpenForTrain(String serviceId, String stationId, ReportType type, Instant now);

    @Query("""
            select r from Report r where r.lineId = :lineId and r.expiresAt > :now
            and r.status not in (com.localpulse.report.ReportStatus.REJECTED, com.localpulse.report.ReportStatus.CLEARED)
            """)
    List<Report> findLive(String lineId, Instant now);

    /** Serialises everything said about one topic, across all app instances, until the transaction ends. */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtextextended(:topic, 0))) locked", nativeQuery = true)
    Integer lock(String topic);
}
