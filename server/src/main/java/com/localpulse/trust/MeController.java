package com.localpulse.trust;

import java.util.List;
import java.util.UUID;

import com.localpulse.auth.AccountService;
import com.localpulse.auth.AppUser;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final AccountService accounts;
    private final TrustService trust;

    MeController(AccountService accounts, TrustService trust) {
        this.accounts = accounts;
        this.trust = trust;
    }

    record Me(UUID id, String handle, String nickname, boolean moderator, int trustScore, boolean established,
            List<TrustService.HistoryItem> history) {
    }

    @GetMapping("/api/me")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        AppUser user = accounts.get(UUID.fromString(jwt.getSubject()));
        Trust score = trust.of(user.getId(), user.getRole());
        return new Me(user.getId(), user.getHandle(), user.getNickname(), score.moderator(), score.score(), score.established(),
                trust.history(user.getId(), 20));
    }
}
