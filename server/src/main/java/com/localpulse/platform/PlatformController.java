package com.localpulse.platform;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PlatformController {

    private final PlatformService platforms;

    PlatformController(PlatformService platforms) {
        this.platforms = platforms;
    }

    @GetMapping("/api/stations/{stationId}/platform-changes")
    List<PlatformService.Change> changes(@PathVariable String stationId, @RequestParam String line) {
        return platforms.changes(line, stationId);
    }
}
