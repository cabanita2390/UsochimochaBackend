package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Una visita en la hoja de vida de un equipo: lo que se le hizo a ese equipo en esa visita. */
public record HojaVidaVisitaResponse(
        @Schema(description = "Para abrir el detalle de la ejecución") Long ejecucionId,
        LocalDate fecha,
        @Schema(description = "Inicio del trabajo: en una orden, el día que se abrió; si no, la fecha de la visita") LocalDate inicio,
        @Schema(description = "Cronograma, Imprevisto u «Orden OT-EB-00231»") String origen,
        @Schema(description = "Disciplina de la visita (ELECTROMECANICO si el equipo es compartido)") String disciplina,
        @Schema(example = "Cambio de terminal en borne T2") String actividad,
        @Schema(example = "MANTENIMIENTO") String tipoActividad,
        @Schema(example = "CORRECTIVO") String tipoMantenimiento,
        @Schema(description = "Elementos de este equipo marcados en la visita, con lo anotado") String elementos,
        @Schema(example = "CONFORME") String resultado,
        String observaciones,
        @Schema(description = "Estado del hallazgo y su orden; null si fue Conforme") String seguimiento,
        @Schema(description = "La visita tuvo hallazgo, pero el operario lo señaló en otro equipo (seguimiento dice cuál)") Boolean hallazgoEnOtroEquipo,
        @Schema(description = "Repuestos cambiados en este equipo; null si ninguno") String repuestos,
        @Schema(description = "Horas leídas en esta visita; null si no") Integer horas,
        @Schema(description = "Esas horas no cuadran con la lectura anterior: revisar") Boolean horasSospechosas,
        @Schema(example = "Andrés Vargas") String responsable,
        @Schema(description = "«Otro componente crítico» que escribió el operario (V61); null si ninguno") String criticoOtro
) {
}
