package com.localpulse.report;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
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
import com.localpulse.integrity.ConsensusEngine.Verdict;
import com.localpulse.integrity.ConsensusEngine.Vote;
import com.localpulse.integrity.ConsensusEngine;
import com.localpulse.integrity.IntegrityProperties;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.integrity.Position;
import com.localpulse.integrity.ScheduleCheck;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;
import com.localpulse.network.ServiceDay;
import com.localpulse.trust.TrustService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final Set<ReportType> PLATFORM_NEEDED = Set.of(ReportType.PLATFORM_ISSUE, ReportType.PLATFORM_CHANGE);

    private final ReportRepository reports;
    private final EvidenceRepository evidence;
    private final NetworkService network;
    private final AccountService accounts;
    private final TrustService trust;
    private final LocationCheck locationCheck;
    private final ScheduleCheck scheduleCheck;
    private final BurstDetector bursts;
    private final ConsensusEngine consensus;
    private final IntegrityProperties integrity;
    private final SightingService sightings;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReportService(ReportRepository reports, EvidenceRepository evidence, NetworkService network,
            AccountService accounts, TrustService trust, LocationCheck locationCheck, ScheduleCheck scheduleCheck,
            BurstDetector bursts, ConsensusEngine consensus, IntegrityProperties integrity, SightingService sightings, RateLimiter limiter,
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
        this.integrity = integrity;
        this.sightings = sightings;
        this.limiter = limiter;
        this.events = events;
        this.clock = clock;
    }

    /** A report written without network keeps its own time, as long as it can still matter. */
    private static Instant madeAt(NewReport input, Instant now) {
        if (input.madeAt() == null || input.madeAt().isAfter(now)) {
            // A phone clock that runs ahead must not make a report last longer.
            return now;
        }
        if (!input.madeAt().plus(input.type().lifetime()).isAfter(now)) {
            throw ApiException.badRequest("It is too old to help anyone now.");
        }
        return input.madeAt();
    }

    /** Files a report, or adds a confirmation when someone already reported the same thing. */
    @Transactional
    public ReportView submit(UUID userId, NewReport input) {
        limit(userId);
        requireComplete(input);
        Instant now = clock.instant();
        Instant madeAt = madeAt(input, now);
        ScheduleCheck.Result schedule = schedule(input, madeAt);

        lock(input.stationId(), input.type());
        String key = claimKey(input);
        if (reports.endedSince(key, madeAt)) {
            throw ApiException.conflict("Others said that this is over already.");
        }
        Report report = reports.findLiveClaim(key, now)
                .orElseGet(() -> reports.save(new Report(userId, input, key, schedule, madeAt)));
        return addEvidence(report, userId, Stance.CONFIRM, input.position(), madeAt);
    }

    private void requireComplete(NewReport input) {
        network.requireOnLine(input.lineId(), input.stationId());
        if (input.serviceId() != null && !network.train(input.serviceId()).lineId().equals(input.lineId())) {
            throw ApiException.badRequest("That train does not run on this line.");
        }
        if (input.type().deniedBySighting() && input.serviceId() == null) {
            throw ApiException.badRequest("Pick the train this report is about.");
        }
        if (input.type() == ReportType.PLATFORM_CHANGE && input.serviceId() != null) {
            network.dueMinute(input.serviceId(), input.stationId())
                    .orElseThrow(() -> ApiException.badRequest("That train does not stop at this station."));
        }
        if (PLATFORM_NEEDED.contains(input.type()) && input.platform() == null) {
            throw ApiException.badRequest("Pick the platform this report is about.");
        }
        if ((input.type() == ReportType.WATERLOGGING) != (input.waterLevel() != null)) {
            throw ApiException.badRequest("Say how high the water is, for a water report only.");
        }
    }

    private ScheduleCheck.Result schedule(NewReport input, Instant madeAt) {
        int minute = ServiceDay.at(madeAt, clock.getZone()).minute();
        return scheduleCheck.check(input.type(), input.lineId(), input.stationId(), input.serviceId(), minute);
    }

    /** Corrects a report nobody else has answered yet. Changing it later would put words into their mouths. */
    @Transactional
    public ReportView edit(UUID userId, UUID reportId, ReportEdit edit) {
        Report report = own(userId, reportId);
        Instant now = clock.instant();
        List<Evidence> given = evidence.findByReportId(reportId);
        if (given.stream().anyMatch(item -> !item.getUserId().equals(userId))) {
            throw ApiException.conflict("Others have answered this report already. You can still delete it.");
        }
        if (!report.editable(now)) {
            throw ApiException.conflict("It is too late to edit this report. Delete it and send a new one.");
        }
        NewReport input = new NewReport(report.getType(), report.getLineId(), report.getStationId(), edit.serviceId(),
                edit.platform(), edit.delayMinutes(), edit.note(), null, edit.waterLevel());
        requireComplete(input);
        String key = claimKey(input);
        if (reports.findLiveClaim(key, now).filter(other -> other != report).isPresent()) {
            throw ApiException.conflict("Somebody reported exactly that already. Delete yours and confirm theirs.");
        }
        report.say(input, key, schedule(input, report.getCreatedAt()));
        settleIfDecided(report);
        events.publishEvent(new LiveEvent(report.getLineId(), "report"));
        return view(report, userId, now);
    }

    /**
     * Takes back what the author said. When others confirmed the same, the report stays theirs. When others only denied
     * it, the report closes and costs nobody trust: a false report is gone, which is what the denials were for.
     */
    @Transactional
    public void delete(UUID userId, UUID reportId) {
        Report report = own(userId, reportId);
        if (report.getStatus().settled()) {
            throw ApiException.conflict("Others have confirmed this report, so it stays.");
        }
        List<Evidence> others = evidence.findByReportId(reportId).stream()
                .filter(item -> !item.getUserId().equals(userId)).toList();
        evidence.findByReportIdAndUserId(reportId, userId).ifPresent(evidence::delete);
        evidence.flush();
        if (others.isEmpty()) {
            reports.delete(report);
        } else {
            report.disown();
            if (others.stream().anyMatch(item -> item.getStance() == Stance.CONFIRM && item.counts())) {
                settleIfDecided(report);
            } else {
                report.clear(clock.instant());
            }
        }
        events.publishEvent(new LiveEvent(report.getLineId(), "report"));
    }

    /** Locks the topic and returns the report, if this person wrote it and it is still open. */
    private Report own(UUID userId, UUID reportId) {
        limit(userId);
        Report report = locked(reportId);
        if (!report.by(userId)) {
            throw ApiException.notFound("You have no such report.");
        }
        return report;
    }

    private Report locked(UUID reportId) {
        ReportRepository.Topic topic = reports.findTopic(reportId)
                .orElseThrow(() -> ApiException.notFound("Report not found."));
        lock(topic.stationId(), topic.type());
        // It may have been deleted while waiting for the lock.
        Report report = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report not found."));
        if (!report.live(clock.instant())) {
            throw ApiException.conflict("This report is closed.");
        }
        return report;
    }

    @Transactional
    public ReportView vote(UUID userId, UUID reportId, Stance stance, Position position) {
        limit(userId);
        Report report = locked(reportId);
        if (report.by(userId)) {
            throw ApiException.conflict("This is your own report. Edit or delete it instead.");
        }
        return addEvidence(report, userId, stance, position, clock.instant());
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
        Map<UUID, ReportView.Train> trains = trains(live);
        return live.stream()
                .map(report -> ReportView.of(report, byReport.getOrDefault(report.getId(), List.of()), viewer, now,
                        trains.get(report.getId())))
                // Until someone at the station backs it, only its author sees a report.
                .filter(view -> view.confirmations() > 0 || view.mine() != null)
                .sorted(Comparator.comparingDouble(ReportView::priority).reversed())
                .toList();
    }

    /** Who wrote a report that everybody can see now. Empty for closed ones, so nobody's past can be looked up. */
    @Transactional(readOnly = true)
    public Optional<UUID> author(UUID reportId) {
        return reports.findById(reportId)
                .filter(report -> report.live(clock.instant()))
                .filter(report -> evidence.findByReportId(reportId).stream()
                        .anyMatch(item -> item.counts() && item.getStance() == Stance.CONFIRM))
                .map(Report::getAuthorId);
    }

    /** What this person reported, closed reports included, the latest first. */
    @Transactional(readOnly = true)
    public List<ReportView> by(UUID userId) {
        Instant now = clock.instant();
        List<Report> own = reports.findTop20ByAuthorIdOrderByCreatedAtDesc(userId);
        Map<UUID, List<Evidence>> byReport = evidence.findByReportIdIn(own.stream().map(Report::getId).toList())
                .stream().collect(Collectors.groupingBy(Evidence::getReportId));
        Map<UUID, ReportView.Train> trains = trains(own);
        return own.stream()
                .map(report -> ReportView.of(report, byReport.getOrDefault(report.getId(), List.of()), userId, now,
                        trains.get(report.getId())))
                .toList();
    }

    /** Shows how the current result came about. Counts and weights only, never who said what. */
    @Transactional(readOnly = true)
    public Explanation explain(UUID reportId) {
        Report report = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report not found."));
        // Answers given after settling did not decide it.
        List<Evidence> given = evidence.findByReportId(reportId).stream()
                .filter(item -> !item.isAfterSettled()).toList();
        List<Vote> onBoard = onBoard(report);
        List<Vote> votes = countedVotes(given, onBoard);
        return new Explanation(report.getStatus(),
                explainSide(votes, given, Stance.CONFIRM, report.isConfirmBurst()),
                explainSide(votes, given, Stance.DENY, report.isDenyBurst()),
                onBoard.size(), report.getScheduleCheck() == ScheduleCheck.Result.CONTRADICTED,
                Explanation.round(report.getSupport()), Explanation.round(report.getOppose()),
                integrity.settleThreshold(), ConsensusEngine.TRUSTED_NEEDED);
    }

    private Explanation.Side explainSide(List<Vote> votes, List<Evidence> given, Stance stance, boolean burst) {
        long ignored = given.stream().filter(item -> item.getStance() == stance && !item.counts()).count();
        return Explanation.Side.of(consensus.side(votes, stance, burst), ignored, burst);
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

    private ReportView addEvidence(Report report, UUID userId, Stance stance, Position position,
            Instant seenAt) {
        AppUser user = accounts.get(userId);
        Instant now = clock.instant();
        LocationCheck.Outcome location = locationCheck.check(userId, network.station(report.getStationId()), position,
                seenAt);

        Optional<Evidence> earlier = evidence.findByReportIdAndUserId(report.getId(), userId);
        if (earlier.isPresent() && earlier.get().counts() && !location.result().counts()) {
            // An answer given at the station is not replaced by one given from elsewhere.
            throw ApiException.conflict("You already answered from the station. Go back there to change it.");
        }
        Evidence item = earlier.orElseGet(() -> new Evidence(report.getId(), userId));
        item.set(stance, trust.of(userId, user.getRole()), location, report.getStatus().settled(), now, seenAt);
        evidence.saveAndFlush(item);

        if (report.getStatus().settled()) {
            clearIfOver(report);
        } else {
            flagBurst(report, stance);
            settleIfDecided(report);
        }
        events.publishEvent(new LiveEvent(report.getLineId(), "report"));
        return view(report, userId, now);
    }

    private ReportView view(Report report, UUID viewer, Instant now) {
        return ReportView.of(report, evidence.findByReportId(report.getId()), viewer, now,
                trains(List.of(report)).get(report.getId()));
    }

    /** The train each report is about, by report. */
    private Map<UUID, ReportView.Train> trains(List<Report> about) {
        List<Report> named = about.stream().filter(report -> report.getServiceId() != null).toList();
        Map<List<String>, NetworkService.Call> calls = network
                .calls(named.stream().map(Report::getServiceId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(call -> List.of(call.serviceId(), call.stationId()), Function.identity()));
        Map<UUID, ReportView.Train> trains = new HashMap<>();
        for (Report report : named) {
            NetworkService.Call call = calls.get(List.of(report.getServiceId(), report.getStationId()));
            if (call != null) {
                trains.put(report.getId(), new ReportView.Train(call.destination(), call.due()));
            }
        }
        return trains;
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
        List<Vote> votes = countedVotes(given, onBoard(report));
        report.applyTally(consensus.tally(votes, new ConsensusEngine.Flags(report.isConfirmBurst(),
                report.isDenyBurst(), report.getScheduleCheck() == ScheduleCheck.Result.CONTRADICTED)), clock.instant());
        if (report.getStatus().settled()) {
            trust.record(report.getId(), outcomes(report, given));
        }
    }

    private List<Vote> onBoard(Report report) {
        return report.getType().deniedBySighting()
                ? sightings.denials(report.getId(), report.getServiceId(), report.getStationId()) : List.of();
    }

    private static List<Vote> countedVotes(List<Evidence> given, List<Vote> onBoard) {
        List<Vote> votes = new ArrayList<>(onBoard);
        given.stream().filter(Evidence::counts).map(Evidence::toVote).forEach(votes::add);
        return votes;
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
            report.clear(clock.instant());
        }
    }

    private void lock(String stationId, ReportType type) {
        reports.lock(stationId + "|" + type);
    }

    private void limit(UUID userId) {
        limiter.check("write:" + userId, 30, Duration.ofMinutes(10));
    }

    /** Rising water is a new claim. Merged into the old one, it would show the lower level. */
    private static String claimKey(NewReport input) {
        return Stream.of(input.type(), input.lineId(), input.stationId(), input.serviceId(), input.platform(),
                        input.waterLevel())
                .map(part -> part == null ? "-" : part.toString())
                .collect(Collectors.joining("|"));
    }
}
