package com.localpulse.boarding;

import java.util.List;

import com.localpulse.common.ApiException;
import com.localpulse.crowd.CrowdService;
import com.localpulse.network.NetworkService;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Which coach to board for a short walk at the other end, without ending up in the fullest one. */
@Service
public class BoardingService {

    public enum Kind {
        GENERAL, LADIES, FIRST
    }

    public record Exit(String id, String name, int coach) {
    }

    /**
     * @param exits      all exits at the destination, sample data today
     * @param walk       coaches to walk past to reach the exit
     * @param level      how full the coach is, or null when no trusted commuter has said
     * @param crowdKnown false means the pick rests on the walk alone
     */
    public record Suggestion(int coach, int walk, Double level, boolean crowdKnown, List<Exit> exits) {
    }

    private final JdbcClient jdbc;
    private final CrowdService crowd;
    private final NetworkService network;

    public BoardingService(JdbcClient jdbc, CrowdService crowd, NetworkService network) {
        this.jdbc = jdbc;
        this.crowd = crowd;
        this.network = network;
    }

    /** @param exitId the exit the user wants, or null for whichever is closest */
    @Transactional(readOnly = true)
    public Suggestion suggest(String serviceId, String from, String to, String exitId, Kind kind) {
        int boards = due(serviceId, from);
        if (due(serviceId, to) <= boards) {
            throw ApiException.badRequest("This train does not go there from here.");
        }
        List<Exit> exits = jdbc.sql("select id, name, coach from station_exit where station_id = ? order by coach")
                .param(to).query(Exit.class).list();
        List<Integer> wanted = exits.stream().filter(exit -> exitId == null || exit.id().equals(exitId))
                .map(Exit::coach).toList();
        if (wanted.isEmpty()) {
            throw ApiException.badRequest("Unknown exit.");
        }
        CoachAdvisor.Choice best = CoachAdvisor.best(crowd.crowd(serviceId).coaches(), kind.name(), wanted)
                .orElseThrow(() -> ApiException.badRequest("This train has no such coach."));
        boolean known = best.coach().reliable();
        return new Suggestion(best.coach().position(), best.walk(), known ? best.coach().level() : null, known, exits);
    }

    private int due(String serviceId, String stationId) {
        network.train(serviceId);
        return network.dueMinute(serviceId, stationId)
                .orElseThrow(() -> ApiException.badRequest("That train does not stop at this station."));
    }
}
