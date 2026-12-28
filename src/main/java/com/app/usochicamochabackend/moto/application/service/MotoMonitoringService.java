package com.app.usochicamochabackend.moto.application.service;

import com.app.usochicamochabackend.catalog.infrastructure.repository.UbicacionRepository;
import com.app.usochicamochabackend.moto.application.dto.MotoMonitoringDTO;
import com.app.usochicamochabackend.moto.application.port.MotoMonitoringUseCase;
import com.app.usochicamochabackend.shared.calculator.OilChangeAlertCalculator;
import com.app.usochicamochabackend.shared.dto.AlertStatus;
import com.app.usochicamochabackend.vehicle.application.service.DocumentStatusCalculator;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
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
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MotoMonitoringService implements MotoMonitoringUseCase {

    private static final Logger logger = LoggerFactory.getLogger(MotoMonitoringService.class);

    private final VehicleRepository vehicleRepository;
    private final InspPreOperativaRepository inspectionRepository;
    private final VehicleOilChangeRepository oilChangeRepository;
    private final UbicacionRepository ubicacionRepository;
    private final DocumentStatusCalculator documentStatusCalculator;
    private final OilStatusCalculator oilStatusCalculator;

    /** Cuatro consultas en total, haya las motos que haya. La transacción mantiene una sola sesión para las cuatro. */
    @Override
    @Transactional(readOnly = true)
    public List<MotoMonitoringDTO> getConsolidatedMonitoring() {
        logger.info("Iniciando obtención de monitoreo consolidado de motocicletas");
        long startTime = System.currentTimeMillis();

        try {
            List<VehicleEntity> motos = vehicleRepository.findAllByTipoName("MOTOCICLETA");
            logger.debug("Se obtuvieron {} motocicletas", motos.size());

            List<MotoMonitoringDTO> result = new ArrayList<>();
            if (motos.isEmpty()) return result;

            List<Integer> ids = motos.stream().map(VehicleEntity::getIdVehiculo).toList();
            Map<Integer, InspPreOperativaEntity> ultimasInspecciones = new HashMap<>();
            inspectionRepository.findUltimasPorVehiculo(ids)
                    .forEach(i -> ultimasInspecciones.putIfAbsent(i.getIdVehiculo(), i));
            Map<Integer, VehicleOilChangeEntity> ultimosCambios = new HashMap<>();
            oilChangeRepository.findUltimosPorVehiculo(ids)
                    .forEach(c -> ultimosCambios.putIfAbsent(c.getVehicle().getIdVehiculo(), c));
            Set<Integer> idsUbicaciones = ultimasInspecciones.values().stream()
                    .map(InspPreOperativaEntity::getIdUbicacion).filter(Objects::nonNull).collect(Collectors.toSet());
            Map<Integer, String> ubicaciones = new HashMap<>();
            ubicacionRepository.findAllById(idsUbicaciones)
                    .forEach(u -> ubicaciones.put(u.getId(), u.getNombreUbicacion()));

            for (VehicleEntity moto : motos) {
                Integer id = moto.getIdVehiculo();
                result.add(buildMonitoringDTO(moto, ultimasInspecciones.get(id), ultimosCambios.get(id), ubicaciones));
            }

            long duration = System.currentTimeMillis() - startTime;
            logger.info("Monitoreo consolidado completado: {} motocicletas en {} ms",
                result.size(), duration);

            return result;

        } catch (Exception e) {
            logger.error("Error al obtener monitoreo consolidado de motocicletas", e);
            throw e;
        }
    }

    private MotoMonitoringDTO buildMonitoringDTO(VehicleEntity moto, InspPreOperativaEntity insp,
                                                 VehicleOilChangeEntity ultimoCambio, Map<Integer, String> ubicaciones) {
        Long daysSinceReport = null;
        LocalDateTime lastReportDate = moto.getFechaUltimoReporte();
        String estadoMoto = "Optimo";
        String novedad = "Ninguna";
        String unidadUltimoReporte = null;

        if (insp != null) {
            lastReportDate = insp.getFechaRegistro();
            daysSinceReport = ChronoUnit.DAYS.between(lastReportDate.toLocalDate(), LocalDate.now());
            estadoMoto = insp.getEstadoVehiculo() != null ? insp.getEstadoVehiculo() : "Regular";
            novedad = (insp.getObservacionesFinales() != null && !insp.getObservacionesFinales().isBlank())
                      ? insp.getObservacionesFinales() : "Ninguna";
            Integer idUb = insp.getIdUbicacion();
            if (idUb != null) {
                unidadUltimoReporte = ubicaciones.get(idUb);
            }
        } else if (lastReportDate != null) {
            daysSinceReport = ChronoUnit.DAYS.between(lastReportDate.toLocalDate(), LocalDate.now());
        }

        String ubicacionCatalogo = null;
        if (moto.getUbicacionBase() != null) {
            ubicacionCatalogo = moto.getUbicacionBase().getNombreUbicacion();
        }

        return new MotoMonitoringDTO(
            moto.getBelongsTo(),
            ubicacionCatalogo,
            unidadUltimoReporte,
            moto.getPlaca(),
            moto.getKilometrajeActual(),
            toMotoDocumentStatus(documentStatusCalculator.calculate(moto.getDocumentos(), "SOAT")),
            toMotoDocumentStatus(documentStatusCalculator.calculate(moto.getDocumentos(), "TECNOMECANICA")),
            getOilStatus(moto, ultimoCambio),
            estadoMoto,
            lastReportDate,
            daysSinceReport,
            novedad
        );
    }

    private MotoMonitoringDTO.DocumentStatus toMotoDocumentStatus(DocumentStatusCalculator.DocumentStatus ds) {
        if (ds == null) return null;
        return new MotoMonitoringDTO.DocumentStatus(ds.fechaVencimiento(), ds.diasRestantes(), ds.estado());
    }

    private MotoMonitoringDTO.OilStatus getOilStatus(VehicleEntity moto, VehicleOilChangeEntity ultimoCambio) {
        if (ultimoCambio == null) {
            logger.debug("Sin historial de cambio de aceite para motocicleta: {}", moto.getPlaca());
            return null;
        }

        var oilStatus = oilStatusCalculator.calculate(ultimoCambio, moto.getKilometrajeActual());

        if (oilStatus == null) return null;

        // Cálculo unificado de alerta usando OilChangeAlertCalculator
        int kmActual = moto.getKilometrajeActual() != null ? moto.getKilometrajeActual() : 0;
        long distanceSinceChange = kmActual - oilStatus.kmCambio();
        AlertStatus alertStatus = OilChangeAlertCalculator.calculateAlert(
            distanceSinceChange,
            oilStatus.intervalKm().longValue()
        );

        return new MotoMonitoringDTO.OilStatus(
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
