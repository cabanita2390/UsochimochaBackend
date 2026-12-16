package com.app.usochicamochabackend.update.application.dto;

import com.app.usochicamochabackend.update.infrastructure.entity.BrandEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PerformChangeHydraulicOilRequest(
        Long machineId,
        LocalDateTime dateTime,
        Long brandId,
        Double quantity,
        Double currentHourMeter,
        Integer averageHoursChange,
        /** UUID del cambio pendiente en el móvil (reintentos sin duplicar); null en la web y en móviles viejos. */
        String uuidCliente
) {
    /** Sin uuidCliente: la web (corrección) y clientes anteriores a V64. */
    public PerformChangeHydraulicOilRequest(Long machineId, LocalDateTime dateTime, Long brandId, Double quantity,
                  Double currentHourMeter, Integer averageHoursChange) {
        this(machineId, dateTime, brandId, quantity, currentHourMeter, averageHoursChange, null);
    }
}