package com.localpulse.community;

import java.util.List;
import java.util.UUID;

import com.localpulse.common.ApiException;
import com.localpulse.report.ReportService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CommunityController {

    private final CommunityService community;
    private final ActivityService activity;
    private final ReportService reports;

    CommunityController(CommunityService community, ActivityService activity, ReportService reports) {
        this.community = community;
        this.activity = activity;
        this.reports = reports;
    }

    /** @param nickname null leaves the leaderboard */
    record NicknameRequest(@Pattern(regexp = "[\\p{L}\\p{M}\\p{N}]+( [\\p{L}\\p{M}\\p{N}]+)*",
            message = "can only have letters, numbers and single spaces") String nickname) {
    }

    @GetMapping("/api/me/badges")
    List<CommunityService.Progress> badges(@AuthenticationPrincipal Jwt jwt) {
        return community.badges(userId(jwt));
    }

    @GetMapping("/api/me/activity")
    ActivityService.Activity activity(@AuthenticationPrincipal Jwt jwt) {
        return activity.of(userId(jwt));
    }

    /** The small card behind the trust bar of a report. */
    @GetMapping("/api/reports/{id}/reporter")
    CommunityService.Card reporter(@PathVariable UUID id) {
        return community.card(reports.author(id).orElseThrow(() -> ApiException.notFound("Nothing to show here.")));
    }

    @GetMapping("/api/leaderboard")
    CommunityService.Leaderboard leaderboard(@AuthenticationPrincipal Jwt jwt) {
        return community.leaderboard(jwt == null ? null : userId(jwt));
    }

    @PostMapping("/api/me/nickname")
    CommunityService.Leaderboard nickname(@Valid @RequestBody NicknameRequest body, @AuthenticationPrincipal Jwt jwt) {
        return community.setNickname(userId(jwt), body.nickname());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
