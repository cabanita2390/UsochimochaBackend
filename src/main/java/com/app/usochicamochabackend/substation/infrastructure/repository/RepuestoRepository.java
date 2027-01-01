package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RepuestoRepository extends JpaRepository<RepuestoEntity, Long> {

    /** Todos los repuestos de esos elementos-en-conjunto (también los quitados), en su orden. */
    List<RepuestoEntity> findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(Collection<Long> conjuntoElementoIds);

    List<RepuestoEntity> findByConjuntoElemento_IdOrderByOrdenAscIdAsc(Long conjuntoElementoId);

    /** Los de una lista compartida (V61), también los quitados, en su orden. */
    List<RepuestoEntity> findByLista_IdOrderByOrdenAscIdAsc(Long listaId);

    List<RepuestoEntity> findByLista_IdInOrderByOrdenAscIdAsc(Collection<Long> listaIds);

    /** «Por revisar»: repuestos escritos por un operario con «Otro», de un elemento o de una lista. */
    @Query("""
            SELECT r FROM RepuestoEntity r
            LEFT JOIN r.conjuntoElemento ce LEFT JOIN ce.conjunto c LEFT JOIN c.disciplina dc
            LEFT JOIN r.lista l LEFT JOIN l.disciplina dl
            WHERE r.status = true AND r.provisional = true
              AND (ce IS NULL OR (ce.status = true AND c.status = true))
              AND (l IS NULL OR l.status = true)
              AND (:disciplina IS NULL OR dc.codigo = :disciplina OR dl.codigo = :disciplina
                   OR (l IS NOT NULL AND l.disciplina IS NULL AND EXISTS (
                        SELECT 1 FROM TipoEquipoComponenteEntity tc JOIN tc.disciplinas td
                        WHERE tc = l.tipoComponente AND td.codigo = :disciplina)))
            ORDER BY r.id""")
    List<RepuestoEntity> provisionales(@Param("disciplina") String disciplina);
}
