package com.svg2three.points;

import com.svg2three.scene.model.SceneDocument;
import com.svg2three.scene.model.SceneDocument.PointSpec;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory point bus for the demo. It has three integration surfaces:
 *
 * 1. A Java service bean for in-process producers.
 * 2. REST endpoints for external systems (SCADA / gateway / scripts).
 * 3. An SSE stream for browser or external subscribers.
 *
 * Production deployments should replace the in-memory map with Redis, a
 * time-series store or the existing realtime database, and add authentication.
 */
@Service
public class PointService {

    private static final Logger log = LoggerFactory.getLogger(PointService.class);
    private static final String DEFAULT_QUALITY = "GOOD";

    private final Map<String, PointSpec> specs = new ConcurrentHashMap<>();
    private final Map<String, PointValue> values = new ConcurrentHashMap<>();
    private final Set<SseEmitter> subscribers = ConcurrentHashMap.newKeySet();
    private final AtomicLong sequence = new AtomicLong();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "point-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    public PointService() {
        heartbeat.scheduleAtFixedRate(this::sendHeartbeats, 15, 15, TimeUnit.SECONDS);
    }

    /**
     * Register all tags discovered while compiling an SVG. Existing runtime
     * values are kept, so switching between scenes does not reset live data.
     */
    public void registerScene(SceneDocument scene) {
        if (scene == null || scene.points() == null) {
            return;
        }
        boolean added = false;
        for (PointSpec spec : scene.points()) {
            if (spec == null || spec.tag() == null || spec.tag().isBlank()) {
                continue;
            }
            PointSpec previous = specs.putIfAbsent(spec.tag(), spec);
            if (previous == null) {
                added = true;
            } else {
                PointSpec merged = mergeSpec(previous, spec);
                if (!merged.equals(previous)) {
                    specs.put(spec.tag(), merged);
                }
            }
            values.computeIfAbsent(spec.tag(), tag -> new PointValue(
                    tag,
                    previous == null ? spec.defaultValue() : previous.defaultValue(),
                    DEFAULT_QUALITY,
                    spec.unit() == null ? "" : spec.unit(),
                    System.currentTimeMillis(),
                    "scene"
            ));
        }
        if (added) {
            broadcastSnapshot();
        }
    }

    public List<PointView> list() {
        return specs.values().stream()
                .sorted(Comparator.comparing(PointSpec::tag))
                .map(spec -> {
                    PointValue value = values.get(spec.tag());
                    return new PointView(
                            spec.tag(),
                            spec.label(),
                            spec.type(),
                            spec.unit(),
                            spec.defaultValue(),
                            spec.min(),
                            spec.max(),
                            spec.states() == null ? List.of() : spec.states(),
                            value == null ? spec.defaultValue() : value.value(),
                            value == null ? "UNCERTAIN" : value.quality(),
                            value == null ? 0 : value.timestamp(),
                            value == null ? "scene" : value.source()
                    );
                })
                .toList();
    }

    public PointSnapshot snapshot() {
        Map<String, PointValue> sorted = new TreeMap<>();
        sorted.putAll(values);
        return new PointSnapshot(sorted, sequence.get(), System.currentTimeMillis());
    }

    public PointValue get(String tag) {
        PointValue value = values.get(tag);
        if (value == null) {
            throw new NoSuchElementException("未找到点值: " + tag);
        }
        return value;
    }

    public PointSnapshot writeOne(String tag, Object value, String quality, String source) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(tag, value);
        return write(values, quality, source);
    }

    /**
     * Accept a batch from an external system and push each accepted value to
     * SSE subscribers. Unknown tags are registered automatically so a gateway
     * may write before the corresponding SVG has been opened.
     */
    public PointSnapshot write(Map<String, Object> updates, String quality, String source) {
        if (updates == null || updates.isEmpty()) {
            throw new IllegalArgumentException("values 不能为空");
        }
        String resolvedQuality = normalizeQuality(quality);
        String resolvedSource = source == null || source.isBlank() ? "external" : source.trim();
        List<PointUpdate> emitted = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, Object> entry : updates.entrySet()) {
            String tag = entry.getKey() == null ? "" : entry.getKey().trim();
            if (tag.isEmpty()) {
                continue;
            }
            PointSpec spec = specs.computeIfAbsent(tag, key -> autoSpec(key, entry.getValue()));
            Object normalized = normalizeValue(spec, entry.getValue());
            String unit = spec.unit() == null ? "" : spec.unit();
            PointValue value = new PointValue(tag, normalized, resolvedQuality, unit, now, resolvedSource);
            values.put(tag, value);
            long seq = sequence.incrementAndGet();
            emitted.add(new PointUpdate(tag, normalized, resolvedQuality, unit, now, resolvedSource, seq));
        }

        if (emitted.isEmpty()) {
            throw new IllegalArgumentException("values 中没有有效的 tag");
        }
        for (PointUpdate update : emitted) {
            broadcast("point", update);
        }
        return snapshot();
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        subscribers.add(emitter);
        emitter.onCompletion(() -> subscribers.remove(emitter));
        emitter.onTimeout(() -> {
            subscribers.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> subscribers.remove(emitter));
        try {
            send(emitter, "snapshot", snapshot());
        } catch (IOException ex) {
            subscribers.remove(emitter);
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    public int subscriberCount() {
        return subscribers.size();
    }

    private void broadcastSnapshot() {
        PointSnapshot snapshot = snapshot();
        broadcast("snapshot", snapshot);
    }

    private void broadcast(String event, Object payload) {
        for (SseEmitter emitter : subscribers) {
            try {
                send(emitter, event, payload);
            } catch (IOException ex) {
                subscribers.remove(emitter);
                try {
                    emitter.completeWithError(ex);
                } catch (RuntimeException ignored) {
                    // The client is already gone.
                }
            }
        }
    }

    private void sendHeartbeats() {
        for (SseEmitter emitter : subscribers) {
            try {
                send(emitter, "heartbeat", Map.of("serverTime", System.currentTimeMillis()));
            } catch (IOException ex) {
                subscribers.remove(emitter);
                try {
                    emitter.complete();
                } catch (RuntimeException ignored) {
                    // The client is already gone.
                }
            }
        }
    }

    private void send(SseEmitter emitter, String event, Object payload) throws IOException {
        synchronized (emitter) {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(payload, MediaType.APPLICATION_JSON));
        }
    }

    private static PointSpec autoSpec(String tag, Object value) {
        String type = value instanceof Boolean ? "boolean" : value instanceof Number ? "number" : "string";
        return new PointSpec(tag, tag, type, "", value, null, null, List.of());
    }

    private static PointSpec mergeSpec(PointSpec existing, PointSpec incoming) {
        return new PointSpec(
                incoming.tag(),
                prefer(incoming.label(), existing.label()),
                prefer(incoming.type(), existing.type()),
                prefer(incoming.unit(), existing.unit()),
                incoming.defaultValue() == null ? existing.defaultValue() : incoming.defaultValue(),
                incoming.min() == null ? existing.min() : incoming.min(),
                incoming.max() == null ? existing.max() : incoming.max(),
                incoming.states() == null || incoming.states().isEmpty()
                        ? existing.states()
                        : incoming.states()
        );
    }

    private static String prefer(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Object normalizeValue(PointSpec spec, Object raw) {
        if (raw == null) {
            return null;
        }
        String type = spec.type() == null ? "" : spec.type();
        if ("number".equalsIgnoreCase(type) && !(raw instanceof Number)) {
            try {
                return Double.parseDouble(String.valueOf(raw).trim());
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        if ("boolean".equalsIgnoreCase(type) && !(raw instanceof Boolean)) {
            String text = String.valueOf(raw).trim().toLowerCase();
            return "true".equals(text) || "1".equals(text) || "on".equals(text)
                    || "yes".equals(text) || "run".equals(text) || "running".equals(text);
        }
        if ("string".equalsIgnoreCase(type) && !(raw instanceof String)) {
            return String.valueOf(raw);
        }
        return raw;
    }

    private static String normalizeQuality(String quality) {
        if (quality == null || quality.isBlank()) {
            return DEFAULT_QUALITY;
        }
        String upper = quality.trim().toUpperCase();
        return switch (upper) {
            case "GOOD", "BAD", "UNCERTAIN" -> upper;
            default -> DEFAULT_QUALITY;
        };
    }

    @PreDestroy
    public void shutdown() {
        heartbeat.shutdownNow();
        for (SseEmitter emitter : subscribers) {
            try {
                emitter.complete();
            } catch (RuntimeException ignored) {
                // Already closed.
            }
        }
        subscribers.clear();
        log.info("PointService stopped");
    }
}
