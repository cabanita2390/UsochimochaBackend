package com.app.usochicamochabackend.review.web;

import com.app.usochicamochabackend.review.application.dto.InspectionFormRequest;
import com.app.usochicamochabackend.review.application.dto.InspectionFormResponse;
import com.app.usochicamochabackend.review.application.port.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * H-25: crear la inspección es una sola transacción. Si dos envíos de la misma inspección llegan a la
 * vez, el segundo choca con el índice único de uuid y el controlador responde con la que quedó.
 */
class InspeccionMaquinaReintentoTest {

    private final CreateInspectionOnlyDataUseCase crear = mock(CreateInspectionOnlyDataUseCase.class);
    private final InspectionController controller = new InspectionController(crear,
            mock(GetAllInspectionsWithoutImagesUseCase.class), mock(GetInspectionByIdUseCase.class),
            mock(GetInspectionImagesUseCase.class), mock(SaveInspectionImageUseCase.class),
            mock(UpdateInspectionHourMeterUseCase.class));

    private final InspectionFormRequest request = mock(InspectionFormRequest.class);
    private final InspectionFormResponse guardada = mock(InspectionFormResponse.class);

    @Test
    void elSegundoEnvioSimultaneoRecibeLaInspeccionGuardada() throws Exception {
        when(request.UUID()).thenReturn("uuid-1");
        when(guardada.id()).thenReturn(41L);
        when(crear.createInspectionOnlyData(request)).thenThrow(new DataIntegrityViolationException("uk_inspection_uuid"));
        when(crear.registradaConUuid("uuid-1")).thenReturn(Optional.of(guardada));

        var r = controller.createInspection(request);

        assertThat(r.getStatusCode().value()).isEqualTo(201);
        assertThat(r.getBody()).isSameAs(guardada);
    }

    @Test
    void siNoHayNingunaGuardadaElErrorSigue() {
        when(request.UUID()).thenReturn("uuid-2");
        when(crear.createInspectionOnlyData(request)).thenThrow(new DataIntegrityViolationException("otra restricción"));
        when(crear.registradaConUuid("uuid-2")).thenReturn(Optional.empty());

        assertThrows(DataIntegrityViolationException.class, () -> controller.createInspection(request));
    }
}
