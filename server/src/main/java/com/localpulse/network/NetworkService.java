package com.localpulse.network;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.localpulse.common.ApiException;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Read-only view of lines, stations and the timetable. */
@Service
public class NetworkService {

    /** Enough for the next hour and a half with fast and slow trains in both directions. */
    public static final int NEXT_TRAINS = 32;

    /** @param branch the branch it is on, or null on the stretch that all trains of the line share */
    public record Stop(String id, String name, String nameMr, double lat, double lon, String branch) {
    }

    /** @param stations from the city outwards, one branch after the other */
    public record Line(String id, String name, String color, List<Stop> stations) {

        /** Every way through the line, from the city to the end of a branch. */
        public List<List<Stop>> routes() {
            List<String> branches = stations.stream().map(Stop::branch).filter(Objects::nonNull).distinct().toList();
            return branches.isEmpty() ? List.of(stations) : branches.stream()
                    .map(branch -> stations.stream()
                            .filter(stop -> stop.branch() == null || stop.branch().equals(branch)).toList())
                    .toList();
        }
    }

    public record Train(String id, String lineId, String direction, String destination, int cars) {
    }

    public record Departure(String serviceId, String direction, String destination, int cars, boolean fast, boolean ac, int minute) {
    }

    /** A train at one station, as people name it: "the 10:17 to Virar". */
    public record Call(String serviceId, String stationId, String destination, int due) {
    }

    public record Coach(int position, String kind) {
    }

    private final JdbcClient jdbc;

    public NetworkService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Line> lines() {
        Map<String, List<Stop>> stations = new LinkedHashMap<>();
        jdbc.sql("""
                select ls.line_id, s.id, s.name, s.name_mr, s.lat, s.lon, ls.branch
                from line_station ls join station s on s.id = ls.station_id order by ls.line_id, ls.seq
                """)
                .query(rs -> {
                    stations.computeIfAbsent(rs.getString("line_id"), id -> new ArrayList<>())
                            .add(new Stop(rs.getString("id"), rs.getString("name"), rs.getString("name_mr"),
                                    rs.getDouble("lat"), rs.getDouble("lon"), rs.getString("branch")));
                });
        return jdbc.sql("select id, name, color from line order by seq")
                .query((rs, row) -> new Line(rs.getString("id"), rs.getString("name"), rs.getString("color"),
                        stations.getOrDefault(rs.getString("id"), List.of())))
                .list();
    }

    public Station station(String id) {
        return jdbc.sql("select id, name, name_mr, name_hi, lat, lon from station where id = ?").param(id)
                .query(Station.class).optional()
                .orElseThrow(() -> ApiException.notFound("Unknown station: " + id));
    }

    public List<Station> stations() {
        return jdbc.sql("select id, name, name_mr, name_hi, lat, lon from station").query(Station.class).list();
    }

    public void requireOnLine(String lineId, String stationId) {
        boolean found = jdbc.sql("select exists (select 1 from line_station where line_id = ? and station_id = ?)")
                .params(lineId, stationId).query(Boolean.class).single();
        if (!found) {
            throw ApiException.badRequest("That station is not on this line.");
        }
    }

    public Line line(String id) {
        return lines().stream().filter(line -> line.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Unknown line: " + id));
    }

    /** Distance from the city end of the line. */
    public double km(String lineId, String stationId) {
        return jdbc.sql("select km from line_station where line_id = ? and station_id = ?")
                .params(lineId, stationId).query(Double.class).single();
    }

    public Train train(String id) {
        return jdbc.sql("""
                select v.id, v.line_id, v.direction, s.name as destination, v.cars
                from service v join station s on s.id = v.destination where v.id = ?
                """).param(id).query(Train.class).optional()
                .orElseThrow(() -> ApiException.notFound("Unknown train: " + id));
    }

    /** Minute of the day the train is due at the station, or empty if it does not stop there. */
    public Optional<Integer> dueMinute(String serviceId, String stationId) {
        return jdbc.sql("select minute from service_stop where service_id = ? and station_id = ?")
                .params(serviceId, stationId).query(Integer.class).optional();
    }

    /** Every stop of these trains. */
    public List<Call> calls(Collection<String> serviceIds) {
        if (serviceIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                select v.id as service_id, t.station_id, d.name as destination, t.minute as due
                from service v join service_stop t on t.service_id = v.id join station d on d.id = v.destination
                where v.id in (:ids)
                """).param("ids", serviceIds).query(Call.class).list();
    }

    public boolean anyTrainBetween(String lineId, String stationId, int from, int to) {
        return jdbc.sql("""
                select exists (select 1 from service_stop t join service v on v.id = t.service_id
                               where v.line_id = ? and t.station_id = ? and t.minute between ? and ?)
                """).params(lineId, stationId, from, to).query(Boolean.class).single();
    }

    public List<Departure> departures(String lineId, String stationId, int fromMinute, int limit) {
        return jdbc.sql("""
                select v.id as service_id, v.direction, d.name as destination, v.cars, v.fast, v.ac, t.minute
                from service_stop t
                         join service v on v.id = t.service_id
                         join station d on d.id = v.destination
                where t.station_id = ? and v.line_id = ? and t.minute >= ? and v.destination <> t.station_id
                order by t.minute, v.id limit ?
                """).params(stationId, lineId, fromMinute, limit).query(Departure.class).list();
    }

    /** The last train of the day to each end of the line. */
    public List<Departure> lastTrains(String lineId, String stationId) {
        return jdbc.sql("""
                select distinct on (v.direction, v.destination) v.id as service_id, v.direction, d.name as destination, v.cars, v.fast, v.ac, t.minute
                from service_stop t
                         join service v on v.id = t.service_id
                         join station d on d.id = v.destination
                where t.station_id = ? and v.line_id = ? and v.destination <> t.station_id
                order by v.direction, v.destination, t.minute desc, v.id
                """).params(stationId, lineId).query(Departure.class).list();
    }

    public List<Coach> coaches(int cars) {
        return jdbc.sql("select position, kind from coach_layout where cars = ? order by position")
                .param(cars).query(Coach.class).list();
    }
}
