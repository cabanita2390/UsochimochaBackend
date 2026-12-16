package com.app.usochicamochabackend.auth.security;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.Principal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Auditoría E2E 2026-12-16: el WebSocket aceptaba conexiones sin token y dejaba que cualquiera
 * publicara en /topic/subestaciones/ordenes (el broker lo reenviaba a la web).
 */
class StompSeguridadInterceptorTest {

    private JwtUtils jwtUtils;
    private UserRepositoryJpa userRepository;
    private StompSeguridadInterceptor interceptor;
    private final MessageChannel canal = mock(MessageChannel.class);

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "secretPassword", "test-secret-key-for-testing-purposes-only-minimum-32-chars");
        ReflectionTestUtils.setField(jwtUtils, "userGenerator", "test-issuer");
        userRepository = mock(UserRepositoryJpa.class);
        when(userRepository.existsActiveById(7L)).thenReturn(true);
        interceptor = new StompSeguridadInterceptor(jwtUtils, userRepository);
    }

    private UsernamePasswordAuthenticationToken auth(long id) {
        return new UsernamePasswordAuthenticationToken(new UserPrincipal(id, "op"), null,
                List.of(new SimpleGrantedAuthority("ROLE_SUPERVISOR_OPERATIVO")));
    }

    private Message<byte[]> frame(StompCommand comando, String autorizacion, String destino, Principal usuario) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(comando);
        if (autorizacion != null) accessor.addNativeHeader("Authorization", autorizacion);
        if (destino != null) accessor.setDestination(destino);
        if (usuario != null) accessor.setUser(usuario);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    @DisplayName("CONNECT con token de acceso válido: deja la sesión con el usuario")
    void connect_conToken_ok() {
        Message<?> salida = interceptor.preSend(
                frame(StompCommand.CONNECT, "Bearer " + jwtUtils.createToken(auth(7L)), null, null), canal);
        Principal usuario = StompHeaderAccessor.wrap(salida).getUser();
        assertThat(usuario).isNotNull();
        assertThat(((UsernamePasswordAuthenticationToken) usuario).getPrincipal())
                .isEqualTo(new UserPrincipal(7L, "op"));
    }

    @Test
    @DisplayName("CONNECT sin token, con token falso, con refresh token o de usuario inactivo: rechazado")
    void connect_sinTokenValido_rechazado() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, null, null, null), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, "Bearer abc", null, null), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                frame(StompCommand.CONNECT, "Bearer " + jwtUtils.createRefreshToken(auth(7L)), null, null), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                frame(StompCommand.CONNECT, "Bearer " + jwtUtils.createToken(auth(8L)), null, null), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("SUBSCRIBE: con sesión a /topic o /user; sin sesión, rechazado")
    void subscribe() {
        assertThatCode(() -> interceptor.preSend(
                frame(StompCommand.SUBSCRIBE, null, "/topic/subestaciones/ordenes", auth(7L)), canal))
                .doesNotThrowAnyException();
        assertThatCode(() -> interceptor.preSend(
                frame(StompCommand.SUBSCRIBE, null, "/user/op/notifications", auth(7L)), canal))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> interceptor.preSend(
                frame(StompCommand.SUBSCRIBE, null, "/topic/subestaciones/ordenes", null), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                frame(StompCommand.SUBSCRIBE, null, "/app/ping", auth(7L)), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("SEND: solo a /app; publicar en /topic (eventos falsos) queda rechazado aunque haya sesión")
    void send() {
        assertThatCode(() -> interceptor.preSend(frame(StompCommand.SEND, null, "/app/ping", auth(7L)), canal))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> interceptor.preSend(
                frame(StompCommand.SEND, null, "/topic/subestaciones/ordenes", auth(7L)), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SEND, null, "/app/ping", null), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("DISCONNECT y otros frames pasan sin exigir nada")
    void disconnect_pasa() {
        assertThatCode(() -> interceptor.preSend(frame(StompCommand.DISCONNECT, null, null, null), canal))
                .doesNotThrowAnyException();
    }
}
