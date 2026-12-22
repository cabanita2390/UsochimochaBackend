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
        @Schema(description = "HALLAZGO_ABIERTO, REPUESTO_POR_CAMBIAR, ALINEACION_FUERA, SIN_VISITAS o SIN_NOVEDAD (en ese orden de prioridad)")
        String estado,
        @Schema(description = "Última visita de la disciplina que lo tocó (cualquier año); null si ninguna") LocalDate ultimaVisita,
        @Schema(description = "Visitas de la disciplina en el año consultado") Integer visitasAnio,
        @Schema(description = "Próximo cambio de repuesto; null si no tiene ninguno con vida útil") HojaVidaProximoCambio proximoCambio,
        @Schema(description = "Última lectura de horas; null si no lleva o nunca se leyó") Integer horas,
        @Schema(description = "Subsistema (línea de bombeo), D12; null si no es de una línea") Long subsistemaId,
        @Schema(example = "Subsistema 1") String subsistemaNombre,
        @Schema(description = "Equipo compartido: hallazgos abiertos en otras disciplinas, por nombre de disciplina "
                + "(vacío si no hay). El estado de la fila es solo de esta disciplina", example = "{\"Eléctrico\": 1}")
        java.util.Map<String, Integer> hallazgosEnOtras
) {
    /** Sin los hallazgos de otras disciplinas. */
    public HojaVidaEquipoFila(Long equipoId, String nombre, Long conjuntoId, String conjuntoNombre, Boolean compartido,
            String estado, LocalDate ultimaVisita, Integer visitasAnio, HojaVidaProximoCambio proximoCambio, Integer horas,
            Long subsistemaId, String subsistemaNombre) {
        this(equipoId, nombre, conjuntoId, conjuntoNombre, compartido, estado, ultimaVisita, visitasAnio, proximoCambio,
                horas, subsistemaId, subsistemaNombre, java.util.Map.of());
    }

    public static final String HALLAZGO_ABIERTO = "HALLAZGO_ABIERTO";
    public static final String REPUESTO_POR_CAMBIAR = "REPUESTO_POR_CAMBIAR";
    /** La última vez que se midió, un resultado quedó «Fuera de tolerancia» (la alineación, D13). */
    public static final String ALINEACION_FUERA = "ALINEACION_FUERA";
    public static final String SIN_VISITAS = "SIN_VISITAS";
    public static final String SIN_NOVEDAD = "SIN_NOVEDAD";
}
