package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/** Hoja de vida de una estación en una disciplina: cifras y tabla de equipos (lo que necesita atención primero). */
public record HojaVidaEstacionResponse(
        Long estacionId,
        @Schema(example = "Ayalas") String estacionNombre,
        @Schema(example = "ELECTRICO") String disciplina,
        @Schema(example = "2027") Integer anio,
        Cifras cifras,
        List<HojaVidaEquipoFila> equipos
) {
    public record Cifras(
            @Schema(description = "Equipos de la disciplina en la estación") Integer equipos,
            @Schema(description = "De ellos, compartidos con otra disciplina") Integer compartidos,
            @Schema(description = "Visitas de la disciplina en el año que tocaron algún equipo") Integer visitas,
            LocalDate ultimaVisita,
            @Schema(description = "Equipos con hallazgo abierto") Integer hallazgosAbiertos,
            @Schema(description = "Equipos con un repuesto vencido") Integer repuestosVencidos,
            @Schema(description = "Equipos con un repuesto que vence este mes") Integer repuestosEsteMes
    ) {
    }
}
