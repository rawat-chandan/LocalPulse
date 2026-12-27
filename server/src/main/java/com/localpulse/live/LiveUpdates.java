package com.localpulse.live;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.localpulse.common.ApiException;
import com.localpulse.network.NetworkService;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-sent events. A change is published to Redis after the transaction commits, and every app
 * instance passes it on to its own clients, so it does not matter which instance a client is on.
 */
@RestController
class LiveUpdates {

    static final String CHANNEL = "localpulse:live";

    private final Map<String, Set<SseEmitter>> clients = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;

    LiveUpdates(StringRedisTemplate redis, NetworkService network) {
        this.redis = redis;
        network.lines().forEach(line -> clients.put(line.id(), ConcurrentHashMap.newKeySet()));
    }

    @GetMapping(path = "/api/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@RequestParam String line) throws IOException {
        Set<SseEmitter> group = clients.get(line);
        if (group == null) {
            throw ApiException.notFound("Unknown line: " + line);
        }
        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(30).toMillis());
        emitter.onCompletion(() -> group.remove(emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> group.remove(emitter));
        group.add(emitter);
        emitter.send(SseEmitter.event().comment("connected"));
        return emitter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void publish(LiveEvent event) {
        redis.convertAndSend(CHANNEL, event.lineId() + ":" + event.kind());
    }

    void deliver(String message) {
        String[] parts = message.split(":", 2);
        for (SseEmitter emitter : clients.getOrDefault(parts[0], Set.of())) {
            try {
                emitter.send(SseEmitter.event().name(parts[1]).data(parts[0]));
            } catch (IOException | IllegalStateException e) {
                emitter.completeWithError(e);
            }
        }
    }
}
