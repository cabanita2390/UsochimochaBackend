package com.app.usochicamochabackend.auth.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.AuthRequest;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.notifications.application.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** H-09: el login no debe dejar saber si un usuario existe. */
class LoginMensajeUnicoTest {

    private final UserRepositoryJpa repo = mock(UserRepositoryJpa.class);
    private final PasswordEncoder encoder = spy(new BCryptPasswordEncoder(4));
    private final UserDetailsServiceImp servicio = new UserDetailsServiceImp(
            repo, encoder, mock(JwtUtils.class), mock(SaveActionUseCase.class), mock(NotificationService.class));

    @Test
    void usuarioInexistenteYClaveMalaDanElMismoMensaje() {
        UserEntity juan = UserEntity.builder().id(1L).username("juan").role("OPERARIO")
                .password(encoder.encode("buena-clave")).status(true).build();
        when(repo.findActiveByUsername("juan")).thenReturn(Optional.of(juan));
        when(repo.findActiveByUsername("nadie")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.login(new AuthRequest("nadie", "x")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(UserDetailsServiceImp.CREDENCIALES_INVALIDAS);
        assertThatThrownBy(() -> servicio.login(new AuthRequest("juan", "mala")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(UserDetailsServiceImp.CREDENCIALES_INVALIDAS);
    }

    @Test
    void conUsuarioInexistenteTambienSeComparaUnHash() {
        when(repo.findActiveByUsername("nadie")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.login(new AuthRequest("nadie", "x")));

        // Sin esta comparación la respuesta sale mucho más rápido y delata que el usuario no existe.
        verify(encoder).matches(eq("x"), anyString());
    }
}
