package com.localpulse.report;

import java.util.List;
import java.util.UUID;

import com.localpulse.common.Stance;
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
@RequestMapping("/api/reports")
class ReportController {

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    record VoteRequest(@NotNull Stance stance, @Valid Position position) {
    }

    @GetMapping
    List<ReportView> feed(@RequestParam String line, @RequestParam(required = false) String station,
            @AuthenticationPrincipal Jwt jwt) {
        return reports.feed(line, station, jwt == null ? null : userId(jwt));
    }

    @GetMapping("/{id}/why")
    Explanation why(@PathVariable UUID id) {
        return reports.explain(id);
    }

    @PostMapping
    ReportView submit(@Valid @RequestBody NewReport body, @AuthenticationPrincipal Jwt jwt) {
        return reports.submit(userId(jwt), body);
    }

    @PostMapping("/{id}/votes")
    ReportView vote(@PathVariable UUID id, @Valid @RequestBody VoteRequest body, @AuthenticationPrincipal Jwt jwt) {
        return reports.vote(userId(jwt), id, body.stance(), body.position());
    }

    @PostMapping("/{id}/edit")
    ReportView edit(@PathVariable UUID id, @Valid @RequestBody ReportEdit body, @AuthenticationPrincipal Jwt jwt) {
        return reports.edit(userId(jwt), id, body);
    }

    @PostMapping("/{id}/delete")
    void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        reports.delete(userId(jwt), id);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
