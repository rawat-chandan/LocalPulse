package com.localpulse;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.localpulse.auth.AppUser;
import com.localpulse.auth.OtpSender;
import com.localpulse.auth.Role;
import com.localpulse.auth.UserRepository;
import com.localpulse.integrity.Position;
import com.localpulse.network.NetworkService;
import com.localpulse.network.Station;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against real PostgreSQL and Redis. Every test starts with empty tables at 09:10 Mumbai time. */
@SpringBootTest(properties = {
        "localpulse.auth.jwt-secret=test-secret-test-secret-test-secret-1234",
        "localpulse.auth.phone-pepper=test-pepper",
        "localpulse.auth.moderator-phones=+919000000001"})
@AutoConfigureMockMvc
@Import(IntegrationTest.Setup.class)
abstract class IntegrationTest {

    static final ZonedDateTime START = ZonedDateTime.of(2026, 6, 15, 9, 10, 0, 0, ZoneId.of("Asia/Kolkata"));

    @Autowired
    UserRepository users;
    @Autowired
    NetworkService network;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    MovableClock clock;

    @BeforeEach
    void reset() {
        jdbc.sql("truncate lost_message, lost_chat, lost_item, sos_response, sos_alert, evidence, report, crowd_reading, queue_reading, trust_event, trust_profile, app_user").update();
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        clock.now = START.toInstant();
    }

    UUID newUser() {
        return users.save(new AppUser(UUID.randomUUID().toString(), Role.COMMUTER, clock.instant())).getId();
    }

    UUID moderator() {
        return users.save(new AppUser(UUID.randomUUID().toString(), Role.MODERATOR, clock.instant())).getId();
    }

    UUID trustedUser() {
        UUID id = newUser();
        jdbc.sql("insert into trust_profile values (?, 30, 0, ?)")
                .params(id, Timestamp.from(clock.instant())).update();
        return id;
    }

    Position at(String stationId) {
        Station station = network.station(stationId);
        return new Position(station.lat(), station.lon(), 15);
    }

    static class MovableClock extends Clock {

        private volatile Instant now = START.toInstant();

        void set(ZonedDateTime moment) {
            now = moment.toInstant();
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return START.getZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    static class Inbox implements OtpSender {

        final Map<String, String> codes = new ConcurrentHashMap<>();

        @Override
        public void send(String phone, String code) {
            codes.put(phone, code);
        }
    }

    @TestConfiguration
    static class Setup {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redis() {
            return new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);
        }

        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }

        @Bean
        @Primary
        Inbox inbox() {
            return new Inbox();
        }
    }
}
