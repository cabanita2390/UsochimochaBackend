package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LecturaHorasRepository extends JpaRepository<LecturaHorasEntity, Long> {

    /** Lecturas de esos equipos, de la más reciente a la más vieja. */
    @Query("""
        SELECT l FROM LecturaHorasEntity l
        WHERE l.equipo.id IN :equipos
        ORDER BY l.fecha DESC, l.id DESC
        """)
    List<LecturaHorasEntity> deEquipos(@Param("equipos") Collection<Long> equipoIds);

    /** La última lectura de un equipo sin contar la de una visita (al editar esa misma visita). */
    @Query("""
        SELECT l FROM LecturaHorasEntity l
        WHERE l.equipo.id = :equipo AND (:excluirEjecucion IS NULL OR l.ejecucion.id <> :excluirEjecucion)
        ORDER BY l.fecha DESC, l.id DESC
        LIMIT 1
        """)
    Optional<LecturaHorasEntity> ultima(@Param("equipo") Long equipoId, @Param("excluirEjecucion") Long excluirEjecucion);

    /**
     * La lectura de un equipo inmediatamente anterior a una visita: de un día anterior o, el mismo día, de una
     * visita registrada antes (ejecucion null = visita nueva: cuentan todas las de ese día).
     */
    @Query("""
        SELECT l FROM LecturaHorasEntity l
        WHERE l.equipo.id = :equipo
          AND (l.fecha < :fecha OR (l.fecha = :fecha AND (:ejecucion IS NULL OR l.ejecucion.id < :ejecucion)))
        ORDER BY l.fecha DESC, l.ejecucion.id DESC, l.id DESC
        LIMIT 1
        """)
    Optional<LecturaHorasEntity> anteriorA(@Param("equipo") Long equipoId, @Param("fecha") java.time.LocalDate fecha,
            @Param("ejecucion") Long ejecucionId);

    /** La última lectura de un equipo hasta ese día (para recalcular el próximo cambio de una visita vieja). */
    @Query("""
        SELECT l FROM LecturaHorasEntity l
        WHERE l.equipo.id = :equipo AND l.fecha <= :fecha
        ORDER BY l.fecha DESC, l.id DESC
        LIMIT 1
        """)
    Optional<LecturaHorasEntity> ultimaHasta(@Param("equipo") Long equipoId, @Param("fecha") java.time.LocalDate fecha);

    /** El equipo ya tiene historia (visitas que lo tocaron). */
    boolean existsByEquipo_Id(Long equipoId);
}
