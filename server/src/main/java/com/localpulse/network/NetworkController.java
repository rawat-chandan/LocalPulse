package com.localpulse.network;

import java.time.Clock;
import java.time.LocalTime;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NetworkController {

    private final NetworkService network;
    private final Clock clock;

    NetworkController(NetworkService network, Clock clock) {
        this.network = network;
        this.clock = clock;
    }

    @GetMapping("/api/lines")
    List<NetworkService.Line> lines() {
        return network.lines();
    }

    /** Starts 20 minutes back, so a train that is running late can still be picked. */
    @GetMapping("/api/stations/{stationId}/departures")
    List<NetworkService.Departure> departures(@PathVariable String stationId, @RequestParam String line) {
        int now = LocalTime.now(clock).toSecondOfDay() / 60;
        return network.departures(line, stationId, now - 20, NetworkService.NEXT_TRAINS);
    }

    @GetMapping("/api/stations/{stationId}/last-trains")
    List<NetworkService.Departure> lastTrains(@PathVariable String stationId, @RequestParam String line) {
        network.requireOnLine(line, stationId);
        return network.lastTrains(line, stationId);
    }
}
