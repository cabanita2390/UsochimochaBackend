package com.app.usochicamochabackend.notifications.infrastructure.repository;

import com.app.usochicamochabackend.notifications.infrastructure.entity.PreventiveAlertEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Las alertas nunca se borran de la tabla: se retiran con status = false (regla de soft-delete). */
@DataJpaTest
@ActiveProfiles("test")
class AlertasBorradoLogicoTest {

    @Autowired
    private PreventiveAlertRepository repo;

    private PreventiveAlertEntity alerta(String activo, String subtipo, String color) {
        return repo.save(PreventiveAlertEntity.builder()
                .assetId(activo).assetType("VEHICLE").alertType("DOCUMENT").alertSubtype(subtipo)
                .colorEstado(color).estado("ACTIVA").descripcion("x")
                .fechaCreacion(LocalDateTime.now()).status(true).build());
    }

    @Test
    void desactivarDejaLaFilaConStatusFalse() {
        Long id = alerta("ABC123", "SOAT", "ROJO").getId();

        assertThat(repo.desactivar(id)).isEqualTo(1);
        assertThat(repo.desactivar(id)).isZero(); // idempotente

        PreventiveAlertEntity enBd = repo.findById(id).orElseThrow();
        assertThat(enBd.getStatus()).isFalse();
        assertThat(enBd.getFechaActualizacion()).isNotNull();
    }

    @Test
    void resolverSoloRetiraElSubtipoYNoBorraFilas() {
        alerta("ABC123", "SOAT", "ROJO");
        alerta("ABC123", "TECNOMECANICA", "AMARILLO");
        long antes = repo.count();

        repo.deleteActiveAlertForAssetAndSubtype("ABC123", "DOCUMENT", "SOAT");

        assertThat(repo.count()).isEqualTo(antes);
        assertThat(repo.findActiveAlertForAsset("ABC123", "DOCUMENT", "SOAT")).isEmpty();
        assertThat(repo.findActiveAlertForAsset("ABC123", "DOCUMENT", "TECNOMECANICA")).isPresent();

        // Después se puede volver a crear la misma alerta: el índice único solo cuenta las activas.
        alerta("ABC123", "SOAT", "ROJO");
        assertThat(repo.findActiveAlertForAsset("ABC123", "DOCUMENT", "SOAT")).isPresent();
    }

    @Test
    void lasVerdesSeRetiranSinBorrarse() {
        alerta("XYZ987", "SOAT", "VERDE");
        long antes = repo.count();

        repo.deleteGreenAlerts();
        repo.deleteActiveAlertForAsset("ABC000", "DOCUMENT");

        assertThat(repo.count()).isEqualTo(antes);
        assertThat(repo.findActiveAlertForAsset("XYZ987", "DOCUMENT", "SOAT")).isEmpty();
    }
}
