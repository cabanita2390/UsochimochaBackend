package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.application.dto.CronogramaCambioResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.CronogramaCambioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CronogramaCambioRepository extends JpaRepository<CronogramaCambioEntity, Long> {

    /** Los cambios de todas las publicaciones y solicitudes del año, por estación, actividad y mes. */
    @Query("""
        SELECT new com.app.usochicamochabackend.substation.application.dto.CronogramaCambioResponse(
            pub.id, sol.id, c.tipo, e.id, e.nombre, a.id, a.nombre, c.mes, c.semanaAntes, c.semana)
        FROM CronogramaCambioEntity c
        JOIN c.estacion e
        JOIN c.actividad a
        LEFT JOIN c.publicacion pub
        LEFT JOIN c.solicitud sol
        WHERE pub.anio = :anio OR sol.anio = :anio
        ORDER BY e.nombre, a.nombre, c.mes, c.id
        """)
    List<CronogramaCambioResponse> delAnio(@Param("anio") Integer anio);
}
