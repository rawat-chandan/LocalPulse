package com.localpulse.delay;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.localpulse.network.ServiceDay;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What commuters said about single trains today. No forecast and no guess: a train nobody mentioned is not in the answer. */
@Service
public class TrainStatusService {

    public enum State {
        ON_TIME, LATE, CANCELLED
    }

    /**
     * @param minutes   how late, or null when nobody said how much
     * @param stationId where it was seen
     * @param at        when that was
     */
    public record Status(String serviceId, State state, Integer minutes, String stationId, Instant at) {
    }

    private record Word(String serviceId, String stationId, Instant at, int due, String kind, Integer stated) {
    }

    /** Trains a few minutes behind are what commuters call on time. */
    private static final int ON_TIME_MIN = 3;

    private final JdbcClient jdbc;
    private final Clock clock;

    public TrainStatusService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * The latest word on each train. Two things count: a confirmed report about that train, and a trusted person in it
     * saying how full it is, because then it was at that station at that minute.
     */
    @Transactional(readOnly = true)
    public Map<String, Status> of(Collection<String> serviceIds) {
        if (serviceIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                select distinct on (said.service_id) said.service_id, said.station_id, said.at, t.minute as due, said.kind, said.stated
                from (
                    (select distinct on (service_id, station_id) service_id, station_id, created_at as at, 'SEEN' as kind,
                            null::int as stated
                     from crowd_reading
                     where service_id in (:ids) and service_date = :today and established
                     order by service_id, station_id, created_at)
                    union all
                    select service_id, station_id, settled_at, type, delay_minutes
                    from report
                    where service_id in (:ids) and type in ('DELAY', 'CANCELLED') and status = 'VERIFIED' and expires_at > :now
                ) said join service_stop t on t.service_id = said.service_id and t.station_id = said.station_id
                order by said.service_id, said.at desc
                """)
                .param("ids", serviceIds).param("today", ServiceDay.now(clock).date())
                .param("now", Timestamp.from(clock.instant()))
                .query(Word.class).list().stream()
                .map(this::judge).collect(Collectors.toMap(Status::serviceId, Function.identity()));
    }

    private Status judge(Word word) {
        if (word.kind().equals("CANCELLED")) {
            return new Status(word.serviceId(), State.CANCELLED, null, word.stationId(), word.at());
        }
        Integer minutes = word.stated();
        if (word.kind().equals("SEEN")) {
            int seen = ServiceDay.at(word.at(), clock.getZone()).minute();
            minutes = Math.max(0, seen - word.due());
        }
        boolean onTime = minutes != null && minutes <= ON_TIME_MIN;
        return new Status(word.serviceId(), onTime ? State.ON_TIME : State.LATE, minutes, word.stationId(), word.at());
    }
}
