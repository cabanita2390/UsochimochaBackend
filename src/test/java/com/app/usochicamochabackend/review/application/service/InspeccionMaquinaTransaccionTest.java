package com.app.usochicamochabackend.review.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.notifications.application.NotificationService;
import com.app.usochicamochabackend.review.application.dto.InspectionFormRequest;
import com.app.usochicamochabackend.review.application.port.CreateInspectionOnlyDataUseCase;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;

/**
 * H-25: la inspección de maquinaria se guarda en una transacción; el aviso de imprevisto sale como JSON
 * (la web lee machine.name) y solo después de guardar; un reintento con el mismo UUID no duplica.
 */
@SpringBootTest
@ActiveProfiles("test")
class InspeccionMaquinaTransaccionTest {

    @Autowired private CreateInspectionOnlyDataUseCase useCase;
    @Autowired private MachineRepository machineRepository;
    @Autowired private UserRepositoryJpa userRepository;
    @Autowired private InspectionRepository inspectionRepository;
    @MockitoBean private NotificationService notificationService;

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void imprevistoAvisaConJsonYUnReintentoNoDuplica() {
        UserEntity operario = userRepository.save(UserEntity.builder().username("op.h25." + UUID.randomUUID())
                .fullName("Operario H25").email("h25@example.com").role("OPERARIO").password("x").status(true).build());
        MachineEntity maquina = machineRepository.save(MachineEntity.builder().name("Retro H25").model("416E")
                .status(true).horometroActual(100).build());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(operario.getId(), operario.getUsername()), null, List.of()));

        String uuid = UUID.randomUUID().toString();
        InspectionFormRequest request = new InspectionFormRequest(uuid, true, LocalDateTime.now(), 120.0,
                "BUENO", "BUENO", "BUENO", "BUENO", "BUENO", "BUENO", "MALO", "BUENO", "BUENO", "BUENO", "BUENO",
                "BUENO", "2027-01-01", "NO", null, "Fuga en el motor", operario.getId(), maquina.getId(), null);

        var primera = useCase.createInspectionOnlyData(request);
        var segunda = useCase.createInspectionOnlyData(request);

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(inspectionRepository.findByUUID(uuid)).isPresent();
        verify(notificationService).notifyInspection(argThat(json -> json != null && json.startsWith("{")
                && json.contains("\"machine\"") && json.contains("Retro H25")));
        assertThat(useCase.registradaConUuid(uuid)).map(r -> r.id()).contains(primera.id());
    }
}
