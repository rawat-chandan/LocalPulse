package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import com.localpulse.queue.NewQueueReading;
import com.localpulse.queue.QueueService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class QueueTest extends IntegrationTest {

    @Autowired
    QueueService queue;

    @Test
    void oneTrustedPersonOutweighsAGroupOfNewAccounts() {
        for (int i = 0; i < 10; i++) {
            queue.add(newUser(), "dadar", new NewQueueReading(4, at("dadar")));
        }
        assertThat(queue.at("dadar").reliable()).isFalse();
        queue.add(trustedUser(), "dadar", new NewQueueReading(1, at("dadar")));
        assertThat(queue.at("dadar").reliable()).isTrue();
        assertThat(queue.at("dadar").level()).isLessThan(1.5);
    }

    @Test
    void repeatingDoesNotAddAndOldReadingsFade() {
        var user = trustedUser();
        queue.add(user, "dadar", new NewQueueReading(4, at("dadar")));
        clock.advance(Duration.ofSeconds(30));
        queue.add(user, "dadar", new NewQueueReading(2, at("dadar")));
        assertThat(queue.at("dadar").readings()).isEqualTo(1);
        assertThat(queue.at("dadar").level()).isEqualTo(2);
        clock.advance(Duration.ofMinutes(46));
        assertThat(queue.at("dadar").level()).isNull();
    }

    @Test
    void onlyPeopleAtTheStationCanSay() {
        assertThatThrownBy(() -> queue.add(trustedUser(), "dadar", new NewQueueReading(4, at("virar"))))
                .isInstanceOf(ResponseStatusException.class);
        var user = trustedUser();
        queue.add(user, "dadar", new NewQueueReading(1, at("dadar")));
        clock.advance(Duration.ofMinutes(2));
        assertThatThrownBy(() -> queue.add(user, "virar", new NewQueueReading(1, at("virar"))))
                .isInstanceOf(ResponseStatusException.class);
    }
}
