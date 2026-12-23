package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Una lista de repuestos compartida (V61, D19): «Rodamientos de bombas» la usan todos los elementos que cambian esas
 * mismas referencias. Los repuestos reemplazan la lista completa: lo que no venga se quita (no se borra).
 */
public record ListaRepuestosRequest(
        @Schema(description = "Disciplina (no se cambia al editar)", example = "ELECTROMECANICO") @NotBlank String disciplina,
        @Schema(example = "Rodamientos de bombas") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Repuestos en orden; null = no se cambian (solo al editar)")
        @Valid List<ConjuntoElementosRequest.RepuestoItem> repuestos
) {
}
