package com.sastadawa.service;

import com.sastadawa.model.StepEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Streams each processing step to the browser as it happens (Server-Sent Events).
 * Keeps a history per scan, so a browser that connects late, or reconnects, still gets every step
 * and the final "done" / "error" event.
 */
@Component
public class StepPublisher {

    private record Sent(String name, Object data) { }

    private final Map<String, Set<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<String, List<Sent>> history = new ConcurrentHashMap<>();
    private final Map<String, Boolean> finished = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String scanId) {
        SseEmitter emitter = new SseEmitter(90_000L);
        synchronized (lock(scanId)) {
            history.getOrDefault(scanId, List.of()).forEach(s -> send(emitter, s));
            if (finished.containsKey(scanId)) {
                emitter.complete();
                return emitter;
            }
            emitters.computeIfAbsent(scanId, k -> ConcurrentHashMap.newKeySet()).add(emitter);
        }
        Runnable remove = () -> {
            var set = emitters.get(scanId);
            if (set != null) set.remove(emitter);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        return emitter;
    }

    public void publish(String scanId, StepEvent step) {
        emit(scanId, new Sent("message", step), false);
    }

    public void done(String scanId) {
        emit(scanId, new Sent("done", scanId), true);
    }

    public void error(String scanId, String message) {
        emit(scanId, new Sent("error", Map.of("message", message)), true);
    }

    public List<StepEvent> steps(String scanId) {
        return history.getOrDefault(scanId, List.of()).stream()
                .filter(s -> s.data() instanceof StepEvent).map(s -> (StepEvent) s.data()).toList();
    }

    private void emit(String scanId, Sent event, boolean last) {
        synchronized (lock(scanId)) {
            history.computeIfAbsent(scanId, k -> new CopyOnWriteArrayList<>()).add(event);
            if (last) finished.put(scanId, true);
            var set = last ? emitters.remove(scanId) : emitters.get(scanId);
            if (set == null) return;
            for (SseEmitter e : set) {
                send(e, event);
                if (last) e.complete();
            }
        }
    }

    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    private Object lock(String scanId) {
        return locks.computeIfAbsent(scanId, k -> new Object());
    }

    private static void send(SseEmitter emitter, Sent s) {
        try {
            if ("message".equals(s.name())) emitter.send(s.data());
            else emitter.send(SseEmitter.event().name(s.name()).data(s.data()));
        } catch (IOException | IllegalStateException ignored) {
            // browser went away; history still has the event for a reconnect
        }
    }
}
