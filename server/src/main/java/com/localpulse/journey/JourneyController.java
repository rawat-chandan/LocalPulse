package com.localpulse.journey;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class JourneyController {

    private final JourneyService journeys;

    JourneyController(JourneyService journeys) {
        this.journeys = journeys;
    }

    @GetMapping("/api/journeys")
    List<JourneyService.Option> options(@RequestParam String line, @RequestParam String from, @RequestParam String to) {
        return journeys.options(line, from, to);
    }
}
