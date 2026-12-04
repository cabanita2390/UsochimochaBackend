package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Una fila de la tabla de equipos de la hoja de vida de una estación. */
public record HojaVidaEquipoFila(
        @Schema(example = "31") Long equipoId,
        @Schema(example = "Motor eléctrico 3") String nombre,
        Long conjuntoId,
        @Schema(example = "Motores") String conjuntoNombre,
        @Schema(description = "Lo ven varias disciplinas (un motor en Eléctrico y Electromecánico)") Boolean compartido,
        @Schema(description = "HALLAZGO_ABIERTO, REPUESTO_POR_CAMBIAR, SIN_VISITAS o SIN_NOVEDAD (en ese orden de prioridad)")
        String estado,
        @Schema(description = "Última visita de la disciplina que lo tocó (cualquier año); null si ninguna") LocalDate ultimaVisita,
        @Schema(description = "Visitas de la disciplina en el año consultado") Integer visitasAnio,
        @Schema(description = "Próximo cambio de repuesto; null si no tiene ninguno con vida útil") HojaVidaProximoCambio proximoCambio,
        @Schema(description = "Última lectura de horas; null si no lleva o nunca se leyó") Integer horas,
        @Schema(description = "Subsistema (línea de bombeo), D12; null si no es de una línea") Long subsistemaId,
        @Schema(example = "Subsistema 1") String subsistemaNombre
) {
    public static final String HALLAZGO_ABIERTO = "HALLAZGO_ABIERTO";
    public static final String REPUESTO_POR_CAMBIAR = "REPUESTO_POR_CAMBIAR";
    public static final String SIN_VISITAS = "SIN_VISITAS";
    public static final String SIN_NOVEDAD = "SIN_NOVEDAD";
}
