package com.localpulse.journey;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.localpulse.common.ApiException;
import com.localpulse.delay.DelayService;
import com.localpulse.delay.TrainStatusService;
import com.localpulse.network.NetworkService;
import com.localpulse.network.ServiceDay;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Which train gets there first. A fast train that is late can lose to a slow one that is not. */
@Service
public class JourneyService {

    public enum Source {
        /** commuters said so today */
        REPORTS,
        /** the delay model's guess */
        FORECAST,
        /** nothing known, so the timetable is used as it is */
        TIMETABLE
    }

    /**
     * Times are minutes of the day.
     *
     * @param delay   added to both ends of the trip: a late train is taken to stay as late as it is
     * @param arrives when it is expected at the destination, delay included
     */
    public record Option(String serviceId, String destination, boolean fast, int leaves, int arrives, int delay,
            Source source) {
    }

    private record Trip(String serviceId, String destination, boolean fast, int leaves, int arrives) {
    }

    /** A train this far behind the timetable may still be on its way here. */
    private static final int MAY_STILL_COME_MIN = 60;
    private static final int LOOK_AHEAD_MIN = 90;
    private static final int OPTIONS = 5;

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final DelayService delays;
    private final TrainStatusService statuses;
    private final Clock clock;

    public JourneyService(JdbcClient jdbc, NetworkService network, DelayService delays, TrainStatusService statuses,
            Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.delays = delays;
        this.statuses = statuses;
        this.clock = clock;
    }

    /** Trains still to leave, the one that arrives first on top. */
    public List<Option> options(String lineId, String from, String to) {
        network.requireOnLine(lineId, from);
        network.requireOnLine(lineId, to);
        if (from.equals(to)) {
            throw ApiException.badRequest("Pick another station to go to.");
        }
        int now = ServiceDay.now(clock).minute();
        List<Trip> trips = jdbc.sql("""
                select v.id as service_id, d.name as destination, v.fast, a.minute as leaves, b.minute as arrives
                from service v
                         join service_stop a on a.service_id = v.id and a.station_id = :from
                         join service_stop b on b.service_id = v.id and b.station_id = :to and b.seq > a.seq
                         join station d on d.id = v.destination
                where v.line_id = :line and a.minute between :first and :last
                """)
                .param("from", from).param("to", to).param("line", lineId)
                .param("first", now - MAY_STILL_COME_MIN).param("last", now + LOOK_AHEAD_MIN)
                .query(Trip.class).list();
        Map<String, TrainStatusService.Status> known = statuses.of(trips.stream().map(Trip::serviceId).toList());
        Map<String, DelayService.Forecast> guessed = delays.next(lineId, from).trains().stream()
                .collect(Collectors.toMap(DelayService.Forecast::serviceId, Function.identity()));
        return trips.stream()
                .filter(trip -> !cancelled(known.get(trip.serviceId())))
                .map(trip -> option(trip, known.get(trip.serviceId()), guessed.get(trip.serviceId())))
                // A guess is not enough to say that a train that was due already is still to come.
                .filter(option -> option.leaves() + (option.source() == Source.REPORTS ? option.delay() : 0) >= now)
                .sorted(Comparator.comparingInt(Option::arrives).thenComparing(Comparator.comparingInt(Option::leaves).reversed()))
                .limit(OPTIONS)
                .toList();
    }

    private static boolean cancelled(TrainStatusService.Status status) {
        return status != null && status.state() == TrainStatusService.State.CANCELLED;
    }

    private static Option option(Trip trip, TrainStatusService.Status known, DelayService.Forecast guess) {
        Source source = known != null && known.minutes() != null ? Source.REPORTS
                : guess != null ? Source.FORECAST : Source.TIMETABLE;
        int delay = switch (source) {
            case REPORTS -> known.minutes();
            case FORECAST -> guess.minutes();
            case TIMETABLE -> 0;
        };
        return new Option(trip.serviceId(), trip.destination(), trip.fast(), trip.leaves(), trip.arrives() + delay,
                delay, source);
    }
}
