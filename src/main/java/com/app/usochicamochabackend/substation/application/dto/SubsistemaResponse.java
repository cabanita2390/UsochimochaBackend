package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.SubsistemaEntity;
import io.swagger.v3.oas.annotations.media.Schema;

/** Una línea de bombeo de una estación (D12), con cuántos equipos activos tiene. */
public record SubsistemaResponse(
        @Schema(example = "3") Long id,
        Long estacionId,
        @Schema(example = "Ayalas") String estacionNombre,
        @Schema(example = "Subsistema 1") String nombre,
        Integer orden,
        Boolean activo,
        @Schema(description = "Equipos activos en este subsistema") Long equipos
) {
    public static SubsistemaResponse fromEntity(SubsistemaEntity s, long equipos) {
        return new SubsistemaResponse(s.getId(), s.getEstacion().getId(), s.getEstacion().getNombre(), s.getNombre(),
                s.getOrden(), s.getStatus(), equipos);
    }
}
