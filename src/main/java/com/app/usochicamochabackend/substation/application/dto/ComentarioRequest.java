package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** El porqué de una publicación, o la respuesta a una solicitud. Si es obligatorio lo dice el servicio. */
public record ComentarioRequest(
        @Schema(example = "Se corre Holanda a noviembre por el corte de energía") @Size(max = 500) String comentario
) {
}
