package com.localpulse.water;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WaterController {

    private final WaterService water;

    WaterController(WaterService water) {
        this.water = water;
    }

    @GetMapping("/api/lines/{lineId}/water")
    WaterService.LineWater on(@PathVariable String lineId) {
        return water.on(lineId);
    }
}
