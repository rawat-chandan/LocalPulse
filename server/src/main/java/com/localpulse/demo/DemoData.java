package com.localpulse.demo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import com.localpulse.auth.AppUser;
import com.localpulse.auth.Role;
import com.localpulse.auth.UserRepository;
import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.community.CommunityService;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.integrity.Position;
import com.localpulse.lost.LostService;
import com.localpulse.lost.NewItem;
import com.localpulse.network.NetworkService;
import com.localpulse.network.ServiceDay;
import com.localpulse.network.Station;
import com.localpulse.queue.NewQueueReading;
import com.localpulse.queue.QueueService;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportView;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Made-up commuters and reports, so a fresh demo has something to show. Goes through the real services. */
@Component
@Profile("demo | showcase")
class DemoData {

    private final UserRepository users;
    private final ReportService reports;
    private final CrowdService crowd;
    private final QueueService queue;
    private final NetworkService network;
    private final JdbcClient jdbc;
    private final LostService lost;
    private final CommunityService community;
    private final Clock clock;

    DemoData(UserRepository users, ReportService reports, CrowdService crowd, NetworkService network,
            JdbcClient jdbc, LostService lost, CommunityService community, QueueService queue, Clock clock) {
        this.users = users;
        this.reports = reports;
        this.crowd = crowd;
        this.network = network;
        this.jdbc = jdbc;
        this.lost = lost;
        this.community = community;
        this.queue = queue;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    void load() {
        if (!reports.feed("western", null, null).isEmpty()) {
            return;
        }
        Station dadar = network.station("dadar");
        Station andheri = network.station("andheri");
        List<UUID> dadarRegulars = regulars(4);
        List<UUID> andheriRegulars = regulars(3);

        ReportView water = report(dadarRegulars.get(0), ReportType.PLATFORM_ISSUE, "western", dadar, 6,
                "Water on the platform near the middle stairs");
        dadarRegulars.subList(1, 3).forEach(user -> reports.vote(user, water.id(), Stance.CONFIRM, at(dadar)));
        report(andheriRegulars.get(0), ReportType.PLATFORM_CHANGE, "western", andheri, 4, "Slow train moved to platform 4");

        for (int i = 0; i < 12; i++) {
            report(newcomer(), ReportType.PLATFORM_ISSUE, "western", andheri, 1, "Platform closed, do not come");
        }

        confirmed(ReportType.OTHER, "western", "borivali", "Ticket counters on the east side are shut");
        confirmed(ReportType.MEGA_BLOCK, "harbour", "kurla", "Demo block: no trains between Kurla and Vashi");
        confirmed(ReportType.OTHER, "central", "thane", "Footbridge at the Kalyan end is closed");
        water("sion", 2, "Demo: water has reached the tracks");
        report(regulars(1).getFirst(), ReportType.PLATFORM_ISSUE, "central", network.station("ghatkopar"), 1,
                "Very crowded near the metro stairs");

        // These outlast the reports, so they are still there when the app starts again a few hours later.
        if (jdbc.sql("select count(*) from app_user where nickname = 'Demo Asha'").query(Integer.class).single() == 0) {
            ranked("Demo Asha", 9, 0);
            ranked("Demo Imran", 8, 1);
            ranked("Demo Kavya", 5, 0);
            ranked("Demo Joseph", 4, 1);
            things();
        }

        dadarRegulars.subList(0, 3).forEach(user -> queue.add(user, "dadar", new NewQueueReading(3, at(dadar))));

        int minute = ServiceDay.now(clock).minute();
        network.departures("western", "dadar", minute, NetworkService.NEXT_TRAINS).stream()
                .filter(NetworkService.Departure::ac).findFirst()
                .ifPresent(train -> dadarRegulars.subList(0, 2).forEach(user -> reports.submit(user, new NewReport(
                        ReportType.DELAY, "western", "dadar", train.serviceId(), null, 12, "Demo: held at Mahim", at(dadar)))));
        network.departures("western", "dadar", minute - 5, 2).stream()
                .filter(train -> train.minute() <= minute + 10)
                .forEach(train -> {
                    int[] levels = {4, 3, 2, 3, 4, 4, 3, 2, 3, 2, 3, 1};
                    for (int coach = 1; coach <= levels.length; coach++) {
                        // Four people, in coaches 2, 5, 8 and 11.
                        int group = (coach - 1) / 3;
                        crowd.add(dadarRegulars.get(group), new NewReading(train.serviceId(), "dadar", coach,
                                levels[coach - 1], at(dadar), group * 3 + 2));
                    }
                });
    }

    private void things() {
        item(LostService.Kind.FOUND, LostService.Category.UMBRELLA, "western", "dadar", 4, "Black umbrella on the luggage rack");
        item(LostService.Kind.LOST, LostService.Category.BAG, "western", "andheri", 7, "Blue lunch bag with a steel tiffin");
        item(LostService.Kind.FOUND, LostService.Category.DOCUMENTS, "central", "thane", null, "College ID card");
    }

    /** Empties everything people wrote. The network and the timetable stay. */
    @Transactional
    public void clear() {
        jdbc.sql("truncate app_user, report cascade").update();
    }

    /** A made-up month of results, so the leaderboard is not empty. */
    private void ranked(String nickname, int right, int wrong) {
        UUID user = newcomer();
        community.setNickname(user, nickname);
        for (int i = 0; i < right + wrong; i++) {
            jdbc.sql("insert into trust_event values (?, ?, ?, ?, ?, ?)")
                    .params(UUID.randomUUID(), user, UUID.randomUUID(), i < right ? "CORRECT" : "WRONG", i < right ? 1 : 2,
                            Timestamp.from(clock.instant().minus(Duration.ofDays(i))))
                    .update();
        }
    }

    private void item(LostService.Kind kind, LostService.Category category, String line, String station, Integer coach,
            String description) {
        lost.post(newcomer(), new NewItem(kind, category, line, station, coach, LocalDate.now(clock), description));
    }

    private void confirmed(ReportType type, String line, String stationId, String note) {
        Station station = network.station(stationId);
        List<UUID> locals = regulars(3);
        ReportView report = report(locals.getFirst(), type, line, station, null, note);
        locals.subList(1, 3).forEach(user -> reports.vote(user, report.id(), Stance.CONFIRM, at(station)));
    }

    private void water(String stationId, int level, String note) {
        Station station = network.station(stationId);
        regulars(2).forEach(user -> reports.submit(user, new NewReport(ReportType.WATERLOGGING, "central", stationId, null,
                null, null, note, at(station), level)));
    }

    private ReportView report(UUID user, ReportType type, String line, Station station, Integer platform, String note) {
        return reports.submit(user,
                new NewReport(type, line, station.id(), null, platform, null, note, at(station)));
    }

    private List<UUID> regulars(int count) {
        return IntStream.range(0, count).mapToObj(i -> {
            UUID id = newcomer();
            jdbc.sql("insert into trust_profile (user_id, correct, wrong, updated_at) values (?, ?, 0, ?)")
                    .params(id, 20 + 5 * i, Timestamp.from(clock.instant())).update();
            return id;
        }).toList();
    }

    private UUID newcomer() {
        return users.save(new AppUser("demo-" + UUID.randomUUID(), Role.COMMUTER, clock.instant())).getId();
    }

    private static Position at(Station station) {
        return new Position(station.lat(), station.lon(), 20);
    }
}
