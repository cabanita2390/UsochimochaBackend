package com.app.usochicamochabackend.user.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.notifications.application.NotificationService;
import com.app.usochicamochabackend.notifications.application.PreventiveAlertCalculationService;
import com.app.usochicamochabackend.notifications.application.PreventiveAlertPersistenceService;
import com.app.usochicamochabackend.user.application.dto.ChangePasswordRequest;
import com.app.usochicamochabackend.user.application.dto.CreateUserRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Auditoría E2E 2026-12-16: crear un usuario aceptaba un rol inventado ("SUPERADMIN", que luego
 * iniciaba sesión), una contraseña de 1 carácter y un correo sin @.
 */
class DatosUsuarioTest {

    private final UserRepositoryJpa repo = mock(UserRepositoryJpa.class);
    private final UserService service = new UserService(repo, mock(PasswordEncoder.class),
            mock(SaveActionUseCase.class), mock(NotificationService.class),
            mock(PreventiveAlertCalculationService.class), mock(PreventiveAlertPersistenceService.class));

    private CreateUserRequest pedido(String rol, String correo, String clave) {
        return new CreateUserRequest("nuevo", "Nuevo Usuario", rol, correo, clave, null, null);
    }

    @Test
    @DisplayName("Solo los tres roles del sistema; se guardan en mayúsculas")
    void rol() {
        assertThat(DatosUsuario.rol(" operario ")).isEqualTo("OPERARIO");
        assertThat(DatosUsuario.rol("SUPERVISOR_OPERATIVO")).isEqualTo("SUPERVISOR_OPERATIVO");
        assertThatThrownBy(() -> DatosUsuario.rol("SUPERADMIN")).hasMessageContaining("El rol debe ser");
        assertThatThrownBy(() -> DatosUsuario.rol(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Correo obligatorio y con formato; contraseña de al menos 8 caracteres")
    void correoYContrasena() {
        assertThat(DatosUsuario.correo(" a@b.co ")).isEqualTo("a@b.co");
        assertThatThrownBy(() -> DatosUsuario.correo("x")).hasMessageContaining("no es válido");
        assertThatThrownBy(() -> DatosUsuario.correo(" ")).hasMessageContaining("obligatorio");
        assertThat(DatosUsuario.contrasena("12345678")).isEqualTo("12345678");
        assertThatThrownBy(() -> DatosUsuario.contrasena("a")).hasMessageContaining("al menos 8");
        assertThatThrownBy(() -> DatosUsuario.contrasena(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("createUser rechaza rol inventado, clave corta o correo inválido sin guardar nada")
    void createUser_rechazaDatosMalos() {
        when(repo.findByUsername(anyString())).thenReturn(Optional.empty());
        when(repo.findActiveByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createUser(pedido("SUPERADMIN", "a@b.co", "clave-segura")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createUser(pedido("OPERARIO", "a@b.co", "a")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createUser(pedido("OPERARIO", "x", "clave-segura")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createUser(
                new CreateUserRequest(" ", "Sin usuario", "OPERARIO", "a@b.co", "clave-segura", null, null)))
                .hasMessageContaining("nombre de usuario");
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("Cambiar la contraseña también exige 8 caracteres")
    void changePassword_corta() {
        when(repo.findActiveById(1L)).thenReturn(Optional.of(UserEntity.builder().id(1L).username("u").build()));
        assertThatThrownBy(() -> service.changePassword(new ChangePasswordRequest(1L, "123")))
                .hasMessageContaining("al menos 8");
        verify(repo, never()).save(any());
    }
}
