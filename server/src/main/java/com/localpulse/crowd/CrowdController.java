package com.localpulse.crowd;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CrowdController {

    private final CrowdService crowd;

    CrowdController(CrowdService crowd) {
        this.crowd = crowd;
    }

    @GetMapping("/api/trains/{serviceId}/crowd")
    CrowdService.TrainCrowd get(@PathVariable String serviceId) {
        return crowd.crowd(serviceId);
    }

    @PostMapping("/api/crowd")
    CrowdService.TrainCrowd add(@Valid @RequestBody NewReading body, @AuthenticationPrincipal Jwt jwt) {
        return crowd.add(UUID.fromString(jwt.getSubject()), body);
    }
}
