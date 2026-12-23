package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Un repuesto de un elemento: un botón del paso «Repuestos» del móvil. */
public record RepuestoResponse(
        @Schema(example = "12") Long id,
        @Schema(example = "Terminal de ojo 4/0") String nombre,
        @Schema(description = "Unidad de la cantidad", example = "unidad") String unidad,
        @Schema(description = "Cada cuántos meses se cambia; null si no aplica", example = "6") Integer vidaUtilMeses,
        @Schema(description = "Cada cuántas horas de funcionamiento se cambia; null si no aplica") Integer vidaUtilHoras,
        @Schema(description = "Lo escribió un operario con «Otro»: falta revisarlo") Boolean provisional,
        @Schema(description = "Visitas donde se cambió; solo en las listas compartidas de Configuración") Long visitas,
        @Schema(description = "«Por revisar»: quién lo escribió; solo en las listas compartidas") String operario,
        @Schema(description = "«Por revisar»: cuándo lo escribió; solo en las listas compartidas") LocalDate fecha
) {
    public static RepuestoResponse fromEntity(RepuestoEntity r) {
        return new RepuestoResponse(r.getId(), r.getNombre(), r.getUnidad(), r.getVidaUtilMeses(),
                r.getVidaUtilHoras(), r.getProvisional(), null, null, null);
    }

    /** Con las visitas que lo usan y, si está «Por revisar», quién y cuándo lo escribió (la primera visita). */
    public static RepuestoResponse conUso(RepuestoEntity r, long visitas, EjecucionEntity primera) {
        boolean porRevisar = Boolean.TRUE.equals(r.getProvisional()) && primera != null;
        return new RepuestoResponse(r.getId(), r.getNombre(), r.getUnidad(), r.getVidaUtilMeses(),
                r.getVidaUtilHoras(), r.getProvisional(), visitas, porRevisar ? Nombres.de(primera.getUsuario()) : null,
                porRevisar ? primera.getFecha() : null);
    }
}
