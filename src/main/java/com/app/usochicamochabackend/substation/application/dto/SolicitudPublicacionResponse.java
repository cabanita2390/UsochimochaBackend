package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.SolicitudPublicacionEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/** Una solicitud para publicar cambios del cronograma (V76). */
public record SolicitudPublicacionResponse(
        Long id,
        Integer anio,
        @Schema(description = "Quién la pidió", example = "Laura Méndez") String solicitadaPor,
        Long solicitadaPorId,
        LocalDateTime solicitadaEn,
        String comentario,
        Integer altas,
        Integer bajas,
        @Schema(description = "Citas que cambian de semana") Integer semanas,
        @Schema(description = "PENDIENTE, APROBADA, RECHAZADA o RETIRADA") String estado,
        @Schema(description = "Lo que contestó el administrador") String respuesta,
        String respondidaPor,
        LocalDateTime respondidaEn,
        @Schema(description = "La publicación que salió al aprobarla; null si no se aprobó") Long publicacionId
) {
    public static SolicitudPublicacionResponse fromEntity(SolicitudPublicacionEntity s) {
        return new SolicitudPublicacionResponse(s.getId(), s.getAnio(),
                s.getSolicitadaPor().getFullName(), s.getSolicitadaPor().getId(), s.getSolicitadaEn(),
                s.getComentario(), s.getAltas(), s.getBajas(), s.getSemanas(), s.getEstado(), s.getRespuesta(),
                s.getRespondidaPor() == null ? null : s.getRespondidaPor().getFullName(), s.getRespondidaEn(),
                s.getPublicacion() == null ? null : s.getPublicacion().getId());
    }
}
