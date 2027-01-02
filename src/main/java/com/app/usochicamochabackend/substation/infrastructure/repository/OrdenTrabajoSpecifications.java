package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import java.util.Map;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.codigos;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.contiene;
import static com.app.usochicamochabackend.common.tabla.BusquedaSql.contieneFecha;
import com.app.usochicamochabackend.substation.infrastructure.entity.OrdenTrabajoEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Filtros opcionales de GET /ordenes (mismo patrón que EjecucionSpecifications). */
public final class OrdenTrabajoSpecifications {

    private OrdenTrabajoSpecifications() {
    }

    /**
     * @param vencidas true = solo las que siguen en curso con la fecha límite ya pasada
     * @param hoy      fecha de referencia para "vencidas"
     */
    public static Specification<OrdenTrabajoEntity> conFiltros(
            List<String> estados, Long estacionId, String prioridad, Boolean vencidas, String disciplina,
            Long asignadoAId, LocalDate hoy) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            predicados.add(cb.isTrue(root.get("status")));
            if (estados != null && !estados.isEmpty()) {
                predicados.add(root.get("estado").in(estados));
            }
            if (estacionId != null) {
                predicados.add(cb.equal(root.get("estacion").get("id"), estacionId));
            }
            if (prioridad != null && !prioridad.isBlank()) {
                predicados.add(cb.equal(root.get("prioridad"), prioridad));
            }
            if (Boolean.TRUE.equals(vencidas)) {
                predicados.add(root.get("estado").in(OrdenTrabajoEntity.ASIGNADA, OrdenTrabajoEntity.POR_VERIFICAR));
                predicados.add(cb.lessThan(root.get("fechaLimite"), hoy));
            }
            if (disciplina != null && !disciplina.isBlank()) {
                predicados.add(cb.equal(root.get("disciplina").get("codigo"), disciplina));
            }
            if (asignadoAId != null) {
                predicados.add(cb.equal(root.get("asignadoA").get("id"), asignadoAId));
            }
            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    // Las etiquetas de la tabla de la web: se busca lo que se ve, no el código.
    private static final Map<String, String> PRIORIDAD = Map.of("ALTA", "Alta", "MEDIA", "Media");
    private static final Map<String, String> ESTADO = Map.of(OrdenTrabajoEntity.ASIGNADA, "Asignada",
            OrdenTrabajoEntity.POR_VERIFICAR, "Por verificar", OrdenTrabajoEntity.CERRADA, "Cerrada",
            OrdenTrabajoEntity.ANULADA, "Anulada");

    /** Órdenes que tienen todas las palabras en las columnas de la lista; sin texto, todas. */
    public static Specification<OrdenTrabajoEntity> buscar(String texto) {
        List<String> palabras = ConsultaTabla.palabras(texto);
        return (root, query, cb) -> palabras.isEmpty() ? cb.conjunction()
                : cb.and(palabras.stream().map(p -> palabra(root, cb, p)).toArray(Predicate[]::new));
    }

    private static Predicate palabra(Root<OrdenTrabajoEntity> root, CriteriaBuilder cb, String p) {
        List<Predicate> en = new ArrayList<>();
        en.add(contieneFecha(cb, root.get("fechaLimite"), p));
        for (Expression<String> columna : List.<Expression<String>>of(root.get("consecutivo"),
                root.join("estacion", JoinType.LEFT).get("nombre"),
                root.join("ejecucionOrigen", JoinType.LEFT).get("observaciones"),
                root.join("asignadoA", JoinType.LEFT).get("fullName"), root.join("asignadoA", JoinType.LEFT).get("username"))) {
            en.add(contiene(cb, columna, p));
        }
        en.add(root.get("prioridad").in(codigos(PRIORIDAD, p)));
        en.add(root.get("estado").in(codigos(ESTADO, p)));
        if ("cualquier operario".contains(p)) {
            en.add(cb.isNull(root.get("asignadoA")));
        }
        return cb.or(en.toArray(new Predicate[0]));
    }
}
