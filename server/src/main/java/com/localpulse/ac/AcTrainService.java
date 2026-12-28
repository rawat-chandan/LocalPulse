package com.localpulse.ac;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.localpulse.delay.TrainStatusService;
import com.localpulse.network.NetworkService;
import com.localpulse.network.ServiceDay;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** The AC trains still to come at a station, and what commuters say about each. */
@Service
public class AcTrainService {

    public enum State {
        ON_TIME, LATE, CANCELLED,
        /** nobody said anything lately, which is not the same as on time */
        UNKNOWN
    }

    /**
     * @param minute when it is due by the timetable
     * @param late   minutes behind, or null when not known
     * @param arrives when it is expected where the person is going, lateness included, or null when they did not say
     * @param seenAt station the word came from, or null
     */
    public record AcTrain(String serviceId, String direction, String destination, boolean fast, int minute, State state,
            Integer late, Integer arrives, String seenAt, Instant at) {
    }

    private record Due(String serviceId, String direction, String destination, boolean fast, int minute, Integer arrives) {
    }

    /** What was said longer ago says little about where the train is now. */
    private static final Duration RECENT = Duration.ofMinutes(60);
    /** A train that is late by an unknown time may still turn up this long after its time. */
    private static final int OVERDUE_MIN = 15;
    private static final int VERY_LATE_MIN = 90;
    private static final int SHOWN = 8;

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final TrainStatusService statuses;
    private final Clock clock;

    public AcTrainService(JdbcClient jdbc, NetworkService network, TrainStatusService statuses, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.statuses = statuses;
        this.clock = clock;
    }

    /**
     * Trains still to come. One that was due already is only listed when people say that it is late.
     *
     * @param to where the person is going, or null for trains in both directions
     */
    public List<AcTrain> next(String lineId, String stationId, String to) {
        network.requireOnLine(lineId, stationId);
        if (to != null) {
            network.requireOnLine(lineId, to);
        }
        int now = ServiceDay.now(clock).minute();
        List<Due> trains = jdbc.sql("""
                select v.id as service_id, v.direction, d.name as destination, v.fast, t.minute, b.minute as arrives
                from service v
                         join service_stop t on t.service_id = v.id and t.station_id = :from
                         left join service_stop b on b.service_id = v.id and b.station_id = :to and b.seq > t.seq
                         join station d on d.id = v.destination
                where v.line_id = :line and v.ac and v.destination <> t.station_id and t.minute >= :since
                  and (:to::text is null or b.minute is not null)
                order by t.minute, v.id
                """).param("from", stationId).param("to", to, Types.VARCHAR).param("line", lineId)
                .param("since", now - VERY_LATE_MIN).query(Due.class).list();
        Map<String, TrainStatusService.Status> known = statuses.of(trains.stream().map(Due::serviceId).toList());
        return trains.stream()
                .map(train -> describe(train, known.get(train.serviceId())))
                .filter(train -> train.minute() + mayBeBehind(train) >= now)
                .limit(SHOWN)
                .toList();
    }

    private static int mayBeBehind(AcTrain train) {
        return train.late() != null ? train.late() : train.state() == State.LATE ? OVERDUE_MIN : 0;
    }

    private AcTrain describe(Due train, TrainStatusService.Status status) {
        if (status == null || status.at().isBefore(clock.instant().minus(RECENT))) {
            return new AcTrain(train.serviceId(), train.direction(), train.destination(), train.fast(), train.minute(),
                    State.UNKNOWN, null, train.arrives(), null, null);
        }
        return new AcTrain(train.serviceId(), train.direction(), train.destination(), train.fast(), train.minute(),
                State.valueOf(status.state().name()), status.minutes(),
                train.arrives() == null ? null : Integer.valueOf(train.arrives() + (status.minutes() == null ? 0 : status.minutes())),
                network.station(status.stationId()).name(), status.at());
    }
}
