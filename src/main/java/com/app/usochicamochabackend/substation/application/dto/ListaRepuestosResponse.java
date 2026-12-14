package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Una lista de repuestos compartida (V61) con sus repuestos y quién la usa. */
public record ListaRepuestosResponse(
        @Schema(example = "4") Long id,
        @Schema(example = "Rodamientos de bombas") String nombre,
        @Schema(example = "ELECTROMECANICO") String disciplina,
        Boolean activa,
        @Schema(description = "Repuestos vigentes, en su orden (con los «Por revisar»)") List<RepuestoResponse> repuestos,
        @Schema(description = "Elementos que la usan: «Conjunto › Elemento»") List<String> usadaEn
) {
}
