package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** El supervisor pide que se aprueben los cambios en borrador de un año ya publicado (V76). */
public record SolicitudPublicacionRequest(
        @NotNull Integer anio,
        @Schema(description = "Por qué se modifica; obligatorio", example = "Se corre Holanda a noviembre por el corte de energía")
        @Size(max = 500) String comentario
) {
}
