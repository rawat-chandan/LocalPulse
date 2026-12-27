package com.localpulse.delay;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DelayController {

    private final DelayService delays;

    DelayController(DelayService delays) {
        this.delays = delays;
    }

    @GetMapping("/api/stations/{stationId}/delays")
    DelayService.Forecasts next(@PathVariable String stationId, @RequestParam String line) {
        return delays.next(line, stationId);
    }
}
