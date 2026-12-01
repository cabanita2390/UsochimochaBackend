package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

/** Un repuesto de un elemento: un botón del paso «Repuestos» del móvil. */
public record RepuestoResponse(
        @Schema(example = "12") Long id,
        @Schema(example = "Terminal de ojo 4/0") String nombre,
        @Schema(description = "Unidad de la cantidad", example = "unidad") String unidad,
        @Schema(description = "Cada cuántos meses se cambia; null si no aplica", example = "6") Integer vidaUtilMeses,
        @Schema(description = "Cada cuántas horas de funcionamiento se cambia; null si no aplica") Integer vidaUtilHoras,
        @Schema(description = "Lo escribió un operario con «Otro»: falta revisarlo") Boolean provisional
) {
    public static RepuestoResponse fromEntity(RepuestoEntity r) {
        return new RepuestoResponse(r.getId(), r.getNombre(), r.getUnidad(), r.getVidaUtilMeses(),
                r.getVidaUtilHoras(), r.getProvisional());
    }
}
