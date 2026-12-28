package com.localpulse.delay;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Talks to the Python service in ml/. */
@Component
class DelayModelClient {

    record Train(String line, double km, boolean towardsCity, int minute, int weekday, double reportWeight,
            Double reportMinutes, int waterLevel, Double waterKm) {

        Map<String, Object> toJson() {
            var json = new java.util.HashMap<String, Object>(Map.of("line", line, "km", km, "towards_city", towardsCity,
                    "minute", minute, "weekday", weekday, "report_weight", reportWeight));
            json.put("report_minutes", reportMinutes);
            json.put("water_level", waterLevel);
            json.put("water_km", waterKm);
            return json;
        }
    }

    record Prediction(double minutes, double upper, Map<String, Double> reasons) {
    }

    record Answer(String source, double model_error, double baseline_error, Double rain_mm, List<Prediction> predictions) {
    }

    private final RestClient http;

    DelayModelClient(DelayProperties properties) {
        // HTTP/1.1: the JDK client would otherwise try to upgrade, which uvicorn does not speak.
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.timeout()).build());
        factory.setReadTimeout(properties.timeout());
        String url = properties.url() == null || properties.url().isBlank() ? "http://unset.invalid" : properties.url();
        RestClient.Builder builder = RestClient.builder().baseUrl(url).requestFactory(factory);
        if (properties.key() != null && !properties.key().isBlank()) {
            builder.defaultHeader("X-Model-Key", properties.key());
        }
        this.http = builder.build();
    }

    Answer predict(List<Train> trains) {
        return http.post().uri("/predict").body(Map.of("trains", trains.stream().map(Train::toJson).toList()))
                .retrieve().body(Answer.class);
    }
}
