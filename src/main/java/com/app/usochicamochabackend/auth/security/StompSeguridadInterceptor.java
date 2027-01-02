package com.app.usochicamochabackend.auth.security;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.auth0.jwt.interfaces.DecodedJWT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

/**
 * Seguridad del WebSocket (STOMP). Antes cualquiera, sin sesión, se conectaba, leía todos los
 * eventos y podía publicar mensajes falsos en /topic/... que el broker reenviaba a la web.
 * <ul>
 *   <li>CONNECT exige el mismo token de acceso que la API (cabecera STOMP {@code Authorization:
 *   Bearer ...}, que la web ya manda) y un usuario activo.</li>
 *   <li>SUBSCRIBE solo a /topic/... o /user/..., y solo con sesión.</li>
 *   <li>SEND solo a /app/... (los @MessageMapping); a /topic/ publica únicamente el servidor.</li>
 * </ul>
 * Una excepción aquí hace que Spring responda un frame ERROR y cierre la conexión.
 */
@Slf4j
public class StompSeguridadInterceptor implements ChannelInterceptor {

    private final JwtUtils jwtUtils;
    private final UserRepositoryJpa userRepository;

    public StompSeguridadInterceptor(JwtUtils jwtUtils, UserRepositoryJpa userRepository) {
        this.jwtUtils = jwtUtils;
        this.userRepository = userRepository;
    }

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand comando = accessor.getCommand();
        switch (comando) {
            case CONNECT, STOMP -> accessor.setUser(autenticar(accessor.getFirstNativeHeader("Authorization")));
            case SUBSCRIBE -> exigirSesionYDestino(accessor, "/topic/", "/user/");
            case SEND -> exigirSesionYDestino(accessor, "/app/");
            default -> {
                // DISCONNECT, UNSUBSCRIBE, ACK, NACK, heartbeats: no requieren nada más.
            }
        }
        return message;
    }

    private UsernamePasswordAuthenticationToken autenticar(String cabecera) {
        if (cabecera == null || !cabecera.startsWith("Bearer ")) {
            throw rechazo("Conexión sin token");
        }
        DecodedJWT jwt;
        try {
            jwt = jwtUtils.verifyToken(cabecera.substring(7));
        } catch (Exception e) {
            throw rechazo("Token inválido o vencido");
        }
        if (!jwtUtils.esTokenDeAcceso(jwt)) {
            throw rechazo("Token no válido como token de acceso");
        }
        Long userId = jwt.getClaim("userId").asLong();
        if (userId == null || !userRepository.existsActiveById(userId)) {
            throw rechazo("Usuario inactivo o inexistente");
        }
        String rol = jwtUtils.extractSpecificClaim(jwt, "role").asString();
        return new UsernamePasswordAuthenticationToken(
                new UserPrincipal(userId, jwtUtils.extractUsername(jwt)), null,
                rol == null ? List.of() : List.of(new SimpleGrantedAuthority(rol)));
    }

    private void exigirSesionYDestino(StompHeaderAccessor accessor, String... prefijos) {
        if (accessor.getUser() == null) {
            throw rechazo(accessor.getCommand() + " sin sesión");
        }
        String destino = accessor.getDestination();
        if (destino == null) {
            throw rechazo(accessor.getCommand() + " sin destino");
        }
        for (String prefijo : prefijos) {
            if (destino.startsWith(prefijo)) {
                return;
            }
        }
        throw rechazo(accessor.getCommand() + " no permitido a " + destino);
    }

    private static MessageDeliveryException rechazo(String causa) {
        log.warn("WebSocket rechazado: {}", causa);
        return new MessageDeliveryException("WebSocket rechazado: " + causa);
    }
}
