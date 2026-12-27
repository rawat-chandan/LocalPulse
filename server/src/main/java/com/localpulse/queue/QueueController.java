package com.localpulse.queue;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stations/{stationId}/queue")
class QueueController {

    private final QueueService queue;

    QueueController(QueueService queue) {
        this.queue = queue;
    }

    @GetMapping
    QueueService.Queue get(@PathVariable String stationId) {
        return queue.at(stationId);
    }

    @PostMapping
    QueueService.Queue add(@PathVariable String stationId, @Valid @RequestBody NewQueueReading body,
            @AuthenticationPrincipal Jwt jwt) {
        return queue.add(UUID.fromString(jwt.getSubject()), stationId, body);
    }
}
