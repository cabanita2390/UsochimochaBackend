package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EjecucionElementoRepository extends JpaRepository<EjecucionElementoEntity, Long> {

    /** Lo marcado en esos equipos, de la visita más reciente a la más vieja. */
    @Query("""
        SELECT m FROM EjecucionElementoEntity m JOIN FETCH m.ejecucion e
        WHERE m.equipo.id IN :equipos
        ORDER BY e.fecha DESC, e.id DESC, m.id
        """)
    List<EjecucionElementoEntity> deEquipos(@Param("equipos") Collection<Long> equipoIds);

    /** El equipo ya tiene historia (visitas que lo tocaron). */
    boolean existsByEquipo_Id(Long equipoId);

    /** La primera visita que marcó ese elemento en ese conjunto: quién lo escribió y cuándo, en «Por revisar». */
    Optional<EjecucionElementoEntity> findFirstByConjunto_IdAndElemento_IdOrderByIdAsc(Long conjuntoId, Long elementoId);
}
