package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/** Hoja de vida de un equipo (el modal de la web y una hoja del Excel). Las visitas van paginadas aparte. */
public record HojaVidaEquipoResponse(
        EquipoResponse equipo,
        @Schema(description = "Mismo valor que en la tabla de la estación") String estado,
        @Schema(description = "«Necesita atención»: una frase por problema (hallazgo abierto, repuesto vencido)")
        List<String> atencion,
        LocalDate ultimaVisita,
        Integer visitasAnio,
        Integer hallazgosAbiertos,
        HojaVidaProximoCambio proximoCambio,
        @Schema(description = "Elementos del conjunto con su historia en este equipo") List<Elemento> elementos,
        @Schema(description = "Repuestos cambiados, del más reciente al más viejo") List<Repuesto> repuestos,
        @Schema(description = "Equipo compartido: hallazgos abiertos en otras disciplinas, por nombre de disciplina (vacío si no hay)")
        java.util.Map<String, Integer> hallazgosEnOtras
) {
    /** Sin los hallazgos de otras disciplinas. */
    public HojaVidaEquipoResponse(EquipoResponse equipo, String estado, List<String> atencion, LocalDate ultimaVisita,
            Integer visitasAnio, Integer hallazgosAbiertos, HojaVidaProximoCambio proximoCambio, List<Elemento> elementos,
            List<Repuesto> repuestos) {
        this(equipo, estado, atencion, ultimaVisita, visitasAnio, hallazgosAbiertos, proximoCambio, elementos, repuestos,
                java.util.Map.of());
    }

    public record Elemento(
            Long elementoId,
            @Schema(example = "Borneras de potencia") String nombre,
            @Schema(description = "Veces que se marcó en el año") Integer vecesAnio,
            @Schema(description = "Última vez que se marcó (cualquier año)") LocalDate ultimaVez,
            @Schema(description = "Lo último que se escribió en «¿cómo se encuentra?»") String ultimaNota,
            @Schema(description = "Repuestos cambiados en este elemento (nombres)") String repuestos,
            List<Historia> historia,
            @Schema(description = "Aquí está el problema de un hallazgo que sigue abierto (V57)") Boolean hallazgoAbierto,
            @Schema(description = "Cómo quedó la última vez que se reportó: BUENO, REGULAR o MALO (V61); null si nunca",
                    example = "REGULAR") String estado
    ) {
    }

    public record Historia(
            LocalDate fecha,
            Long ejecucionId,
            String origen,
            String nota,
            String repuesto,
            String responsable,
            @Schema(description = "En esta visita aquí se encontró el problema (V57)") Boolean conHallazgo,
            @Schema(description = "Lo que se le encontró; null si no escribió") String hallazgoDetalle,
            @Schema(description = "Cómo quedó en esta visita: BUENO, REGULAR o MALO; null si no se reportó", example = "BUENO") String estado,
            @Schema(description = "false = en esta visita solo se calificó o no se marcó, no se trabajó en él (V68)") Boolean intervenido
    ) {
    }

    public record Repuesto(
            LocalDate fecha,
            Long ejecucionId,
            String origen,
            @Schema(example = "Terminal de ojo 4/0") String repuesto,
            @Schema(example = "Borneras de potencia") String elemento,
            @Schema(example = "1 unidad") String cantidad,
            @Schema(description = "Cada cuánto se cambia: «6 meses», «2000 horas»; null si sin fecha") String vidaUtil,
            LocalDate proximoCambioFecha,
            Integer proximoCambioHoras,
            @Schema(description = "AL_DIA, ESTE_MES, VENCIDO, SIN_FECHA o REEMPLAZADO (ya se volvió a cambiar)") String estado,
            @Schema(description = "El repuesto está «Por revisar» en Configuración") Boolean porRevisar
    ) {
    }
}
