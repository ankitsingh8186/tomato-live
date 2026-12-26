package com.tomato.live.tracking;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class TrackingService {
    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID orderId, Object initialSnapshot) {
        SseEmitter emitter = new SseEmitter(0L);
        CopyOnWriteArrayList<SseEmitter> emitters = subscribers.computeIfAbsent(orderId, ignored -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);
        emitter.onCompletion(() -> remove(orderId, emitter));
        emitter.onTimeout(() -> remove(orderId, emitter));
        emitter.onError(error -> remove(orderId, emitter));
        try { emitter.send(SseEmitter.event().name("snapshot").data(initialSnapshot)); }
        catch (IOException ex) { remove(orderId, emitter); }
        return emitter;
    }

    public void publish(UUID orderId, String eventName, Object payload) {
        List<SseEmitter> emitters = subscribers.get(orderId);
        if (emitters == null || emitters.isEmpty()) return;
        for (SseEmitter emitter : emitters) {
            try { emitter.send(SseEmitter.event().name(eventName).data(payload)); }
            catch (IOException | IllegalStateException ex) { remove(orderId, emitter); }
        }
    }

    private void remove(UUID orderId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = subscribers.get(orderId);
        if (emitters != null) {
            emitters.remove(emitter);
            if (emitters.isEmpty()) subscribers.remove(orderId, emitters);
        }
    }
}
