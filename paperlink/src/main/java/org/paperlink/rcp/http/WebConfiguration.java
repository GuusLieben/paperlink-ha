package org.paperlink.rcp.http;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
public class WebConfiguration implements WebMvcConfigurer, WebSocketConfigurer {
    private final TagEvents tagEvents;

    public WebConfiguration(TagEvents tagEvents) { this.tagEvents = tagEvents; }

    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**").addResourceLocations("classpath:/web/");
    }

    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(tagEvents, "/ws");
        // Default same-origin browser policy; Home Assistant's non-browser client
        // does not need a cross-origin browser WebSocket exception.
    }
}
