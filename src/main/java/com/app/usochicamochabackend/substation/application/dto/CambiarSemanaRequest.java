package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Acomodar citas por semana dentro de su mes (V76). En las publicadas queda en el borrador hasta publicar. */
public record CambiarSemanaRequest(
        @Schema(description = "Citas a mover", example = "[812, 813]") @NotEmpty List<Long> citaIds,
        @Schema(description = "Semana del mes 1-4 (la 4 va del 22 al fin de mes); null = sin semana", example = "2")
        @Min(1) @Max(4) Integer semana
) {
}
