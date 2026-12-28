package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Elemento marcado en una visita, con su conjunto. id y nombre son los del elemento. */
public record ElementoMarcadoResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "Breaker") String nombre,
        @Schema(description = "Conjunto donde se trabajó; null en visitas anteriores al ajuste (\"sin conjunto\")")
        Long conjuntoId,
        @Schema(example = "Gabinetes de control") String conjuntoNombre,
        @Schema(description = "Texto del elemento que lo pide (\"Estado físico\"); null si no aplica") String detalle,
        @Schema(description = "Equipo donde se trabajó; null en visitas viejas o conjuntos sin equipos") Long equipoId,
        @Schema(example = "Motor eléctrico 3") String equipoNombre,
        @Schema(description = "Aquí se encontró el problema de la visita (V57)") Boolean conHallazgo,
        @Schema(description = "Lo que se le encontró; null si no escribió") String hallazgoDetalle,
        @Schema(description = "Pregunta 21: es un componente crítico (V59)") Boolean critico,
        @Schema(description = "Lo medido en el elemento (D13), en el orden de la medida") List<MedidaValorResponse> medidas,
        @Schema(description = "BUENO, REGULAR o MALO (V61); null si no se reportó", example = "REGULAR") String estado,
        @Schema(description = "false = solo se calificó cómo está, no se trabajó en él (V68)") Boolean intervenido,
        @Schema(description = "Línea del equipo; null si no tiene") Long subsistemaId,
        @Schema(description = "El conjunto es un par motor-bomba: lo medido en los dos (la alineación) se muestra una sola "
                + "vez, como «Motor 1 y Bomba 1»") Boolean esPar
) {
    public static ElementoMarcadoResponse fromEntity(EjecucionElementoEntity m) {
        return new ElementoMarcadoResponse(m.getElemento().getId(), m.getElemento().getNombre(),
                m.getConjunto() != null ? m.getConjunto().getId() : null,
                m.getConjunto() != null ? m.getConjunto().getNombre() : null,
                m.getDetalle(),
                m.getEquipo() != null ? m.getEquipo().getId() : null,
                m.getEquipo() != null ? m.getEquipo().getNombre() : null,
                Boolean.TRUE.equals(m.getConHallazgo()), m.getHallazgoDetalle(),
                Boolean.TRUE.equals(m.getCritico()),
                com.app.usochicamochabackend.substation.application.service.FormatoMedidas.ordenadas(m.getMedidas()).stream()
                        .map(MedidaValorResponse::fromEntity).toList(),
                m.getEstado(), !Boolean.FALSE.equals(m.getIntervenido()),
                m.getEquipo() != null && m.getEquipo().getSubsistema() != null ? m.getEquipo().getSubsistema().getId() : null,
                m.getConjunto() != null && Boolean.TRUE.equals(m.getConjunto().getEsPar()));
    }
}
