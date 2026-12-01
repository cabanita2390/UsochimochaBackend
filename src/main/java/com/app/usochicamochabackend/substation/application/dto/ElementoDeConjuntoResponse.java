package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Un elemento dentro de un conjunto, en el orden en que se muestra. */
public record ElementoDeConjuntoResponse(
        @Schema(description = "ID del elemento (el nombre que se reutiliza entre conjuntos)", example = "4") Long id,
        @Schema(example = "Estado físico") String nombre,
        @Schema(description = "Al marcarlo se escribe cómo se encuentra") Boolean pideDetalle,
        @Schema(description = "Lo agregó un operario con \"Otro\": falta revisarlo") Boolean provisional,
        @Schema(description = "Repuestos de este elemento en este conjunto, en orden (V55)") List<RepuestoResponse> repuestos,
        @Schema(description = "«Se cambió completo»: cada cuántos meses se cambia el elemento entero; null si no aplica (V58)", example = "24")
        Integer vidaUtilMeses,
        @Schema(description = "«Se cambió completo»: cada cuántas horas; null si no aplica (V58)") Integer vidaUtilHoras
) {
    /** Sin repuestos (clientes anteriores a la hoja de vida). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional) {
        this(id, nombre, pideDetalle, provisional, List.of());
    }

    /** Sin vida útil del elemento (anterior a V58). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos) {
        this(id, nombre, pideDetalle, provisional, repuestos, null, null);
    }

    public static ElementoDeConjuntoResponse fromEntity(ConjuntoElementoEntity ce) {
        return fromEntity(ce, List.of());
    }

    public static ElementoDeConjuntoResponse fromEntity(ConjuntoElementoEntity ce, List<RepuestoResponse> repuestos) {
        return new ElementoDeConjuntoResponse(ce.getElemento().getId(), ce.getElemento().getNombre(),
                ce.getPideDetalle(), ce.getProvisional(), repuestos, ce.getVidaUtilMeses(), ce.getVidaUtilHoras());
    }
}
