package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EquipoRepository extends JpaRepository<EquipoEntity, Long> {

    /** Equipos de una estación (activos o todos), en el orden de Configuración. */
    @Query("""
        SELECT e FROM EquipoEntity e
        WHERE e.estacion.id = :estacionId AND (:incluirInactivos = TRUE OR e.status = TRUE)
        ORDER BY e.conjunto.nombre, e.orden, e.nombre
        """)
    List<EquipoEntity> deEstacion(@Param("estacionId") Long estacionId,
            @Param("incluirInactivos") boolean incluirInactivos);

    /** Equipos activos que ve una disciplina (lo que guarda el móvil para trabajar sin señal). */
    @Query("""
        SELECT DISTINCT e FROM EquipoEntity e JOIN e.disciplinas d
        WHERE e.status = TRUE AND d.codigo = :disciplina
        ORDER BY e.estacion.id, e.conjunto.id, e.orden, e.nombre
        """)
    List<EquipoEntity> activosDeDisciplina(@Param("disciplina") String disciplina);

    /** Todos (Configuración), opcionalmente de una estación. */
    @Query("""
        SELECT e FROM EquipoEntity e
        WHERE (:estacionId IS NULL OR e.estacion.id = :estacionId)
        ORDER BY e.estacion.nombre, e.conjunto.nombre, e.orden, e.nombre
        """)
    List<EquipoEntity> paraConfiguracion(@Param("estacionId") Long estacionId);

    /**
     * Equipos activos de una estación que aparecen en el conjunto (V59, D10): el de origen o uno compartido.
     * El Motor 1, creado en «Motores» de Eléctrico, sale también en «Motor» de Electromecánico.
     */
    @Query("""
        SELECT e FROM EquipoEntity e JOIN e.conjuntos c
        WHERE e.estacion.id = :estacionId AND c.id = :conjuntoId AND e.status = TRUE
        ORDER BY e.orden, e.nombre
        """)
    List<EquipoEntity> activosEnConjunto(@Param("estacionId") Long estacionId, @Param("conjuntoId") Long conjuntoId);

    /** El equipo activo con ese papel en una línea (V61, D24): el motor de la bomba, para sus horas (D25). */
    @Query("""
        SELECT e FROM EquipoEntity e
        WHERE e.estacion.id = :estacionId AND e.subsistema.id = :subsistemaId AND e.rolPar = :rol AND e.status = TRUE
        ORDER BY e.orden, e.id
        """)
    List<EquipoEntity> conRolEnLinea(@Param("estacionId") Long estacionId, @Param("subsistemaId") Long subsistemaId,
            @Param("rol") String rol);

    /**
     * Estaciones con más de un equipo activo del conjunto, con cuántos tiene cada una (la que más primero).
     * Mientras haya alguna, el conjunto no puede pasar a «uno por estación».
     */
    @Query("""
        SELECT e.estacion.nombre, COUNT(e) FROM EquipoEntity e JOIN e.conjuntos c
        WHERE c.id = :conjuntoId AND e.status = TRUE
        GROUP BY e.estacion.nombre
        HAVING COUNT(e) > 1
        ORDER BY COUNT(e) DESC, e.estacion.nombre
        """)
    List<Object[]> estacionesConVarios(@Param("conjuntoId") Long conjuntoId);

    /** Equipos activos de un subsistema (D12): mientras haya, no se puede quitar. */
    long countBySubsistema_IdAndStatusTrue(Long subsistemaId);

    /** Equipos activos de una clase de máquina (V61). */
    long countByTipoEquipo_IdAndStatusTrue(Long tipoEquipoId);

    /** Los equipos activos de ese tipo (V74: dónde se proyectan sus componentes). */
    List<EquipoEntity> findByTipoEquipo_IdAndStatusTrue(Long tipoEquipoId);

    @Query("""
        SELECT e FROM EquipoEntity e
        WHERE e.estacion.id = :estacionId AND e.status = TRUE AND LOWER(e.nombre) = LOWER(:nombre)
        """)
    Optional<EquipoEntity> activoPorNombre(@Param("estacionId") Long estacionId, @Param("nombre") String nombre);
}
