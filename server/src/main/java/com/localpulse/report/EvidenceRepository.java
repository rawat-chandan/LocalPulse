package com.localpulse.report;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface EvidenceRepository extends JpaRepository<Evidence, UUID> {

    List<Evidence> findByReportId(UUID reportId);

    List<Evidence> findByReportIdIn(Collection<UUID> reportIds);

    Optional<Evidence> findByReportIdAndUserId(UUID reportId, UUID userId);
}
