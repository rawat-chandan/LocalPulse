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
@RequestMapping("/api")
class ReportController {

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    record VoteRequest(@NotNull Stance stance, @Valid Position position) {
    }

    @GetMapping("/me/reports")
    List<ReportView> mine(@AuthenticationPrincipal Jwt jwt) {
        return reports.by(userId(jwt));
    }

    @GetMapping("/reports")
    List<ReportView> feed(@RequestParam String line, @RequestParam(required = false) String station,
            @AuthenticationPrincipal Jwt jwt) {
        return reports.feed(line, station, jwt == null ? null : userId(jwt));
    }

    @GetMapping("/reports/{id}/why")
    Explanation why(@PathVariable UUID id) {
        return reports.explain(id);
    }

    @PostMapping("/reports")
    ReportView submit(@Valid @RequestBody NewReport body, @AuthenticationPrincipal Jwt jwt) {
        return reports.submit(userId(jwt), body);
    }

    @PostMapping("/reports/{id}/votes")
    ReportView vote(@PathVariable UUID id, @Valid @RequestBody VoteRequest body, @AuthenticationPrincipal Jwt jwt) {
        return reports.vote(userId(jwt), id, body.stance(), body.position());
    }

    @PostMapping("/reports/{id}/edit")
    ReportView edit(@PathVariable UUID id, @Valid @RequestBody ReportEdit body, @AuthenticationPrincipal Jwt jwt) {
        return reports.edit(userId(jwt), id, body);
    }

    @PostMapping("/reports/{id}/delete")
    void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        reports.delete(userId(jwt), id);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
