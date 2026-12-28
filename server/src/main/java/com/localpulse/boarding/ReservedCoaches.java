package com.localpulse.boarding;

import java.util.List;
import java.util.stream.Collectors;

import com.localpulse.network.NetworkService;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Where on a platform the ladies and disabled coaches stop, so nobody has to run along the train. */
@Service
public class ReservedCoaches {

    public enum Kind {
        LADIES, DISABLED
    }

    /**
     * @param coach counted from the city end
     * @param exit  id of the closest exit
     * @param walk  coaches between that exit and this one, 0 when it stops right there
     */
    public record Spot(Kind kind, int coach, String exit, int walk) {
    }

    /**
     * @param cityEnd last station towards the city. Coach 1 is always at this end, because trains do not turn round
     * @param farEnd  last station the other way
     */
    public record PlatformGuide(int cars, String cityEnd, String farEnd, List<BoardingService.Exit> exits, List<Spot> spots) {
    }

    private static final int CARS = 12;

    private final JdbcClient jdbc;
    private final NetworkService network;

    public ReservedCoaches(JdbcClient jdbc, NetworkService network) {
        this.jdbc = jdbc;
        this.network = network;
    }

    @Transactional(readOnly = true)
    public PlatformGuide at(String lineId, String stationId) {
        NetworkService.Line line = network.line(lineId);
        network.requireOnLine(lineId, stationId);
        List<BoardingService.Exit> exits = jdbc.sql("select id, name, coach from station_exit where station_id = ? order by coach")
                .param(stationId).query(BoardingService.Exit.class).list();
        List<Spot> spots = jdbc.sql("""
                select r.kind, r.coach, e.id as exit, abs(e.coach - r.coach) as walk
                from (select kind, position as coach from coach_layout where cars = :cars and kind = 'LADIES'
                      union all
                      select kind, coach from reserved_compartment where cars = :cars) r
                         cross join lateral (select id, coach from station_exit where station_id = :station
                                             order by abs(coach - r.coach), coach limit 1) e
                order by r.coach
                """).param("cars", CARS).param("station", stationId).query(Spot.class).list();
        // Before a fork, trains to both branches leave from here.
        String farEnd = line.routes().stream().filter(route -> route.stream().anyMatch(stop -> stop.id().equals(stationId)))
                .map(route -> route.getLast().name()).collect(Collectors.joining(" or "));
        return new PlatformGuide(CARS, line.stations().getFirst().name(), farEnd, exits, spots);
    }
}
