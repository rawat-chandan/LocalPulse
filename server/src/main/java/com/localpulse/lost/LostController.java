package com.localpulse.lost;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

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
@RequestMapping("/api/lost")
class LostController {

    private final LostService lost;

    LostController(LostService lost) {
        this.lost = lost;
    }

    /** @param chatId needed when the owner replies, because several people may have written */
    record MessageRequest(@NotBlank @Size(max = 300) String body, UUID chatId) {
    }

    @GetMapping
    List<LostService.Item> items(@RequestParam String line, @AuthenticationPrincipal Jwt jwt) {
        return lost.items(line, jwt == null ? null : userId(jwt));
    }

    @PostMapping
    LostService.Item post(@Valid @RequestBody NewItem body, @AuthenticationPrincipal Jwt jwt) {
        return lost.post(userId(jwt), body);
    }

    @PostMapping("/{id}/returned")
    void returned(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        lost.returned(userId(jwt), id);
    }

    @GetMapping("/{id}/chats")
    List<LostService.Chat> chats(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return lost.chats(userId(jwt), id);
    }

    @PostMapping("/{id}/messages")
    List<LostService.Chat> write(@PathVariable UUID id, @Valid @RequestBody MessageRequest body,
            @AuthenticationPrincipal Jwt jwt) {
        return lost.write(userId(jwt), id, body.chatId(), body.body());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
