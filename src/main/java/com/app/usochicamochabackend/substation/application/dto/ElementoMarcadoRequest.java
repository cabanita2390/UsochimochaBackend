package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Un elemento marcado en la visita, dentro de su conjunto. */
public record ElementoMarcadoRequest(
        @Schema(description = "Conjunto donde se trabajó (debe ir también en conjuntoIds)", example = "7") Long conjuntoId,
        @Schema(description = "Elemento del conjunto", example = "4") Long elementoId,
        @Schema(description = "Texto del elemento que lo pide (ej. \"Estado físico\"); null si no aplica. Máx. 500.")
        String detalle,
        @Schema(description = "Equipo donde se trabajó (Motor 3). null en conjuntos de un solo equipo o sin equipos cargados (V55)", example = "31")
        Long equipoId,
        @Schema(description = "Con hallazgo: aquí se encontró el problema (V57). null o false en Conforme y en móviles anteriores")
        Boolean conHallazgo,
        @Schema(description = "Lo que se le encontró a este elemento (opcional, máx. 500)", example = "Borne T2 recalentado")
        String hallazgoDetalle,
        @Schema(description = "Pregunta 21: es un componente crítico (V59). Solo cuenta en disciplinas con usaCriticos; null = no")
        Boolean critico,
        @Schema(description = "Lo medido en el elemento (D13); null o vacío = nada. Una medida que no es del elemento o no cuadra "
                + "con su tipo se descarta desde el móvil y es un 400 al editar; fuera de rango se guarda y solo avisa")
        List<MedidaValorRequest> medidas,
        @Schema(description = "Cómo quedó el elemento: BUENO, REGULAR o MALO (V61). Solo en disciplinas con usaEstado; "
                + "si un elemento de la visita lo trae, todos deben traerlo (400). null en móviles anteriores y con «No reportar»",
                example = "REGULAR")
        String estado,
        @Schema(description = "Conjunto por par (V61): la línea marcada; el servidor reparte la marca al motor, la bomba o "
                + "los dos según el destino del elemento. null fuera de un par", example = "3")
        Long subsistemaId,
        @Schema(description = "false = solo se calificó (su estado), no se trabajó en él (V68). null = el cliente no lo dice: "
                + "se toma como intervenido y al editar conserva lo guardado")
        Boolean intervenido,
        @Schema(description = "Conjunto por par: en qué se trabajó de esa línea, MOTOR o BOMBA. Un elemento de los dos va solo a ese equipo; uno propio del motor o de la bomba, siempre al suyo. "
                + "null o AMBOS = los dos (cada elemento según su destino), como en los móviles anteriores", example = "BOMBA")
        String parte
) {
    /** Sin decir en qué parte del par se trabajó (móviles anteriores). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId, Boolean conHallazgo,
            String hallazgoDetalle, Boolean critico, List<MedidaValorRequest> medidas, String estado, Long subsistemaId,
            Boolean intervenido) {
        this(conjuntoId, elementoId, detalle, equipoId, conHallazgo, hallazgoDetalle, critico, medidas, estado, subsistemaId,
                intervenido, null);
    }

    /** Sin decir si se intervino (clientes anteriores a V68). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId, Boolean conHallazgo,
            String hallazgoDetalle, Boolean critico, List<MedidaValorRequest> medidas, String estado, Long subsistemaId) {
        this(conjuntoId, elementoId, detalle, equipoId, conHallazgo, hallazgoDetalle, critico, medidas, estado, subsistemaId, null);
    }

    /** Sin línea (fuera de un conjunto por par). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId, Boolean conHallazgo,
            String hallazgoDetalle, Boolean critico, List<MedidaValorRequest> medidas, String estado) {
        this(conjuntoId, elementoId, detalle, equipoId, conHallazgo, hallazgoDetalle, critico, medidas, estado, null);
    }

    /** Sin estado (móviles anteriores a V61). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId, Boolean conHallazgo,
            String hallazgoDetalle, Boolean critico, List<MedidaValorRequest> medidas) {
        this(conjuntoId, elementoId, detalle, equipoId, conHallazgo, hallazgoDetalle, critico, medidas, null, null);
    }
    /** Sin componentes críticos ni medidas (móviles anteriores a V59). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId, Boolean conHallazgo,
            String hallazgoDetalle) {
        this(conjuntoId, elementoId, detalle, equipoId, conHallazgo, hallazgoDetalle, null, null);
    }
    /** Sin equipo (móviles anteriores a la hoja de vida). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle) {
        this(conjuntoId, elementoId, detalle, null, null, null, null, null);
    }

    /** Sin decir dónde está el problema (móviles anteriores a V57). */
    public ElementoMarcadoRequest(Long conjuntoId, Long elementoId, String detalle, Long equipoId) {
        this(conjuntoId, elementoId, detalle, equipoId, null, null, null, null);
    }
}
