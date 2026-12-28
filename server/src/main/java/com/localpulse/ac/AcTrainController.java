package com.localpulse.ac;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AcTrainController {

    private final AcTrainService trains;

    AcTrainController(AcTrainService trains) {
        this.trains = trains;
    }

    @GetMapping("/api/stations/{stationId}/ac-trains")
    List<AcTrainService.AcTrain> next(@PathVariable String stationId, @RequestParam String line,
            @RequestParam(required = false) String to) {
        return trains.next(line, stationId, to);
    }
}
