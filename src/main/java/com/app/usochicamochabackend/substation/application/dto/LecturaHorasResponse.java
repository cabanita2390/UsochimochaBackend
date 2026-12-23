package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Horas de funcionamiento leídas en una visita. */
public record LecturaHorasResponse(
        Long equipoId,
        @Schema(example = "Motor eléctrico 3") String equipoNombre,
        @Schema(example = "1240") Integer horas,
        LocalDate fecha,
        @Schema(description = "No cuadra con la lectura anterior (menor, o más de 24 horas por día): conviene revisarla") Boolean sospechosa
) {
    public static LecturaHorasResponse fromEntity(LecturaHorasEntity l) {
        return new LecturaHorasResponse(l.getEquipo().getId(), l.getEquipo().getNombre(), l.getHoras(), l.getFecha(),
                l.getSospechosa());
    }
}
