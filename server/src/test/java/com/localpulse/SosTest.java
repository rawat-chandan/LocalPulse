package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import com.localpulse.integrity.Position;
import com.localpulse.sos.NewAlert;
import com.localpulse.sos.SosService;
import com.localpulse.sos.SosService.Alert;
import com.localpulse.sos.SosService.Kind;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

class SosTest extends IntegrationTest {

    @Autowired
    SosService sos;
    @Autowired
    MockMvc mvc;

    @Test
    void brandNewAccountReachesPeopleNearbyOnEveryLine() {
        Alert alert = raise(newUser(), "dadar");
        assertThat(alert.coachKind()).isEqualTo("LADIES");
        // Matunga is on the Central line, one stop from Dadar.
        assertThat(sos.nearby(newUser(), "matunga")).singleElement().satisfies(seen -> {
            assertThat(seen.stationId()).isEqualTo("dadar");
            assertThat(seen.mine()).isFalse();
        });
        assertThat(sos.nearby(newUser(), "virar")).isEmpty();
    }

    @Test
    void worksBetweenTwoStationsButNotOutsideMumbai() {
        Position bridge = new Position(19.056, 72.965, 50);
        assertThat(sos.raise(newUser(), new NewAlert(null, null, bridge)).stationId()).isIn("mankhurd", "vashi");
        assertRefused(() -> sos.raise(newUser(), new NewAlert(null, null, new Position(18.52, 73.85, 50))));
    }

    @Test
    void secondTapKeepsTheSameAlert() throws Exception {
        UUID user = newUser();
        try (var pool = Executors.newFixedThreadPool(4)) {
            Callable<Alert> tap = () -> raise(user, "dadar");
            var ids = pool.invokeAll(Stream.generate(() -> tap).limit(8).toList()).stream().map(done -> {
                try {
                    return done.get().id();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).distinct();
            assertThat(ids).hasSize(1);
        }
    }

    @Test
    void onlySomebodyCloseCanSayTheyAreComing() {
        Alert alert = raise(newUser(), "dadar");
        UUID helper = newUser();
        assertRefused(() -> sos.respond(helper, alert.id(), Kind.COMING, at("virar")));
        assertRefused(() -> sos.respond(helper, alert.id(), Kind.COMING, null));
        sos.respond(helper, alert.id(), Kind.CALLED, null);
        sos.respond(helper, alert.id(), Kind.COMING, at("dadar"));
        Alert seen = sos.respond(helper, alert.id(), Kind.COMING, at("dadar"));
        assertThat(seen.coming()).isEqualTo(1);
        assertThat(seen.called()).isEqualTo(1);
        assertThat(seen.iAmComing()).isTrue();
    }

    @Test
    void onlyTheSenderOrAModeratorCanEndIt() {
        UUID sender = newUser();
        Alert alert = raise(sender, "dadar");
        assertRefused(() -> sos.end(newUser(), alert.id()));
        assertThat(sos.end(sender, alert.id()).ended()).isTrue();
        assertThat(sos.nearby(newUser(), "dadar")).isEmpty();

        Alert abuse = raise(newUser(), "dadar");
        assertThat(sos.end(moderator(), abuse.id()).ended()).isTrue();
    }

    @Test
    void alertsExpireAndAreLimitedPerDay() {
        UUID sender = newUser();
        for (int i = 0; i < 3; i++) {
            raise(sender, "dadar");
            clock.advance(Duration.ofMinutes(21));
            assertThat(sos.nearby(newUser(), "dadar")).isEmpty();
        }
        assertRefused(() -> raise(sender, "dadar"));
        assertThat(sos.nearby(sender, "dadar")).isEmpty();
    }

    @Test
    void strangersCannotListAlerts() throws Exception {
        mvc.perform(get("/api/sos").param("station", "dadar")).andExpect(status().isUnauthorized());
    }

    private Alert raise(UUID user, String station) {
        return sos.raise(user, new NewAlert(null, 2, at(station)));
    }

    private static void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ResponseStatusException.class);
    }
}
