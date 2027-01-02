package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConjuntoRepository extends JpaRepository<ConjuntoEntity, Long> {
    List<ConjuntoEntity> findByDisciplina_CodigoAndStatusTrueOrderByNombreAsc(String disciplinaCodigo);

    List<ConjuntoEntity> findByStatusTrueOrderByNombreAsc();

    /** Conjuntos activos cuyos equipos nacen de ese tipo (V74). */
    List<ConjuntoEntity> findByTipoEquipo_IdAndStatusTrue(Long tipoEquipoId);

    List<ConjuntoEntity> findByTipoEquipoBomba_IdAndStatusTrue(Long tipoEquipoId);

    /** Los conjuntos activos que tienen el tipo por defecto, para el motor (o fuera del par) o para la bomba. */
    default List<ConjuntoEntity> conTipoPorDefecto(Long tipoEquipoId) {
        List<ConjuntoEntity> todos = new java.util.ArrayList<>(findByTipoEquipo_IdAndStatusTrue(tipoEquipoId));
        findByTipoEquipoBomba_IdAndStatusTrue(tipoEquipoId).stream()
                .filter(c -> todos.stream().noneMatch(o -> o.getId().equals(c.getId()))).forEach(todos::add);
        return todos;
    }

    List<ConjuntoEntity> findByDisciplina_CodigoOrderByNombreAsc(String disciplinaCodigo);

    List<ConjuntoEntity> findAllByOrderByNombreAsc();

    /** Lo marcó alguna visita: el nombre se puede corregir, pero no cambia de disciplina. */
    @Query("SELECT COUNT(e) > 0 FROM EjecucionEntity e JOIN e.conjuntos x WHERE x.id = :id")
    boolean enUso(@Param("id") Long id);

    /**
     * Sube la versión en la base sin tocar la entidad en memoria (revisión 2026-12-22): ConjuntoEntity es @Data, así que
     * cambiarle la versión mientras está en el Set de conjuntos de una visita le cambia el hashCode y Hibernate vuelve
     * a insertar la fila de mant_ejecucion_conjunto.
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE ConjuntoEntity c SET c.version = COALESCE(c.version, 0) + 1 WHERE c.id IN :ids")
    int subirVersion(@Param("ids") java.util.Collection<Long> ids);
}
