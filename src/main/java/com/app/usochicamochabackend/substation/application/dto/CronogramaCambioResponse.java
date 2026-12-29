package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Un cambio del historial del cronograma (V79). */
public record CronogramaCambioResponse(
        @Schema(description = "La publicación que lo aplicó; null si es de una solicitud") Long publicacionId,
        @Schema(description = "La solicitud que lo pidió; null si es de una publicación") Long solicitudId,
        @Schema(description = "ALTA, BAJA o SEMANA") String tipo,
        Long estacionId,
        String estacionNombre,
        Long actividadId,
        String actividadNombre,
        @Schema(description = "1..12; null = sin mes") Integer mes,
        @Schema(description = "La semana que tenía (BAJA, SEMANA)") Integer semanaAntes,
        @Schema(description = "La semana que queda (ALTA, SEMANA)") Integer semana
) {
}
