package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.localpulse.lost.LostService;
import com.localpulse.lost.LostService.Category;
import com.localpulse.lost.LostService.Item;
import com.localpulse.lost.LostService.Kind;
import com.localpulse.lost.NewItem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

class LostTest extends IntegrationTest {

    @Autowired
    LostService lost;
    @Autowired
    MockMvc mvc;

    @Test
    void itemsAreListedByLine() {
        post(newUser(), Kind.LOST, Category.BAG, 0);
        assertThat(lost.items("western", null)).singleElement().satisfies(item -> {
            assertThat(item.mine()).isFalse();
            assertThat(item.messages()).isZero();
        });
        assertThat(lost.items("central", null)).isEmpty();
    }

    @Test
    void ownerIsToldAboutAPossibleMatch() {
        UUID owner = newUser();
        post(owner, Kind.LOST, Category.PHONE, 2);
        post(newUser(), Kind.FOUND, Category.PHONE, 0);
        post(newUser(), Kind.FOUND, Category.BAG, 0);
        post(newUser(), Kind.LOST, Category.PHONE, 0);
        post(newUser(), Kind.FOUND, Category.PHONE, 10);
        assertThat(mine(owner).matches()).isEqualTo(1);
        assertThat(lost.items("western", newUser())).allMatch(item -> item.matches() == 0);
    }

    @Test
    void conversationsStayPrivate() {
        UUID owner = newUser();
        UUID first = newUser();
        UUID second = newUser();
        UUID item = post(owner, Kind.FOUND, Category.KEYS, 0).id();
        lost.write(first, item, null, "Is it a Honda key?");
        lost.write(second, item, null, "Mine has a red tag");
        assertThat(lost.chats(owner, item)).hasSize(2);
        assertThat(lost.chats(second, item)).singleElement()
                .satisfies(chat -> assertThat(chat.messages()).extracting(LostService.Message::body)
                        .containsExactly("Mine has a red tag"));
        assertThat(lost.chats(newUser(), item)).isEmpty();
        assertThat(mine(owner).messages()).isEqualTo(2);

        UUID firstChat = lost.chats(first, item).getFirst().id();
        lost.write(owner, item, firstChat, "Yes, what is on the ring?");
        List<LostService.Message> seen = lost.chats(first, item).getFirst().messages();
        assertThat(seen).extracting(LostService.Message::mine).containsExactly(true, false);
        // A stranger cannot slip into somebody's conversation by naming it.
        lost.write(second, item, firstChat, "hello");
        assertThat(lost.chats(first, item).getFirst().messages()).hasSize(2);
        assertRefused(() -> lost.write(owner, item, null, "to nobody"));
    }

    @Test
    void onlyTheOwnerCanCloseAPost() {
        UUID owner = newUser();
        UUID item = post(owner, Kind.LOST, Category.WALLET, 0).id();
        assertRefused(() -> lost.returned(newUser(), item));
        lost.returned(owner, item);
        assertThat(lost.items("western", owner)).isEmpty();
        assertRefused(() -> lost.write(newUser(), item, null, "found it"));
    }

    @Test
    void postsExpireAndDatesAreChecked() {
        post(newUser(), Kind.LOST, Category.BAG, 0);
        assertRefused(() -> post(newUser(), Kind.LOST, Category.BAG, -1));
        assertRefused(() -> post(newUser(), Kind.LOST, Category.BAG, 15));
        clock.advance(Duration.ofDays(15));
        assertThat(lost.items("western", null)).isEmpty();
    }

    @Test
    void chatsNeedASignIn() throws Exception {
        mvc.perform(get("/api/lost/" + UUID.randomUUID() + "/chats")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/lost").param("line", "western")).andExpect(status().isOk());
    }

    private Item mine(UUID user) {
        return lost.items("western", user).stream().filter(Item::mine).findFirst().orElseThrow();
    }

    private Item post(UUID user, Kind kind, Category category, int daysAgo) {
        return lost.post(user, new NewItem(kind, category, "western", "dadar", 4, LocalDate.now(clock).minusDays(daysAgo),
                "test item"));
    }

    private static void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ResponseStatusException.class);
    }
}
