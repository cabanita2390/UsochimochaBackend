package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** «Es "Terminal de ojo 4/0"»: el repuesto que queda al unir uno «Por revisar». */
public record UnirRepuestoRequest(
        @Schema(description = "Repuesto que queda (del mismo elemento)", example = "12") @NotNull Long destinoId
) {
}
