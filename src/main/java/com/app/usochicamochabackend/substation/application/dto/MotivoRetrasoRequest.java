package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Crear o editar un motivo de «¿Por qué no se hizo a tiempo?». */
public record MotivoRetrasoRequest(
        @Schema(example = "Faltaron repuestos o materiales") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Orden en la lista; null = al final (al crear) o sin cambio (al editar)") Integer orden
) {
}
