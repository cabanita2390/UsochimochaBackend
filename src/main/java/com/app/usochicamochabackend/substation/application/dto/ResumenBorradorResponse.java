package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Modal "Publicar cronograma a móvil": qué cambia, por estación y en orden de mes. */
public record ResumenBorradorResponse(
        @Schema(description = "Citas nuevas (+)", example = "5") Integer altas,
        @Schema(description = "Citas que se quitarán (−)", example = "2") Integer bajas,
        @Schema(description = "Citas que cambian de semana (V76)", example = "1") Integer semanas,
        @Schema(example = "3") Integer estacionesAfectadas,
        List<Estacion> porEstacion
) {

    public record Estacion(
            @Schema(example = "1") Long estacionId,
            @Schema(example = "Ayalas") String estacionNombre,
            List<Cambio> cambios
    ) {
    }

    public record Cambio(
            @Schema(example = "812") Long citaId,
            @Schema(description = "Mes 1-12; null = sin mes (V62), va al final", example = "11") Integer mes,
            @Schema(example = "Pintura muros estaciones (segun estado)") String actividadNombre,
            @Schema(description = "ALTA, BAJA o SEMANA (V76)", example = "ALTA") String tipo,
            @Schema(description = "Semana con la que queda; null = sin semana") Integer semana,
            @Schema(description = "Semana publicada, si es un cambio de semana") Integer semanaAntes
    ) {
    }
}
