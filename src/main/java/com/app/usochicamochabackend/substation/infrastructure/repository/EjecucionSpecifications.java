package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import com.app.usochicamochabackend.substation.infrastructure.entity.OrdenTrabajoEntity;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import java.util.Map;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.codigos;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.contiene;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.contieneFecha;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.HallazgoSeguimientoEntity;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Filtros opcionales de GET /ejecuciones como Specification en vez de métodos derivados
 * (findByXAndYAndZ...): con 6 filtros optativos (estación, rango de fechas, esProgramada,
 * resultado, actividad, tipoMantenimiento, tipoActividad) la explosión combinatoria de
 * métodos derivados (2^6) ya no es manejable — este es el primer lugar de la app con
 * tantos filtros optativos combinables a la vez.
 */
public final class EjecucionSpecifications {

    private EjecucionSpecifications() {
    }

    public static Specification<EjecucionEntity> filtrar(
            Long estacionId, LocalDate desde, LocalDate hasta, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina) {
        return filtrar(estacionId, desde, hasta, esProgramada, resultado, actividadId, tipoMantenimiento, tipoActividad,
                seguimiento, disciplina, null);
    }

    public static Specification<EjecucionEntity> filtrar(
            Long estacionId, LocalDate desde, LocalDate hasta, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden) {
        return filtrar(estacionId, desde, hasta, esProgramada, resultado, actividadId, tipoMantenimiento, tipoActividad,
                seguimiento, disciplina, conOrden, null);
    }

    /**
     * @param conOrden   true = solo visitas de órdenes de trabajo; false = sin ellas; null = todas. Con
     *                   esProgramada=false (imprevistos) las visitas de órdenes nunca entran: van aparte.
     * @param elementoId solo las visitas que marcaron ese elemento (Eléctrico); null = todas.
     */
    public static Specification<EjecucionEntity> filtrar(
            Long estacionId, LocalDate desde, LocalDate hasta, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden, Long elementoId) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            predicados.add(cb.between(root.get("fecha"), desde, hasta));
            if (estacionId != null) {
                predicados.add(cb.equal(root.get("estacion").get("id"), estacionId));
            }
            if (esProgramada != null) {
                predicados.add(cb.equal(root.get("esProgramada"), esProgramada));
                if (!esProgramada) {
                    predicados.add(cb.isNull(root.get("orden")));
                }
            }
            if (conOrden != null) {
                predicados.add(conOrden ? cb.isNotNull(root.get("orden")) : cb.isNull(root.get("orden")));
            }
            if (resultado != null && !resultado.isEmpty()) {
                predicados.add(root.get("resultado").in(resultado));
            }
            if (actividadId != null) {
                predicados.add(cb.equal(root.get("actividad").get("id"), actividadId));
            }
            if (tipoMantenimiento != null) {
                predicados.add(cb.equal(root.get("tipoMantenimiento"), tipoMantenimiento));
            }
            if (disciplina != null && !disciplina.isBlank()) {
                predicados.add(cb.equal(root.get("disciplina").get("codigo"), disciplina));
            }
            if (tipoActividad != null) {
                predicados.add(cb.equal(root.get("tipoActividad"), tipoActividad));
            }
            if (elementoId != null) {
                // EXISTS en vez de JOIN: un JOIN a la colección repetiría filas y descuadraría la paginación.
                Subquery<Long> sq = query.subquery(Long.class);
                Join<EjecucionEntity, ?> marcados = sq.correlate(root).join("elementos");
                sq.select(marcados.get("id")).where(cb.equal(marcados.get("elemento").get("id"), elementoId),
                        cb.isTrue(marcados.get("intervenido")));
                predicados.add(cb.exists(sq));
            }
            if (seguimiento != null && !seguimiento.isEmpty()) {
                // EjecucionEntity no conoce su seguimiento (la FK está del lado del seguimiento):
                // EXISTS (seguimiento activo de esta ejecución con alguno de los estados pedidos).
                Subquery<Long> sq = query.subquery(Long.class);
                Root<HallazgoSeguimientoEntity> seg = sq.from(HallazgoSeguimientoEntity.class);
                sq.select(seg.get("id")).where(
                        cb.equal(seg.get("ejecucion"), root),
                        seg.get("estado").in(seguimiento),
                        cb.isTrue(seg.get("status")));
                predicados.add(cb.exists(sq));
            }
            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    // Las etiquetas de la tabla de la web: se busca lo que se ve, no el código.
    private static final Map<String, String> RESULTADO = Map.of("CONFORME", "Conforme", "CON_HALLAZGOS", "Con hallazgos",
            "REQUIERE_INTERVENCION", "Requiere intervención");
    private static final Map<String, String> SEGUIMIENTO = Map.of("ABIERTO", "Sin atender", "EN_PROCESO", "En corrección",
            "RESUELTO", "Resuelto");

    /** Visitas que tienen todas las palabras en las columnas de la lista; sin texto, todas. */
    public static Specification<EjecucionEntity> buscar(String texto) {
        List<String> palabras = ConsultaTabla.palabras(texto);
        return (root, query, cb) -> palabras.isEmpty() ? cb.conjunction()
                : cb.and(palabras.stream().map(p -> palabra(root, query, cb, p)).toArray(Predicate[]::new));
    }

    private static Predicate palabra(Root<EjecucionEntity> root, CriteriaQuery<?> query, CriteriaBuilder cb, String p) {
        List<Predicate> en = new ArrayList<>();
        en.add(contieneFecha(cb, root.get("fecha"), p));
        for (Expression<String> columna : List.<Expression<String>>of(
                root.join("estacion", JoinType.LEFT).get("nombre"), root.join("disciplina", JoinType.LEFT).get("nombre"),
                root.join("actividad", JoinType.LEFT).get("nombre"), root.get("descripcionLibre"),
                root.get("tipoMantenimiento"), root.get("tipoActividad"),
                root.join("usuario", JoinType.LEFT).get("fullName"), root.join("usuario", JoinType.LEFT).get("username"))) {
            en.add(contiene(cb, columna, p));
        }
        en.add(root.get("resultado").in(codigos(RESULTADO, p)));
        if ("orden de trabajo".contains(p)) {
            en.add(cb.isNotNull(root.get("orden")));
        }
        if ("cronograma".contains(p)) {
            en.add(cb.and(cb.isNull(root.get("orden")), cb.isTrue(root.get("esProgramada"))));
        }
        if ("imprevisto".contains(p)) {
            en.add(cb.and(cb.isNull(root.get("orden")), cb.isFalse(root.get("esProgramada"))));
        }
        Subquery<Long> seguimiento = query.subquery(Long.class);
        Root<HallazgoSeguimientoEntity> seg = seguimiento.from(HallazgoSeguimientoEntity.class);
        seguimiento.select(seg.get("id")).where(cb.equal(seg.get("ejecucion"), root),
                seg.get("estado").in(codigos(SEGUIMIENTO, p)), cb.isTrue(seg.get("status")));
        en.add(cb.exists(seguimiento));
        // «En corrección · OT-EB-00003»: la orden que corrige el hallazgo.
        Subquery<Long> correccion = query.subquery(Long.class);
        Root<OrdenTrabajoEntity> ot = correccion.from(OrdenTrabajoEntity.class);
        correccion.select(ot.get("id")).where(cb.equal(ot.get("ejecucionOrigen"), root), cb.isTrue(ot.get("status")),
                ot.get("estado").in(OrdenTrabajoEntity.ASIGNADA, OrdenTrabajoEntity.POR_VERIFICAR),
                contiene(cb, ot.get("consecutivo"), p));
        en.add(cb.exists(correccion));
        return cb.or(en.toArray(new Predicate[0]));
    }
}
