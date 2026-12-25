package org.paperlink.rcp.http;

import jakarta.annotation.PreDestroy;
import org.paperlink.rcp.service.Services;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TagEvents extends TextWebSocketHandler {
    private record Client(WebSocketSession session, Map<String, Map<String,Object>> previous) {}

    private static final Logger LOG = LoggerFactory.getLogger(TagEvents.class);
    private final Services services;
    private final ObjectMapper json;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();

    public TagEvents(Services services, ObjectMapper json) {
        this.services = services;
        this.json = json;
    }

    @Override public void afterConnectionEstablished(WebSocketSession session) {
        clients.put(session.getId(), new Client(new ConcurrentWebSocketSessionDecorator(session, 1000, 64 * 1024),
                new HashMap<>()));
    }

    @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        clients.remove(session.getId());
    }

    @Override public void handleTransportError(WebSocketSession session, Throwable error) {
        remove(session);
    }

    @Scheduled(fixedDelay = 2000)
    public void publish() {
        if (clients.isEmpty()) return;
        try {
            var tags = services.repository().listTags();
            var entries = tags.stream().map(LegacyTag::serialize).toList();
            for (Client client : clients.values()) {
                WebSocketSession session = client.session();
                try {
                    if (!session.isOpen()) {
                        clients.remove(session.getId());
                        continue;
                    }
                    for (var entry : entries) {
                        String mac = (String) entry.get("mac");
                        if (!entry.equals(client.previous().get(mac))) {
                            send(session, Map.of("tags", List.of(entry)));
                            client.previous().put(mac, entry);
                        }
                    }
                    send(session, Map.of("sys", Map.of("recordcount", tags.size(),
                            "currtime", Instant.now().getEpochSecond(), "channel", services.config().channel())));
                } catch (IOException | RuntimeException e) {
                    remove(session);
                }
            }
        } catch (RuntimeException e) { LOG.warn("Unable to publish tag events", e); }
    }

    private void send(WebSocketSession session, Object message) throws IOException {
        session.sendMessage(new TextMessage(json.writeValueAsString(message)));
    }

    private void remove(WebSocketSession session) {
        clients.remove(session.getId());
        try { session.close(); }
        catch (IOException e) { LOG.debug("Unable to close WebSocket", e); }
    }

    @PreDestroy
    public void close() {
        for (Client client : clients.values()) remove(client.session());
    }
}
