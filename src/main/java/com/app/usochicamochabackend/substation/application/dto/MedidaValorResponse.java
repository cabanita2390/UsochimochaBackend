package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionMedidaEntity;
import io.swagger.v3.oas.annotations.media.Schema;

/** Lo medido en un elemento de la visita (D13), con el nombre y la unidad como estaban al registrarlo. */
public record MedidaValorResponse(
        @Schema(example = "41") Long medidaId,
        @Schema(example = "Desalineación horizontal inicial") String nombre,
        @Schema(example = "mm") String unidad,
        @Schema(description = "Número con punto, SI / NO, o el texto de la opción", example = "0.12") String valor,
        @Schema(description = "Grupo de la medida como estaba al registrarla; null = sin grupo (V61)", example = "Antes de alinear")
        String grupo
) {
    /** Sin grupo. */
    public MedidaValorResponse(Long medidaId, String nombre, String unidad, String valor) {
        this(medidaId, nombre, unidad, valor, null);
    }

    public static MedidaValorResponse fromEntity(EjecucionMedidaEntity m) {
        return new MedidaValorResponse(m.getMedida().getId(), m.getNombre(), m.getUnidad(), m.getValor(), m.getGrupo());
    }
}
