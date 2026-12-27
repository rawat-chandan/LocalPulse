package com.localpulse.boarding;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BoardingController {

    private final BoardingService boarding;

    BoardingController(BoardingService boarding) {
        this.boarding = boarding;
    }

    @GetMapping("/api/trains/{serviceId}/coach")
    BoardingService.Suggestion suggest(@PathVariable String serviceId, @RequestParam String from,
            @RequestParam String to, @RequestParam(required = false) String exit,
            @RequestParam(defaultValue = "GENERAL") BoardingService.Kind kind) {
        return boarding.suggest(serviceId, from, to, exit, kind);
    }
}
