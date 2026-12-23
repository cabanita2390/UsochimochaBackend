package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/**
 * «Por revisar» (V61): lo que los operarios escribieron a mano en el celular y el administrador debe revisar.
 * Los elementos y repuestos dejan la lista al guardarlos en Configuración; el crítico escrito, al marcarlo visto.
 */
public record PorRevisarResponse(
        @Schema(description = "Elementos agregados con «Otro»") List<Elemento> elementos,
        @Schema(description = "Repuestos escritos con «Otro», de un elemento o de una lista") List<Repuesto> repuestos,
        @Schema(description = "Críticos escritos que nadie ha visto") List<Critico> criticos,
        @Schema(description = "Cuántas cosas hay por revisar en total") int total
) {

    public PorRevisarResponse(List<Elemento> elementos, List<Repuesto> repuestos, List<Critico> criticos) {
        this(elementos, repuestos, criticos, elementos.size() + repuestos.size() + criticos.size());
    }

    public record Elemento(Long conjuntoElementoId, Long conjuntoId, String conjunto, String elemento,
                           String disciplina, @Schema(description = "En un par: MOTOR, BOMBA o AMBOS") String destino,
                           @Schema(description = "Quién lo escribió: el operario de la primera visita que lo marcó") String operario,
                           @Schema(description = "Fecha de esa visita") LocalDate fecha) {
        public static Elemento de(ConjuntoElementoEntity ce, EjecucionEntity primera) {
            return new Elemento(ce.getId(), ce.getConjunto().getId(), ce.getConjunto().getNombre(),
                    ce.getElemento().getNombre(), ce.getConjunto().getDisciplina().getCodigo(), ce.getDestino(),
                    primera != null ? Nombres.de(primera.getUsuario()) : null, primera != null ? primera.getFecha() : null);
        }
    }

    public record Repuesto(Long id, String nombre,
                           @Schema(description = "Elemento dueño; null si es de una lista") Long conjuntoElementoId,
                           Long conjuntoId, String conjunto, String elemento,
                           @Schema(description = "Lista dueña; null si es de un elemento") Long listaId, String lista,
                           String disciplina,
                           @Schema(description = "Quién lo escribió: el operario de la primera visita que lo usó") String operario,
                           @Schema(description = "Fecha de esa visita") LocalDate fecha,
                           @Schema(description = "Los ya confirmados del mismo elemento o lista, para «Es …»") List<Opcion> opciones) {
        public static Repuesto de(RepuestoEntity r, EjecucionEntity primera, List<Opcion> opciones) {
            String operario = primera != null ? Nombres.de(primera.getUsuario()) : null;
            LocalDate fecha = primera != null ? primera.getFecha() : null;
            ConjuntoElementoEntity ce = r.getConjuntoElemento();
            if (ce != null) {
                return new Repuesto(r.getId(), r.getNombre(), ce.getId(), ce.getConjunto().getId(),
                        ce.getConjunto().getNombre(), ce.getElemento().getNombre(), null, null,
                        ce.getConjunto().getDisciplina().getCodigo(), operario, fecha, opciones);
            }
            return new Repuesto(r.getId(), r.getNombre(), null, null, null, null, r.getLista().getId(),
                    r.getLista().getNombre(), disciplinaDe(r.getLista(), primera), operario, fecha, opciones);
        }

        /**
         * La de la lista. La de un componente de tipo (V74) sirve en todas sus disciplinas: la de la visita que lo
         * escribió (prueba del tipo al límite 2026-12-23: un «Otro» de Electromecánico salía como Eléctrico); sin
         * visita, la primera.
         */
        private static String disciplinaDe(com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity l,
                EjecucionEntity primera) {
            if (l.getDisciplina() != null) {
                return l.getDisciplina().getCodigo();
            }
            if (primera != null && primera.getDisciplina() != null) {
                return primera.getDisciplina().getCodigo();
            }
            return l.getTipoComponente() == null ? null : l.getTipoComponente().getDisciplinas().stream()
                    .map(com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity::getCodigo)
                    .sorted().findFirst().orElse(null);
        }
    }

    /** Un repuesto ya confirmado con el que se puede unir. */
    public record Opcion(Long id, String nombre) {
    }

    public record Critico(Long ejecucionId, LocalDate fecha, Long estacionId, String estacion, String operario,
                          String disciplina, String texto) {
        public static Critico de(EjecucionEntity e) {
            return new Critico(e.getId(), e.getFecha(), e.getEstacion().getId(), e.getEstacion().getNombre(),
                    Nombres.de(e.getUsuario()), e.getDisciplina() != null ? e.getDisciplina().getCodigo() : null,
                    e.getCriticoOtro());
        }
    }
}
