package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ConjuntoElementoRepository extends JpaRepository<ConjuntoElementoEntity, Long> {

    /** Todo el contenido de esos conjuntos (también lo quitado), en su orden. */
    List<ConjuntoElementoEntity> findByConjunto_IdInOrderByOrdenAscIdAsc(Collection<Long> conjuntoIds);

    List<ConjuntoElementoEntity> findByConjunto_IdOrderByOrdenAscIdAsc(Long conjuntoId);

    /**
     * Todas las filas de ese elemento en ese conjunto (V74): la propia y las de cada tipo de equipo que lo tiene
     * («Rodamientos» del Motor 50 HP y del Motor 150 HP). Para leer una, {@link #paraEquipo} o {@link #propio}.
     */
    List<ConjuntoElementoEntity> findAllByConjunto_IdAndElemento_Id(Long conjuntoId, Long elementoId);

    /** Las filas de los componentes de ese tipo (V74), también las quitadas. */
    List<ConjuntoElementoEntity> findByTipoEquipo_Id(Long tipoEquipoId);

    /** Las filas de las piezas solo de ese equipo (V78), también las quitadas. */
    List<ConjuntoElementoEntity> findByEquipo_Id(Long equipoId);

    /** El elemento propio del conjunto (no el de un tipo de equipo), vigente o quitado. */
    default Optional<ConjuntoElementoEntity> propio(Long conjuntoId, Long elementoId) {
        return findAllByConjunto_IdAndElemento_Id(conjuntoId, elementoId).stream()
                .filter(ConjuntoElementoEntity::esPropio).findFirst();
    }

    /**
     * La fila que vale para ese equipo (V74): la suya si es una pieza solo de él (V78); si no la de su tipo; si no la
     * propia del conjunto; sin equipo (o sin ninguna de esas), la propia o la de cualquier tipo. Las vigentes antes que
     * las quitadas. La pieza solo de otro equipo nunca vale para este; sin equipo, solo si no hay otra.
     */
    default Optional<ConjuntoElementoEntity> paraEquipo(Long conjuntoId, Long elementoId, EquipoEntity equipo) {
        Long tipoId = equipo != null && equipo.getTipoEquipo() != null ? equipo.getTipoEquipo().getId() : null;
        Long equipoId = equipo != null ? equipo.getId() : null;
        return findAllByConjunto_IdAndElemento_Id(conjuntoId, elementoId).stream()
                .filter(ce -> equipo == null || ce.getEquipo() == null || ce.esSoloDe(equipoId))
                .min(java.util.Comparator.comparingInt(ce -> prioridad(ce, tipoId, equipoId)));
    }

    private static int prioridad(ConjuntoElementoEntity ce, Long tipoId, Long equipoId) {
        int origen = ce.esSoloDe(equipoId) ? 0 : ce.esDelTipo(tipoId) ? 1 : ce.esPropio() ? 2 : ce.getEquipo() == null ? 3 : 4;
        return (Boolean.TRUE.equals(ce.getStatus()) ? 0 : 5) + origen;
    }

    /** Elementos (en su conjunto, vigentes) que usan la lista de repuestos (V61). */
    List<ConjuntoElementoEntity> findByListaRepuestos_IdAndStatusTrue(Long listaId);

    /** «Por revisar»: elementos que un operario agregó con «Otro» y nadie ha revisado. */
    @Query("""
            SELECT ce FROM ConjuntoElementoEntity ce
            WHERE ce.status = true AND ce.provisional = true AND ce.conjunto.status = true
              AND (:disciplina IS NULL OR ce.conjunto.disciplina.codigo = :disciplina)
            ORDER BY ce.conjunto.nombre, ce.id""")
    List<ConjuntoElementoEntity> provisionales(@Param("disciplina") String disciplina);
}
