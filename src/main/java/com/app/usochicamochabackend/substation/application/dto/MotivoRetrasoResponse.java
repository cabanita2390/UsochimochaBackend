package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.MotivoRetrasoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

/** Un motivo de «¿Por qué no se hizo a tiempo?», con cuántas visitas lo usaron. */
public record MotivoRetrasoResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "Faltaron repuestos o materiales") String nombre,
        Integer orden,
        Boolean activo,
        @Schema(description = "Visitas registradas con este motivo") Long visitas
) {
    public static MotivoRetrasoResponse fromEntity(MotivoRetrasoEntity m, long visitas) {
        return new MotivoRetrasoResponse(m.getId(), m.getNombre(), m.getOrden(), m.getStatus(), visitas);
    }
}
