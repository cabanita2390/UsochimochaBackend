package com.app.usochicamochabackend.config;

import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.security.StompSeguridadInterceptor;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtUtils jwtUtils;
    private final UserRepositoryJpa userRepository;

    /** Los mismos orígenes que el CORS de la API (ver SecurityConfig). */
    @org.springframework.beans.factory.annotation.Value(SecurityConfig.PROPIEDAD_ORIGENES)
    private java.util.List<String> origenesWeb;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // Broker simple en memoria para los destinos /topic (solo el servidor publica: ver
        // StompSeguridadInterceptor).
        config.enableSimpleBroker("/topic");
        // Mensajes del cliente a los @MessageMapping.
        config.setApplicationDestinationPrefixes("/app");
        config.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Mismos orígenes que el CORS de la API (antes "*"). La autenticación va en el CONNECT.
        String[] origenes = origenesWeb.toArray(String[]::new);
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(origenes)
                .withSockJS();
        registry.addEndpoint("/ws-direct")
                .setAllowedOriginPatterns(origenes);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new StompSeguridadInterceptor(jwtUtils, userRepository));
        registration.taskExecutor().corePoolSize(4).maxPoolSize(8);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.taskExecutor().corePoolSize(4).maxPoolSize(8);
    }
}
