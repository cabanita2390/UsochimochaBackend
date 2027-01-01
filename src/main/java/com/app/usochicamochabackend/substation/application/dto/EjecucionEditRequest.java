package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/**
 * Corrección de datos de una ejecución ya registrada. La estación, la disciplina,
 * la cita de programación y el uuidCliente NO son editables aquí: editar es
 * corregir lo que se reportó de la visita, no reasignarla a otra estación/cita.
 */
public record EjecucionEditRequest(
        @Schema(description = "Fecha de la visita", example = "2026-09-07") LocalDate fecha,
        @Schema(description = "Mes de ejecución (1-12)", example = "9") Integer mesEjecucion,
        @Schema(description = "Semana de ejecución (1-4)", example = "2") Integer semanaEjecucion,
        @Schema(description = "Tipo de mantenimiento: PREVENTIVO, CORRECTIVO o PREDICTIVO. NO_PROGRAMADO es obsoleto (si el trabajo estaba en el cronograma lo dice esProgramada); se sigue aceptando solo por registros viejos y colas offline de versiones anteriores del móvil.", example = "PREVENTIVO") String tipoMantenimiento,
        @Schema(description = "Tipo de actividad: INSPECCION o MANTENIMIENTO (OTRO fuera de Civil). NO_PROGRAMADO es obsoleto (lo dice esProgramada); se sigue aceptando solo por compatibilidad.", example = "MANTENIMIENTO") String tipoActividad,
        @Schema(description = "ID de la actividad del catálogo; null si no vino de una cita del cronograma") Long actividadId,
        @Schema(description = "Motivo cuando actividadId es null") String motivoNoCatalogado,
        @Schema(description = "Resultado de la visita", example = "CONFORME") String resultado,
        @Schema(description = "Observaciones de la actividad realizada") String observaciones,
        @Schema(description = "Descripción libre; requerida cuando actividadId es null") String descripcionLibre,
        @Schema(description = "Motivo de la edición, mínimo 15 caracteres. Queda en el historial del registro.")
        String motivoEdicion,
        @Schema(description = "Eléctrico: conjuntos intervenidos. null = no se cambian; lista vacía = se quitan todos.")
        List<Long> conjuntoIds,
        @Schema(description = "Obsoleto: elementos sin conjunto (null = no se cambian). Usar elementosMarcados.")
        List<Long> elementoIds,
        @Schema(description = "Eléctrico: \"Otros\" en conjuntos. null = no se cambia; vacío = se borra.")
        String conjuntoOtro,
        @Schema(description = "Eléctrico: \"Otros\" suelto en elementos (visitas viejas). null = no se cambia; vacío = se borra.")
        String elementoOtro,
        @Schema(description = "Eléctrico: elementos marcados con su conjunto. null = no se cambian; lista vacía = se quitan todos.")
        List<ElementoMarcadoRequest> elementosMarcados,
        @Schema(description = "Eléctrico: \"Otro\" en los elementos de un conjunto (se agregan a elementosMarcados)")
        List<ElementoOtroRequest> elementosOtros,
        @Schema(description = "Hoja de vida: repuestos cambiados. null = no se cambian; lista vacía = se quitan todos")
        List<RepuestoVisitaRequest> repuestos,
        @Schema(description = "Hoja de vida: horas leídas. null = no se cambian; lista vacía = se quitan todas")
        List<LecturaHorasRequest> lecturasHoras,
        @Schema(description = "Cita vencida: motivo de la lista. Con motivoRetrasoDetalle: ambos null = no se cambia; "
                + "id = ese motivo; id null + texto = «Otro motivo»; id null + texto vacío = se quita.")
        Long motivoRetrasoId,
        @Schema(description = "Cita vencida: texto de «Otro motivo» (máx. 300). Ver motivoRetrasoId.")
        String motivoRetrasoDetalle,
        @Schema(description = "«¿Otro componente crítico?» (máx. 200, V61). null = no se cambia; vacío = se quita")
        String criticoOtro,
        @Schema(description = "Versión de la visita que se leyó (V66). Si otra persona la editó después, 409. "
                + "null = no se comprueba (clientes anteriores)", example = "3")
        Integer version
) {
    /** Sin versión (clientes anteriores a V66): no se comprueba. */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion,
            List<Long> conjuntoIds, List<Long> elementoIds, String conjuntoOtro, String elementoOtro,
            List<ElementoMarcadoRequest> elementosMarcados, List<ElementoOtroRequest> elementosOtros,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> lecturasHoras,
            Long motivoRetrasoId, String motivoRetrasoDetalle, String criticoOtro) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                conjuntoIds, elementoIds, conjuntoOtro, elementoOtro, elementosMarcados, elementosOtros,
                repuestos, lecturasHoras, motivoRetrasoId, motivoRetrasoDetalle, criticoOtro, null);
    }

    /** Sin crítico escrito (clientes anteriores a V61): no lo cambia. */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion,
            List<Long> conjuntoIds, List<Long> elementoIds, String conjuntoOtro, String elementoOtro,
            List<ElementoMarcadoRequest> elementosMarcados, List<ElementoOtroRequest> elementosOtros,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> lecturasHoras,
            Long motivoRetrasoId, String motivoRetrasoDetalle) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                conjuntoIds, elementoIds, conjuntoOtro, elementoOtro, elementosMarcados, elementosOtros,
                repuestos, lecturasHoras, motivoRetrasoId, motivoRetrasoDetalle, null, null);
    }

    /** Sin motivo de retraso (clientes anteriores a la pregunta de citas vencidas): no lo cambia. */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion,
            List<Long> conjuntoIds, List<Long> elementoIds, String conjuntoOtro, String elementoOtro,
            List<ElementoMarcadoRequest> elementosMarcados, List<ElementoOtroRequest> elementosOtros,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> lecturasHoras) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                conjuntoIds, elementoIds, conjuntoOtro, elementoOtro, elementosMarcados, elementosOtros,
                repuestos, lecturasHoras, null, null, null);
    }

    /** Sin repuestos ni horas (clientes anteriores a la hoja de vida): no los cambia. */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion,
            List<Long> conjuntoIds, List<Long> elementoIds, String conjuntoOtro, String elementoOtro,
            List<ElementoMarcadoRequest> elementosMarcados, List<ElementoOtroRequest> elementosOtros) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                conjuntoIds, elementoIds, conjuntoOtro, elementoOtro, elementosMarcados, elementosOtros, null, null);
    }

    /** Conjuntos y elementos sin conjunto (clientes anteriores al ajuste de conjuntos → elementos). */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion,
            List<Long> conjuntoIds, List<Long> elementoIds, String conjuntoOtro, String elementoOtro) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                conjuntoIds, elementoIds, conjuntoOtro, elementoOtro, null, null, null, null);
    }

    /**
     * Sin tocar conjuntos ni elementos: Civil y las versiones del móvil anteriores a Eléctrico, cuyo
     * "Editar registro" no los envía (null) y no debe borrarlos.
     */
    public EjecucionEditRequest(LocalDate fecha, Integer mesEjecucion, Integer semanaEjecucion,
            String tipoMantenimiento, String tipoActividad, Long actividadId, String motivoNoCatalogado,
            String resultado, String observaciones, String descripcionLibre, String motivoEdicion) {
        this(fecha, mesEjecucion, semanaEjecucion, tipoMantenimiento, tipoActividad, actividadId,
                motivoNoCatalogado, resultado, observaciones, descripcionLibre, motivoEdicion,
                null, null, null, null, null, null, null, null);
    }
}
