package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Crear o editar un subsistema (línea de bombeo) de una estación, D12. */
public record SubsistemaRequest(
        @Schema(example = "8") @NotNull Long estacionId,
        @Schema(example = "Subsistema 1") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Orden en la estación; null = al final") Integer orden
) {
}
