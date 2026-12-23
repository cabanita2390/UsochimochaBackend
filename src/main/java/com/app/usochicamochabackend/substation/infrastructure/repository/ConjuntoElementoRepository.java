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

    /** El elemento propio del conjunto (no el de un tipo de equipo), vigente o quitado. */
    default Optional<ConjuntoElementoEntity> propio(Long conjuntoId, Long elementoId) {
        return findAllByConjunto_IdAndElemento_Id(conjuntoId, elementoId).stream()
                .filter(ConjuntoElementoEntity::esPropio).findFirst();
    }

    /**
     * La fila que vale para ese equipo (V74): la de su tipo si la tiene; si no la propia del conjunto; sin equipo (o
     * sin ninguna de esas), la propia o la de cualquier tipo. Las vigentes antes que las quitadas.
     */
    default Optional<ConjuntoElementoEntity> paraEquipo(Long conjuntoId, Long elementoId, EquipoEntity equipo) {
        Long tipoId = equipo != null && equipo.getTipoEquipo() != null ? equipo.getTipoEquipo().getId() : null;
        return findAllByConjunto_IdAndElemento_Id(conjuntoId, elementoId).stream()
                .min(java.util.Comparator.comparingInt(ce -> prioridad(ce, tipoId)));
    }

    private static int prioridad(ConjuntoElementoEntity ce, Long tipoId) {
        int origen = ce.esPropio() ? 1
                : tipoId != null && tipoId.equals(ce.getTipoEquipo().getId()) ? 0 : 2;
        return (Boolean.TRUE.equals(ce.getStatus()) ? 0 : 3) + origen;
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
