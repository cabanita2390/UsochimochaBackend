package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Panel de celda (1 estación) o Asignación masiva (varias). Todo queda en BORRADOR. */
public record AsignarCitasRequest(
        @Schema(description = "Año del cronograma", example = "2026") @NotNull Integer anio,
        @Schema(description = "Actividad activa", example = "3") @NotNull Long actividadId,
        @Schema(description = "Estaciones", example = "[1, 4, 7]") @NotEmpty List<Long> estacionIds,
        @Schema(description = "Meses 1-12; vacío o null con sinMes", example = "[10, 11, 12]") List<Integer> meses,
        @Schema(description = "«Sin mes fijo» (V62): una cita por estación, sin mes, con plazo hasta el 31/12; "
                + "no lleva meses. null = false (clientes anteriores)")
        Boolean sinMes,
        @Schema(description = "Semana del mes 1-4 en cada mes elegido (V76); null = sin semana. No va con sinMes", example = "2")
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(4) Integer semana
) {
    /** Con meses (clientes anteriores a V62). */
    public AsignarCitasRequest(Integer anio, Long actividadId, List<Long> estacionIds, List<Integer> meses) {
        this(anio, actividadId, estacionIds, meses, null, null);
    }

    /** Sin semana (clientes anteriores a V76). */
    public AsignarCitasRequest(Integer anio, Long actividadId, List<Long> estacionIds, List<Integer> meses, Boolean sinMes) {
        this(anio, actividadId, estacionIds, meses, sinMes, null);
    }
}
