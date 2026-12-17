package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionMedidaEntity;
import com.app.usochicamochabackend.substation.application.service.CatalogoMedidas;
import io.swagger.v3.oas.annotations.media.Schema;

/** Lo medido en un elemento de la visita (D13), con el nombre y la unidad como estaban al registrarlo. */
public record MedidaValorResponse(
        @Schema(example = "41") Long medidaId,
        @Schema(example = "Desalineación horizontal inicial") String nombre,
        @Schema(example = "mm") String unidad,
        @Schema(description = "Número con punto, SI / NO, o el texto de la opción", example = "0.12") String valor,
        @Schema(description = "Grupo de la medida como estaba al registrarla; null = sin grupo (V61)", example = "Antes de alinear")
        String grupo,
        @Schema(description = "El número se sale del rango que la medida tiene en Configuración: se guardó igual, solo avisa",
                example = "false") Boolean fueraDeRango,
        @Schema(description = "El rango de la medida, para el aviso; null sin rango", example = "-0.05 a 0.05 mm") String rango
) {
    /** Sin grupo. */
    public MedidaValorResponse(Long medidaId, String nombre, String unidad, String valor) {
        this(medidaId, nombre, unidad, valor, null);
    }

    /** Dentro del rango. */
    public MedidaValorResponse(Long medidaId, String nombre, String unidad, String valor, String grupo) {
        this(medidaId, nombre, unidad, valor, grupo, false, null);
    }

    public static MedidaValorResponse fromEntity(EjecucionMedidaEntity m) {
        return new MedidaValorResponse(m.getMedida().getId(), m.getNombre(), m.getUnidad(), m.getValor(), m.getGrupo(),
                CatalogoMedidas.fueraDeRango(m.getMedida(), m.getValor()), CatalogoMedidas.rango(m.getMedida()));
    }
}
