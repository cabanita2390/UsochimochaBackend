package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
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

    Optional<ConjuntoElementoEntity> findByConjunto_IdAndElemento_Id(Long conjuntoId, Long elementoId);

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
