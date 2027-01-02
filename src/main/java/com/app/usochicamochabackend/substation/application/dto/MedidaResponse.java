package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** Algo que se mide al marcar un elemento (D13): el móvil pinta el campo según el tipo. */
public record MedidaResponse(
        @Schema(example = "41") Long id,
        @Schema(example = "Desalineación horizontal inicial") String nombre,
        @Schema(description = "NUMERO, SI_NO u OPCION", example = "NUMERO") String tipo,
        @Schema(description = "Solo NUMERO; null = sin unidad", example = "mm") String unidad,
        @Schema(description = "Solo NUMERO; null = sin tope", example = "-10") BigDecimal minimo,
        @Schema(description = "Solo NUMERO; null = sin tope", example = "10") BigDecimal maximo,
        @Schema(description = "Solo NUMERO: sin decimales") Boolean entero,
        @Schema(description = "Solo OPCION: las opciones en su orden") List<String> opciones,
        @Schema(description = "Grupo con que se muestra; null = sin grupo (V61)", example = "Antes de alinear") String grupo
) {
    public static MedidaResponse fromEntity(MedidaEntity m) {
        return new MedidaResponse(m.getId(), m.getNombre(), m.getTipo(), m.getUnidad(), m.getMinimo(), m.getMaximo(),
                m.getEntero(), m.listaOpciones(), m.getGrupo());
    }
}
