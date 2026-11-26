package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Crear o editar un equipo (Configuración › Equipos). La ficha técnica es opcional. */
public record EquipoRequest(
        @Schema(example = "8") @NotNull Long estacionId,
        @Schema(example = "7") @NotNull Long conjuntoId,
        @Schema(example = "Motor eléctrico 3") @NotBlank @Size(max = 200) String nombre,
        @Schema(description = "Disciplinas que lo ven (la del conjunto siempre va); un motor: ELECTRICO y ELECTROMECANICO")
        List<String> disciplinas,
        @Size(max = 60) String codigo,
        @Size(max = 120) String marca,
        @Size(max = 120) String modelo,
        @Size(max = 120) String potencia,
        @Size(max = 120) String serie,
        Integer anioAdquisicion,
        @Schema(description = "null = no se sabe") Boolean tieneManual,
        @Size(max = 120) String cargoResponsable,
        @Size(max = 500) String observaciones,
        Integer orden
) {
}
