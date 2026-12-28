package com.app.usochicamochabackend.update.application.service;

import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import com.app.usochicamochabackend.update.infrastructure.entity.VehicleOilChangeEntity;
import com.app.usochicamochabackend.update.infrastructure.repository.VehicleOilChangeRepository;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspPreOperativaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.stream.Stream;

/**
 * Devuelve el kilometraje de un vehículo o moto cuando se corrige o se elimina el registro que lo
 * había fijado. Antes un tanqueo o un cambio de aceite con un dígito de más dejaba el kilometraje
 * alto aunque se corrigiera: la alerta de aceite seguía en rojo y el celular no dejaba guardar la
 * inspección (el km real era menor al registrado).
 */
@Component
@RequiredArgsConstructor
public class LecturaKilometrajeVehiculo {

    private final VehicleRepository vehicleRepository;
    private final VehicleOilChangeRepository vehicleOilChangeRepository;
    private final InspPreOperativaRepository inspPreOperativaRepository;
    private final RefuelingRecordsRepository refuelingRecordsRepository;
    private final AssetFuelConfigRepository assetFuelConfigRepository;

    /**
     * Llamar con el registro ya corregido o eliminado. Solo actúa si el kilometraje actual es justo el
     * que tenía ese registro; si otro lo cambió después (inspección o corrección a mano), no lo toca.
     */
    public void devolverSiLaFijo(Integer idVehiculo, Integer lecturaAnterior) {
        if (idVehiculo == null || lecturaAnterior == null || lecturaAnterior <= 0) {
            return;
        }
        vehicleRepository.findById(idVehiculo)
                .filter(v -> lecturaAnterior.equals(v.getKilometrajeActual()))
                .ifPresent(v -> {
                    Integer vigente = mayorRegistrada(idVehiculo);
                    if (vigente != null && !vigente.equals(v.getKilometrajeActual())) {
                        v.setKilometrajeActual(vigente);
                        vehicleRepository.save(v);
                    }
                });
    }

    private Integer mayorRegistrada(Integer idVehiculo) {
        Integer inspeccion = inspPreOperativaRepository.findUltimaConKilometraje(idVehiculo)
                .map(InspPreOperativaEntity::getKilometrajeReportado).orElse(null);
        Integer aceite = vehicleOilChangeRepository
                .findFirstByVehicleIdVehiculoAndStatusOrderByDateStampDescIdDesc(idVehiculo, true)
                .map(VehicleOilChangeEntity::getKmAtChange).orElse(null);
        Integer tanqueo = tanqueaPorHoras(idVehiculo) ? null
                : refuelingRecordsRepository.findUltimoConLecturaPorVehicleId(idVehiculo)
                        .map(t -> (int) Math.round(t.getHorometroKm().doubleValue())).orElse(null);
        return Stream.of(inspeccion, aceite, tanqueo)
                .filter(Objects::nonNull).filter(km -> km > 0)
                .max(Integer::compare).orElse(null);
    }

    private boolean tanqueaPorHoras(Integer idVehiculo) {
        return assetFuelConfigRepository.findByVehicleId(idVehiculo)
                .map(c -> c.getUnidadConsumo() != null && c.getUnidadConsumo().startsWith("HORA_"))
                .orElse(false);
    }
}
