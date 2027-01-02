package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EjecucionRepuestoRepository extends JpaRepository<EjecucionRepuestoEntity, Long> {

    /** Repuestos cambiados en esos equipos, del más reciente al más viejo. */
    @Query("""
        SELECT r FROM EjecucionRepuestoEntity r JOIN FETCH r.ejecucion e
        WHERE r.equipo.id IN :equipos
        ORDER BY e.fecha DESC, r.id DESC
        """)
    List<EjecucionRepuestoEntity> deEquipos(@Param("equipos") Collection<Long> equipoIds);

    /** Unir un repuesto «Por revisar» con otro: las visitas pasan a apuntar al que queda. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE EjecucionRepuestoEntity r SET r.repuesto.id = :destino, r.repuestoNombre = :nombre
        WHERE r.repuesto.id = :origen
        """)
    int reasignarRepuesto(@Param("origen") Long origen, @Param("destino") Long destino, @Param("nombre") String nombre);

    /** Las visitas que usaron ese repuesto del catálogo. */
    @Query("SELECT r FROM EjecucionRepuestoEntity r JOIN FETCH r.ejecucion e WHERE r.repuesto.id = :repuesto")
    List<EjecucionRepuestoEntity> deRepuesto(@Param("repuesto") Long repuestoId);

    /** Cuántas visitas usaron cada repuesto: [repuestoId, visitas]. Los que ninguna usó no vienen. */
    @Query("""
        SELECT r.repuesto.id, COUNT(DISTINCT r.ejecucion.id) FROM EjecucionRepuestoEntity r
        WHERE r.repuesto.id IN :repuestos GROUP BY r.repuesto.id
        """)
    List<Object[]> visitasPorRepuesto(@Param("repuestos") Collection<Long> repuestoIds);

    /** La primera visita que usó ese repuesto: quién lo escribió y cuándo, en «Por revisar». */
    Optional<EjecucionRepuestoEntity> findFirstByRepuesto_IdOrderByIdAsc(Long repuestoId);

    /** «Cambio total» de un elemento en su conjunto, en todas las visitas (para recalcular su próximo cambio). */
    @Query("""
        SELECT r FROM EjecucionRepuestoEntity r JOIN FETCH r.ejecucion e
        WHERE r.elementoCompleto = TRUE AND r.repuesto IS NULL AND r.conjunto.id = :conjunto AND r.elemento.id = :elemento
        """)
    List<EjecucionRepuestoEntity> completosDe(@Param("conjunto") Long conjuntoId, @Param("elemento") Long elementoId);

    /** El equipo ya tiene historia (visitas que lo tocaron). */
    boolean existsByEquipo_Id(Long equipoId);
}
