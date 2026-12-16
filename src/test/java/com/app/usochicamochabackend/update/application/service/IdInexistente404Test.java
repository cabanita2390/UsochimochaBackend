package com.app.usochicamochabackend.update.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.actions.application.service.ActionsService;
import com.app.usochicamochabackend.actions.infrastructure.repository.ActionRepository;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.update.application.dto.BrandRequest;
import com.app.usochicamochabackend.update.infrastructure.repository.BrandRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** H-15: ids inexistentes respondían 500 (RuntimeException / NullPointerException); ahora 404 o 400 en español. */
class IdInexistente404Test {

    private final BrandRepository brandRepository = mock(BrandRepository.class);
    private final BrandService brandService = new BrandService(brandRepository, mock(SaveActionUseCase.class),
            mock(com.app.usochicamochabackend.notifications.application.NotificationService.class));

    @Test
    void marcaInexistente404() {
        when(brandRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> brandService.getBrandById(999L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("No existe la marca de aceite 999");
        assertThatThrownBy(() -> brandService.deleteBrandById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void marcaSinNombre400() {
        assertThatThrownBy(() -> brandService.createBrand(new BrandRequest("MOTOR", "  ")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("nombre");
    }

    @Test
    void accionesDeUsuarioInexistente404() {
        UserRepositoryJpa users = mock(UserRepositoryJpa.class);
        when(users.getUserEntityById(999L)).thenReturn(null);
        ActionsService actions = new ActionsService(users, mock(ActionRepository.class),
                mock(com.app.usochicamochabackend.notifications.application.NotificationService.class));

        assertThatThrownBy(() -> actions.getAllActionsByUserId(999L, Pageable.unpaged()))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("No existe el usuario 999");
    }
}
