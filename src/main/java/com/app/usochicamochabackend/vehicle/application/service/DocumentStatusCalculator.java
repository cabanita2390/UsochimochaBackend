package com.app.usochicamochabackend.vehicle.application.service;

import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.DocumentacionYElementosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.DocumentacionYElementosRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

/**
 * Calcula el estado de documentos (SOAT, TECNOMECANICA, etc.)
 * Reutilizable en VehicleMonitoringService, MotoMonitoringService y MachineryMonitoringService
 */
@Service
@RequiredArgsConstructor
public class DocumentStatusCalculator {

    private final DocumentacionYElementosRepository documentRepository;

    public record DocumentStatus(
        LocalDate fechaVencimiento,
        Long diasRestantes,
        String estado
    ) {}

    /**
     * Calcula el estado de un documento basado en días restantes hasta vencimiento
     * @param vehicleId ID del vehículo/máquina
     * @param type Tipo de documento (SOAT, TECNOMECANICA, etc.)
     * @return DocumentStatus con fecha, días restantes y estado (Vigente, Proximo a Vencer, Vencido)
     */
    public DocumentStatus calculate(Integer vehicleId, String type) {
        return estado(documentRepository.findLatestByVehiculoAndTipo(vehicleId, type));
    }

    /**
     * Lo mismo, sobre documentos ya cargados: así un listado no consulta la base por cada vehículo.
     * El vigente se elige igual que en {@code findLatestByVehiculoAndTipo}.
     */
    public DocumentStatus calculate(Collection<DocumentacionYElementosEntity> documentos, String type) {
        return estado(documentos.stream()
                .filter(d -> type.equals(d.getTipoDocumento()) && !Boolean.FALSE.equals(d.getActivo()))
                .max(Comparator.comparing(DocumentacionYElementosEntity::getIdDocumento)));
    }

    private static DocumentStatus estado(Optional<DocumentacionYElementosEntity> doc) {
        if (doc.isEmpty()) return null;

        LocalDate expiry = doc.get().getFechaVencimiento();
        long days = ChronoUnit.DAYS.between(LocalDate.now(), expiry);
        String estado;

        if (days >= 15) {
            estado = "Vigente";
        } else if (days >= 0) {
            estado = "Proximo a Vencer";
        } else {
            estado = "Vencido";
        }

        return new DocumentStatus(expiry, days, estado);
    }
}
