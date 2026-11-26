package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un repuesto cambiado en una visita, tal como quedó registrado. */
public record RepuestoVisitaResponse(
        Long id,
        @Schema(description = "Equipo; null si el conjunto no tenía equipos cargados") Long equipoId,
        @Schema(example = "Motor eléctrico 3") String equipoNombre,
        Long conjuntoId,
        @Schema(example = "Motores") String conjuntoNombre,
        Long elementoId,
        @Schema(example = "Borneras de potencia") String elementoNombre,
        @Schema(description = "«Se cambió completo»") Boolean elementoCompleto,
        @Schema(description = "Repuesto del catálogo; null si fue «Se cambió completo»") Long repuestoId,
        @Schema(example = "Terminal de ojo 4/0") String repuestoNombre,
        @Schema(description = "El repuesto todavía está «Por revisar» en Configuración") Boolean porRevisar,
        @Schema(example = "1") BigDecimal cantidad,
        @Schema(example = "unidad") String unidad,
        @Schema(description = "Próximo cambio por fecha; null si no tiene vida útil en meses") LocalDate proximoCambioFecha,
        @Schema(description = "Próximo cambio por horas; null si no tiene vida útil en horas") Integer proximoCambioHoras
) {
    public static RepuestoVisitaResponse fromEntity(EjecucionRepuestoEntity r) {
        return new RepuestoVisitaResponse(r.getId(),
                r.getEquipo() != null ? r.getEquipo().getId() : null,
                r.getEquipo() != null ? r.getEquipo().getNombre() : null,
                r.getConjunto() != null ? r.getConjunto().getId() : null,
                r.getConjunto() != null ? r.getConjunto().getNombre() : null,
                r.getElemento().getId(), r.getElemento().getNombre(), r.getElementoCompleto(),
                r.getRepuesto() != null ? r.getRepuesto().getId() : null,
                r.getRepuestoNombre(),
                r.getRepuesto() != null && Boolean.TRUE.equals(r.getRepuesto().getProvisional()),
                r.getCantidad(), r.getUnidad(), r.getProximoCambioFecha(), r.getProximoCambioHoras());
    }
}
