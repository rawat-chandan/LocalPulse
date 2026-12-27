package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.delay.DelayService;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The model is a stub here. Its own tests are in ml/. */
class DelayTest extends IntegrationTest {

    private static final AtomicInteger calls = new AtomicInteger();
    private static volatile String lastRequest;
    private static volatile boolean broken;
    private static HttpServer stub;

    @Autowired
    DelayService delays;
    @Autowired
    ReportService reports;
    @Autowired
    CrowdService crowd;

    @DynamicPropertySource
    static void model(DynamicPropertyRegistry registry) throws IOException {
        stub = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        stub.createContext("/predict", exchange -> {
            calls.incrementAndGet();
            lastRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int trains = lastRequest.split("\"line\"", -1).length - 1;
            byte[] body = """
                    {"source":"synthetic","model_error":2.0,"baseline_error":2.3,"rain_mm":null,"predictions":[%s]}
                    """.formatted(IntStream.range(0, trains)
                    .mapToObj(i -> "{\"minutes\":6.4,\"upper\":10.2,\"reasons\":{\"TIME\":3.1,\"RAIN\":-0.2}}")
                    .collect(Collectors.joining(","))).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(broken ? 500 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        stub.start();
        registry.add("localpulse.delay.url", () -> "http://localhost:" + stub.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        stub.stop(0);
    }

    @BeforeEach
    void fresh() {
        calls.set(0);
        broken = false;
    }

    @Test
    void forecastsAreRoundedAndCached() {
        var first = delays.next("western", "dadar");
        assertThat(first.available()).isTrue();
        assertThat(first.madeUp()).isTrue();
        assertThat(first.trains()).isNotEmpty().allSatisfy(train -> {
            assertThat(train.minutes()).isEqualTo(6);
            assertThat(train.upper()).isEqualTo(11);
        });
        assertThat(delays.next("western", "dadar")).isEqualTo(first);
        assertThat(calls).hasValue(1);
        // 15 June 2026 is a Monday.
        assertThat(lastRequest).contains("\"weekday\":0", "\"towards_city\":true", "\"towards_city\":false");
    }

    @Test
    void aBrokenModelIsLeftAloneForAWhile() {
        broken = true;
        assertThat(delays.next("western", "dadar").available()).isFalse();
        assertThat(delays.next("western", "andheri").available()).isFalse();
        assertThat(calls).hasValue(1);
        broken = false;
        clock.advance(Duration.ofSeconds(31));
        assertThat(delays.next("western", "dadar").available()).isTrue();
    }

    @Test
    void trustedReportsReachTheModelAndFakesDoNot() {
        for (int i = 0; i < 12; i++) {
            delay(newUser(), null, 60);
        }
        clock.advance(Duration.ofSeconds(1));
        delays.next("western", "dadar");
        assertThat(lastRequest).contains("\"report_weight\":0.0", "\"report_minutes\":null");

        clock.advance(Duration.ofMinutes(20));
        redis.delete("delay:western:dadar");
        String train = trainDue();
        delay(trustedUser(), train, 20);
        clock.advance(Duration.ofSeconds(1));
        delays.next("western", "dadar");
        assertThat(lastRequest).contains("\"report_minutes\":20.0");
    }

    @Test
    void trainingDataIncludesTrainsThatWereOnTime() {
        String train = trainDue();
        int due = network.dueMinute(train, "dadar").orElseThrow();
        clock.advance(Duration.ofMinutes(due + 4 - (9 * 60 + 10)));
        crowd.add(newUser(), new NewReading(train, "dadar", 1, 2, at("dadar")));
        assertThat(observations()).isZero();
        crowd.add(trustedUser(), new NewReading(train, "dadar", 1, 2, at("dadar")));
        clock.advance(Duration.ofMinutes(3));
        crowd.add(trustedUser(), new NewReading(train, "dadar", 1, 2, at("dadar")));
        assertThat(jdbc.sql("select delay from delay_observation").query(Double.class).single()).isEqualTo(4);
    }

    @Test
    void aReportDoesNotLeakIntoItsOwnTrainingRow() {
        String train = trainDue();
        var report = delay(trustedUser(), train, 15);
        reports.vote(trustedUser(), report, Stance.CONFIRM, at("dadar"));
        assertThat(jdbc.sql("select delay from delay_observation").query(Double.class).single()).isEqualTo(15);
        assertThat(jdbc.sql("select report_weight from delay_observation").query(Double.class).single()).isZero();
    }

    private UUID delay(UUID user, String train, int minutes) {
        return reports.submit(user, new NewReport(ReportType.DELAY, "western", "dadar", train, null, minutes, null,
                at("dadar"))).id();
    }

    private long observations() {
        return jdbc.sql("select count(*) from delay_observation").query(Long.class).single();
    }

    private String trainDue() {
        return network.departures("western", "dadar", 9 * 60 + 12, 1).getFirst().serviceId();
    }
}
