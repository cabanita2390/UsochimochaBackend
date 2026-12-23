package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Un valor medido al marcar un elemento (D13). Vacío o null = no se midió (todas son opcionales). */
public record MedidaValorRequest(
        @Schema(description = "Medida del elemento en ese conjunto", example = "41") Long medidaId,
        @Schema(description = "Número («0,12» o «0.12»), SI / NO, o el texto de la opción", example = "0.12") String valor
) {
}
