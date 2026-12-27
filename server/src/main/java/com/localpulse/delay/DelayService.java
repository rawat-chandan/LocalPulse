package com.localpulse.delay;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.localpulse.network.NetworkService;
import com.localpulse.network.NetworkService.Departure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Delay forecasts for the next trains at a station. They are an extra: when the model is slow, down or
 * switched off, the answer says so and the rest of the app does not notice.
 */
@Service
public class DelayService {

    /**
     * @param minutes likely delay
     * @param upper   8 of 10 trains stay under this
     * @param reasons minutes each kind of input adds to or takes from the usual
     */
    public record Forecast(String serviceId, int minutes, int upper, Map<String, Double> reasons) {
    }

    /**
     * @param madeUp        the model has only seen made-up data, so the numbers show the feature, not the railway
     * @param modelError    average miss in minutes on days it was not trained on
     * @param baselineError the same for simply assuming the usual delay
     * @param rainMm        rain this hour, or null when the weather service did not answer
     */
    public record Forecasts(boolean available, boolean madeUp, double modelError, double baselineError,
            Double rainMm, List<Forecast> trains) {

        static final Forecasts NONE = new Forecasts(false, false, 0, 0, null, List.of());
    }

    private record Water(int level, Double distanceKm) {

        static final Water NONE = new Water(0, null);
    }

    private record Reports(double weight, Double minutes) {
    }

    private static final Logger log = LoggerFactory.getLogger(DelayService.class);
    private static final int NEXT_TRAINS = 16;

    private final DelayModelClient model;
    private final DelayProperties properties;
    private final NetworkService network;
    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Clock clock;
    private volatile Instant leaveAloneUntil = Instant.MIN;

    public DelayService(DelayModelClient model, DelayProperties properties, NetworkService network, JdbcClient jdbc,
            StringRedisTemplate redis, JsonMapper json, Clock clock) {
        this.model = model;
        this.properties = properties;
        this.network = network;
        this.jdbc = jdbc;
        this.redis = redis;
        this.json = json;
        this.clock = clock;
    }

    /** Cached per station, because everyone waiting there asks for the same trains. */
    public Forecasts next(String lineId, String stationId) {
        network.requireOnLine(lineId, stationId);
        String key = "delay:" + lineId + ":" + stationId;
        return cached(key).orElseGet(() -> {
            Forecasts fresh = ask(lineId, stationId);
            if (fresh.available()) {
                redis.opsForValue().set(key, json.writeValueAsString(fresh), properties.cache());
            }
            return fresh;
        });
    }

    private Optional<Forecasts> cached(String key) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key)).map(text -> json.readValue(text, Forecasts.class));
        } catch (JacksonException e) {
            // Written by an older version of the app.
            return Optional.empty();
        }
    }

    private Forecasts ask(String lineId, String stationId) {
        Instant now = clock.instant();
        if (properties.url() == null || properties.url().isBlank() || now.isBefore(leaveAloneUntil)) {
            return Forecasts.NONE;
        }
        int minute = LocalTime.now(clock).toSecondOfDay() / 60;
        List<Departure> trains = network.departures(lineId, stationId, minute - 20, NEXT_TRAINS);
        if (trains.isEmpty()) {
            return Forecasts.NONE;
        }
        double km = network.km(lineId, stationId);
        int weekday = LocalDate.now(clock).getDayOfWeek().getValue() - 1;
        Reports reports = jdbc.sql("select weight, minutes from delay_reports_before(?, ?)")
                .params(lineId, java.sql.Timestamp.from(now)).query(Reports.class).single();
        Water water = jdbc.sql("select level, distance_km from water_before(?, ?, ?)")
                .params(lineId, stationId, java.sql.Timestamp.from(now)).query(Water.class).optional().orElse(Water.NONE);
        try {
            DelayModelClient.Answer answer = model.predict(trains.stream()
                    .map(train -> new DelayModelClient.Train(lineId, km, train.direction().equals("UP"), train.minute(),
                            weekday, reports.weight(), reports.minutes(), water.level(), water.distanceKm()))
                    .toList());
            return toForecasts(trains, answer);
        } catch (RestClientException | IllegalStateException e) {
            // One slow answer is enough. Do not make every visitor wait for the timeout.
            leaveAloneUntil = now.plus(properties.retry());
            log.warn("No delay forecasts for {}: {}", Duration.between(now, leaveAloneUntil), e.getMessage());
            return Forecasts.NONE;
        }
    }

    private static Forecasts toForecasts(List<Departure> trains, DelayModelClient.Answer answer) {
        if (answer == null || answer.predictions() == null || answer.predictions().size() != trains.size()) {
            throw new IllegalStateException("the model did not answer for every train");
        }
        List<Forecast> forecasts = new ArrayList<>();
        for (int i = 0; i < trains.size(); i++) {
            DelayModelClient.Prediction prediction = answer.predictions().get(i);
            forecasts.add(new Forecast(trains.get(i).serviceId(), (int) Math.round(prediction.minutes()),
                    (int) Math.ceil(prediction.upper()), prediction.reasons()));
        }
        return new Forecasts(true, !"real".equals(answer.source()), answer.model_error(), answer.baseline_error(),
                answer.rain_mm(), forecasts);
    }
}
