package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Horas de funcionamiento leídas en el horómetro de un equipo. */
public record LecturaHorasRequest(
        @Schema(description = "Equipo que lleva horas (motor)", example = "31") Long equipoId,
        @Schema(description = "Horas del horómetro (≥ 0)", example = "1240") Integer horas,
        @Schema(description = "Sin equipoId: el conjunto por par cuya línea marcó esta visita (la que crea la primera "
                + "visita, que el celular todavía no conoce); las horas van al motor de esa línea", example = "9")
        Long conjuntoId
) {
    /** Sin conjunto (clientes anteriores): las horas van al equipo dicho. */
    public LecturaHorasRequest(Long equipoId, Integer horas) {
        this(equipoId, horas, null);
    }
}
