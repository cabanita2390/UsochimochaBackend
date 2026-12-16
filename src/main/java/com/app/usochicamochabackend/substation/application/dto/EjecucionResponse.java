package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record EjecucionResponse(
        @Schema(description = "ID de la ejecución") Long id,
        LocalDate fecha,
        Integer mesEjecucion,
        Integer semanaEjecucion,
        Long estacionId,
        String estacionNombre,
        String disciplina,
        String tipoMantenimiento,
        String tipoActividad,
        Long actividadId,
        @Schema(description = "Nombre de la actividad, o null si fue no prevista/no catalogada") String actividadNombre,
        Boolean esProgramada,
        String motivoNoCatalogado,
        String resultado,
        String observaciones,
        String descripcionLibre,
        String responsable,
        UUID uuidCliente,
        List<EvidenciaResponse> evidencias,
        @Schema(description = "true si el resultado no es CONFORME y todavía no tiene ninguna evidencia adjunta")
        Boolean evidenciaPendiente,
        @Schema(description = "Historial de ediciones, orden cronológico") List<EjecucionEdicionResponse> ediciones,
        @Schema(description = "Cita del cronograma que se ejecutó; null en registros libres") Long programacionId,
        @Schema(description = "Seguimiento del hallazgo; null si el resultado es CONFORME") SeguimientoResponse seguimiento,
        @Schema(description = "Orden de trabajo que esta visita ejecutó; null en citas e imprevistos") OrdenRefResponse orden,
        @Schema(description = "Eléctrico: conjuntos intervenidos, por nombre; vacío en Civil") List<ItemRefResponse> conjuntos,
        @Schema(description = "Eléctrico: elementos marcados, cada uno con su conjunto; vacío en Civil") List<ElementoMarcadoResponse> elementos,
        @Schema(description = "Eléctrico: texto de \"Otros\" en conjuntos; null si no se usó") String conjuntoOtro,
        @Schema(description = "Eléctrico: texto de \"Otros\" en elementos; null si no se usó") String elementoOtro,
        @Schema(description = "Hoja de vida: repuestos cambiados en la visita") List<RepuestoVisitaResponse> repuestos,
        @Schema(description = "Hoja de vida: horas de funcionamiento leídas") List<LecturaHorasResponse> lecturasHoras,
        @Schema(description = "Cita vencida: id del motivo de la lista; null si fue «Otro» o no aplica") Long motivoRetrasoId,
        @Schema(description = "Cita vencida: nombre del motivo de la lista", example = "Faltaron repuestos o materiales") String motivoRetraso,
        @Schema(description = "Cita vencida: texto de «Otro motivo»") String motivoRetrasoDetalle,
        @Schema(description = "«¿Otro componente crítico?»: lo que escribió el operario; null si nada (V61)") String criticoOtro,
        @Schema(description = "El administrador ya revisó el crítico escrito en «Por revisar»") Boolean criticoOtroVisto,
        @Schema(description = "Versión de la visita (V66): se devuelve al editar para detectar cambios de otra persona")
        Integer version
) {
    public static EjecucionResponse fromEntity(
            EjecucionEntity entity, List<EvidenciaResponse> evidencias, List<EjecucionEdicionResponse> ediciones,
            SeguimientoResponse seguimiento) {
        boolean evidenciaPendiente = !"CONFORME".equals(entity.getResultado()) && evidencias.isEmpty();
        return new EjecucionResponse(
                entity.getId(),
                entity.getFecha(),
                entity.getMesEjecucion(),
                entity.getSemanaEjecucion(),
                entity.getEstacion().getId(),
                entity.getEstacion().getNombre(),
                entity.getDisciplina().getCodigo(),
                entity.getTipoMantenimiento(),
                entity.getTipoActividad(),
                entity.getActividad() != null ? entity.getActividad().getId() : null,
                entity.getActividad() != null ? entity.getActividad().getNombre() : null,
                entity.getEsProgramada(),
                entity.getMotivoNoCatalogado(),
                entity.getResultado(),
                entity.getObservaciones(),
                entity.getDescripcionLibre(),
                Nombres.de(entity.getUsuario()),
                entity.getUuidCliente(),
                evidencias,
                evidenciaPendiente,
                ediciones,
                entity.getProgramacion() != null ? entity.getProgramacion().getId() : null,
                seguimiento,
                OrdenRefResponse.fromEntity(entity.getOrden()),
                entity.getConjuntos().stream()
                        .map(c -> new ItemRefResponse(c.getId(), c.getNombre()))
                        .sorted(Comparator.comparing(ItemRefResponse::nombre))
                        .toList(),
                entity.getElementos().stream()
                        .map(ElementoMarcadoResponse::fromEntity)
                        // Agrupados por conjunto (los "sin conjunto" al final) y por nombre.
                        .sorted(Comparator.comparing(ElementoMarcadoResponse::conjuntoNombre,
                                        Comparator.nullsLast(Comparator.naturalOrder()))
                                .thenComparing(ElementoMarcadoResponse::nombre))
                        .toList(),
                entity.getConjuntoOtro(),
                entity.getElementoOtro(),
                entity.getRepuestos().stream().map(RepuestoVisitaResponse::fromEntity).toList(),
                entity.getLecturasHoras().stream().map(LecturaHorasResponse::fromEntity).toList(),
                entity.getMotivoRetraso() != null ? entity.getMotivoRetraso().getId() : null,
                entity.getMotivoRetraso() != null ? entity.getMotivoRetraso().getNombre() : null,
                entity.getMotivoRetrasoDetalle(),
                entity.getCriticoOtro(),
                entity.getCriticoOtro() != null ? Boolean.TRUE.equals(entity.getCriticoOtroVisto()) : null,
                entity.getVersion());
    }
}
