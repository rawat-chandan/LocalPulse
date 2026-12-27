package com.localpulse.sos;

import java.util.List;
import java.util.UUID;

import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sos")
class SosController {

    private final SosService sos;

    SosController(SosService sos) {
        this.sos = sos;
    }

    record ResponseRequest(@NotNull SosService.Kind kind, @Valid Position position) {
    }

    @GetMapping
    List<SosService.Alert> nearby(@RequestParam String station, @AuthenticationPrincipal Jwt jwt) {
        return sos.nearby(userId(jwt), station);
    }

    @PostMapping
    SosService.Alert raise(@Valid @RequestBody NewAlert body, @AuthenticationPrincipal Jwt jwt) {
        return sos.raise(userId(jwt), body);
    }

    @PostMapping("/{id}/responses")
    SosService.Alert respond(@PathVariable UUID id, @Valid @RequestBody ResponseRequest body,
            @AuthenticationPrincipal Jwt jwt) {
        return sos.respond(userId(jwt), id, body.kind(), body.position());
    }

    @PostMapping("/{id}/end")
    SosService.Alert end(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return sos.end(userId(jwt), id);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
