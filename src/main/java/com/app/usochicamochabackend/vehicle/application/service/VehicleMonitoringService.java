package com.app.usochicamochabackend.vehicle.application.service;

import com.app.usochicamochabackend.shared.calculator.OilChangeAlertCalculator;
import com.app.usochicamochabackend.shared.dto.AlertStatus;
import com.app.usochicamochabackend.vehicle.application.dto.VehicleMonitoringDTO;
import com.app.usochicamochabackend.vehicle.application.port.VehicleMonitoringUseCase;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspPreOperativaRepository;
import com.app.usochicamochabackend.update.infrastructure.entity.VehicleOilChangeEntity;
import com.app.usochicamochabackend.update.infrastructure.repository.VehicleOilChangeRepository;
import com.app.usochicamochabackend.update.application.service.OilStatusCalculator;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VehicleMonitoringService implements VehicleMonitoringUseCase {

    private static final Logger logger = LoggerFactory.getLogger(VehicleMonitoringService.class);

    private final VehicleRepository vehicleRepository;
    private final InspPreOperativaRepository inspectionRepository;
    private final VehicleOilChangeRepository oilChangeRepository;
    private final DocumentStatusCalculator documentStatusCalculator;
    private final OilStatusCalculator oilStatusCalculator;

    /** Tres consultas en total, haya los vehículos que haya. La transacción mantiene una sola sesión para las tres. */
    @Override
    @Transactional(readOnly = true)
    public List<VehicleMonitoringDTO> getConsolidatedMonitoring() {
        logger.info("Iniciando obtención de monitoreo consolidado de vehículos");
        long startTime = System.currentTimeMillis();

        try {
            List<VehicleEntity> vehicles = vehicleRepository.findAllByTipoNameNot("MOTOCICLETA");
            logger.debug("Se obtuvieron {} vehículos (sin motos)", vehicles.size());

            List<VehicleMonitoringDTO> result = new ArrayList<>();
            if (vehicles.isEmpty()) return result;

            List<Integer> ids = vehicles.stream().map(VehicleEntity::getIdVehiculo).toList();
            Map<Integer, LocalDateTime> ultimasInspecciones = new HashMap<>();
            inspectionRepository.findUltimaFechaPorVehiculo(ids)
                    .forEach(i -> ultimasInspecciones.put(i.getIdVehiculo(), i.getFecha()));
            Map<Integer, VehicleOilChangeEntity> ultimosCambios = new HashMap<>();
            oilChangeRepository.findUltimosPorVehiculo(ids)
                    .forEach(c -> ultimosCambios.putIfAbsent(c.getVehicle().getIdVehiculo(), c));

            for (VehicleEntity vehicle : vehicles) {
                Integer id = vehicle.getIdVehiculo();
                result.add(buildMonitoringDTO(vehicle, ultimasInspecciones.get(id), ultimosCambios.get(id)));
            }

            long duration = System.currentTimeMillis() - startTime;
            logger.info("Monitoreo consolidado completado: {} vehículos en {} ms",
                result.size(), duration);

            return result;

        } catch (Exception e) {
            logger.error("Error al obtener monitoreo consolidado de vehículos", e);
            throw e;
        }
    }

    private VehicleMonitoringDTO buildMonitoringDTO(VehicleEntity vehicle, LocalDateTime ultimaInspeccion,
                                                    VehicleOilChangeEntity ultimoCambio) {
        Long daysSinceReport = null;
        LocalDateTime lastReportDate = vehicle.getFechaUltimoReporte();

        if (lastReportDate == null) {
            lastReportDate = ultimaInspeccion;
        }

        if (lastReportDate != null) {
            daysSinceReport = ChronoUnit.DAYS.between(lastReportDate.toLocalDate(), LocalDate.now());
        }

        return new VehicleMonitoringDTO(
            vehicle.getPlaca(),
            vehicle.getBelongsTo(),
            vehicle.getKilometrajeActual(),
            lastReportDate,
            daysSinceReport,
            toVehicleDocumentStatus(documentStatusCalculator.calculate(vehicle.getDocumentos(), "SOAT")),
            toVehicleDocumentStatus(documentStatusCalculator.calculate(vehicle.getDocumentos(), "TECNOMECANICA")),
            getOilStatus(vehicle, ultimoCambio)
        );
    }

    private VehicleMonitoringDTO.DocumentStatus toVehicleDocumentStatus(DocumentStatusCalculator.DocumentStatus ds) {
        if (ds == null) return null;
        return new VehicleMonitoringDTO.DocumentStatus(ds.fechaVencimiento(), ds.diasRestantes(), ds.estado());
    }

    private VehicleMonitoringDTO.OilStatus getOilStatus(VehicleEntity vehicle, VehicleOilChangeEntity ultimoCambio) {
        if (ultimoCambio == null) {
            logger.debug("Sin historial de cambio de aceite para vehículo: {}", vehicle.getPlaca());
            return null;
        }

        var oilStatus = oilStatusCalculator.calculate(ultimoCambio, vehicle.getKilometrajeActual());

        if (oilStatus == null) return null;

        // Cálculo unificado de alerta usando OilChangeAlertCalculator
        int kmActual = vehicle.getKilometrajeActual() != null ? vehicle.getKilometrajeActual() : 0;
        long distanceSinceChange = kmActual - oilStatus.kmCambio();
        AlertStatus alertStatus = OilChangeAlertCalculator.calculateAlert(
            distanceSinceChange,
            oilStatus.intervalKm().longValue()
        );

        return new VehicleMonitoringDTO.OilStatus(
            oilStatus.brandName(),
            oilStatus.quantity(),
            oilStatus.intervalKm(),
            oilStatus.fechaUltimoCambio(),
            oilStatus.kmCambio(),
            oilStatus.kmProximoCambio(),
            oilStatus.kmParaProximo(),
            oilStatus.diasDesdeUltimoCambio(),
            oilStatus.filtroAire(),
            oilStatus.estado(),
            alertStatus.percentageUsed(),      // % de uso
            alertStatus.color(),                // Color (RED, YELLOW, BLUE, GREEN)
            alertStatus.message()               // Mensaje de alerta
        );
    }
}
