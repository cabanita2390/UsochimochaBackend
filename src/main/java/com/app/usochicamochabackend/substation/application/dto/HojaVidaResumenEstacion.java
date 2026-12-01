package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Una fila del resumen de la hoja de vida de todas las estaciones (Dashboard › vista «Equipos»):
 * las mismas cifras que la hoja de vida de esa estación, más cuántos equipos necesitan atención y
 * cuántos nadie ha revisado en el año. Solo vienen las estaciones con equipos de la disciplina.
 */
public record HojaVidaResumenEstacion(
        Long estacionId,
        @Schema(example = "Ayalas") String estacionNombre,
        HojaVidaEstacionResponse.Cifras cifras,
        @Schema(description = "Equipos con un hallazgo abierto o un repuesto vencido") Integer necesitanAtencion,
        @Schema(description = "Equipos sin ninguna visita de la disciplina en el año") Integer sinVisitas
) {
}
