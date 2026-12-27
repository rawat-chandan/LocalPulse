package com.localpulse.report;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.localpulse.auth.AccountService;
import com.localpulse.auth.AppUser;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.crowd.SightingService;
import com.localpulse.crowd.TrainSeen;
import com.localpulse.integrity.BurstDetector;
import com.localpulse.integrity.ConsensusEngine;
import com.localpulse.integrity.ConsensusEngine.Verdict;
import com.localpulse.integrity.ConsensusEngine.Vote;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.integrity.Position;
import com.localpulse.integrity.ScheduleCheck;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;
import com.localpulse.trust.TrustService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final ReportRepository reports;
    private final EvidenceRepository evidence;
    private final NetworkService network;
    private final AccountService accounts;
    private final TrustService trust;
    private final LocationCheck locationCheck;
    private final ScheduleCheck scheduleCheck;
    private final BurstDetector bursts;
    private final ConsensusEngine consensus;
    private final SightingService sightings;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReportService(ReportRepository reports, EvidenceRepository evidence, NetworkService network,
            AccountService accounts, TrustService trust, LocationCheck locationCheck, ScheduleCheck scheduleCheck,
            BurstDetector bursts, ConsensusEngine consensus, SightingService sightings, RateLimiter limiter,
            ApplicationEventPublisher events, Clock clock) {
        this.reports = reports;
        this.evidence = evidence;
        this.network = network;
        this.accounts = accounts;
        this.trust = trust;
        this.locationCheck = locationCheck;
        this.scheduleCheck = scheduleCheck;
        this.bursts = bursts;
        this.consensus = consensus;
        this.sightings = sightings;
        this.limiter = limiter;
        this.events = events;
        this.clock = clock;
    }

    /** Files a report, or adds a confirmation when someone already reported the same thing. */
    @Transactional
    public ReportView submit(UUID userId, NewReport input) {
        limit(userId);
        network.requireOnLine(input.lineId(), input.stationId());
        if (input.serviceId() != null && !network.train(input.serviceId()).lineId().equals(input.lineId())) {
            throw ApiException.badRequest("That train does not run on this line.");
        }
        if (input.type().deniedBySighting() && input.serviceId() == null) {
            throw ApiException.badRequest("Pick the train this report is about.");
        }
        if (input.type() == ReportType.PLATFORM_ISSUE && input.platform() == null) {
            throw ApiException.badRequest("Pick the platform this report is about.");
        }
        int minute = LocalTime.now(clock).toSecondOfDay() / 60;
        ScheduleCheck.Result schedule = scheduleCheck.check(input.type(), input.lineId(), input.stationId(),
                input.serviceId(), minute);

        lock(input.stationId(), input.type());
        Instant now = clock.instant();
        String key = claimKey(input);
        Report report = reports.findLiveClaim(key, now)
                .orElseGet(() -> reports.save(new Report(input, key, schedule, now)));
        return addEvidence(report, userId, Stance.CONFIRM, input.position());
    }

    @Transactional
    public ReportView vote(UUID userId, UUID reportId, Stance stance, Position position) {
        limit(userId);
        ReportRepository.Topic topic = reports.findTopic(reportId)
                .orElseThrow(() -> ApiException.notFound("Report not found."));
        lock(topic.stationId(), topic.type());
        Report report = reports.findById(reportId).orElseThrow();
        if (!report.live(clock.instant())) {
            throw ApiException.conflict("This report is closed.");
        }
        return addEvidence(report, userId, stance, position);
    }

    @Transactional(readOnly = true)
    public List<ReportView> feed(String lineId, String stationId, UUID viewer) {
        Instant now = clock.instant();
        List<Report> live = reports.findLive(lineId, now).stream()
                .filter(report -> stationId == null || report.getStationId().equals(stationId)
                        || report.getType() == ReportType.MEGA_BLOCK)
                .toList();
        Map<UUID, List<Evidence>> byReport = evidence.findByReportIdIn(live.stream().map(Report::getId).toList())
                .stream().collect(Collectors.groupingBy(Evidence::getReportId));
        return live.stream()
                .map(report -> ReportView.of(report, byReport.getOrDefault(report.getId(), List.of()), viewer, now))
                // Until someone at the station backs it, only its author sees a report.
                .filter(view -> view.confirmations() > 0 || view.mine() != null)
                .sorted(Comparator.comparingDouble(ReportView::priority).reversed())
                .toList();
    }

    /** A crowd reading from the train is evidence against reports that it never came. */
    @EventListener
    @Transactional
    public void onTrainSeen(TrainSeen seen) {
        List<ReportType> types = Stream.of(ReportType.values()).filter(ReportType::deniedBySighting).toList();
        // Take every topic lock before settling anything, so lock order is always topics first, then trust.
        types.forEach(type -> lock(seen.stationId(), type));
        types.stream()
                .flatMap(type -> reports.findOpenForTrain(seen.serviceId(), seen.stationId(), type,
                        clock.instant()).stream())
                .forEach(this::settleIfDecided);
    }

    private ReportView addEvidence(Report report, UUID userId, Stance stance, Position position) {
        AppUser user = accounts.get(userId);
        Instant now = clock.instant();
        LocationCheck.Outcome location = locationCheck.check(userId, network.station(report.getStationId()), position);

        Optional<Evidence> earlier = evidence.findByReportIdAndUserId(report.getId(), userId);
        if (earlier.isPresent() && earlier.get().counts() && !location.result().counts()) {
            // An answer given at the station is not replaced by one given from elsewhere.
            throw ApiException.conflict("You already answered from the station. Go back there to change it.");
        }
        Evidence item = earlier.orElseGet(() -> new Evidence(report.getId(), userId));
        item.set(stance, trust.of(userId, user.getRole()), location, report.getStatus().settled(), now);
        evidence.saveAndFlush(item);

        if (report.getStatus().settled()) {
            clearIfOver(report);
        } else {
            flagBurst(report, stance);
            settleIfDecided(report);
        }
        events.publishEvent(new LiveEvent(report.getLineId(), "report"));
        return ReportView.of(report, evidence.findByReportId(report.getId()), userId, now);
    }

    /** A burst taints every open report of that type at the station, not only the one that tipped it over. */
    private void flagBurst(Report current, Stance stance) {
        if (!bursts.detect(current.getStationId(), current.getType(), stance)) {
            return;
        }
        for (Report report : reports.findOpen(current.getStationId(), current.getType(), clock.instant())) {
            report.flagBurst(stance == Stance.CONFIRM, stance == Stance.DENY);
            if (report != current) {
                settleIfDecided(report);
            }
        }
    }

    private void settleIfDecided(Report report) {
        List<Evidence> given = evidence.findByReportId(report.getId());
        List<Vote> votes = new ArrayList<>(given.stream().filter(Evidence::counts).map(Evidence::toVote).toList());
        if (report.getType().deniedBySighting()) {
            votes.addAll(sightings.denials(report.getId(), report.getServiceId(), report.getStationId()));
        }
        report.applyTally(consensus.tally(votes, new ConsensusEngine.Flags(report.isConfirmBurst(),
                report.isDenyBurst(), report.getScheduleCheck() == ScheduleCheck.Result.CONTRADICTED)), clock.instant());
        if (report.getStatus().settled()) {
            trust.record(report.getId(), outcomes(report, given));
        }
    }

    /**
     * Being right only earns trust when the user was at the station. Being wrong always costs,
     * so spreading fakes from home is not free.
     */
    private static List<TrustService.Outcome> outcomes(Report report, List<Evidence> given) {
        Stance truth = report.getStatus() == ReportStatus.VERIFIED ? Stance.CONFIRM : Stance.DENY;
        return given.stream()
                .filter(item -> item.getStance() != truth || item.counts())
                .map(item -> new TrustService.Outcome(item.getUserId(), item.getStance() == truth,
                        item.getStance() == Stance.CONFIRM ? report.isConfirmBurst() : report.isDenyBurst()))
                .toList();
    }

    /** After a report is verified, denials mean "it is over now". They close it and move nobody's trust. */
    private void clearIfOver(Report report) {
        List<Vote> votes = evidence.findByReportId(report.getId()).stream()
                .filter(item -> item.isAfterSettled() && item.counts()).map(Evidence::toVote).toList();
        if (consensus.tally(votes, ConsensusEngine.Flags.NONE).verdict() == Verdict.REJECTED) {
            report.clear();
        }
    }

    private void lock(String stationId, ReportType type) {
        reports.lock(stationId + "|" + type);
    }

    private void limit(UUID userId) {
        limiter.check("write:" + userId, 30, Duration.ofMinutes(10));
    }

    private static String claimKey(NewReport input) {
        return Stream.of(input.type(), input.lineId(), input.stationId(), input.serviceId(), input.platform())
                .map(part -> part == null ? "-" : part.toString())
                .collect(Collectors.joining("|"));
    }
}
