package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Las listas de actividades nunca traen las de un solo uso (V61): las escribió quien creó una orden de trabajo y solo
 * esa orden las usa. Se buscan por id ({@code findById}) desde la orden y su visita.
 */
public interface ActividadRepository extends JpaRepository<ActividadEntity, Long> {

    @Query("""
        SELECT a FROM ActividadEntity a
        WHERE a.disciplina.codigo = :disciplinaCodigo AND a.capturaMovilHabilitada = TRUE AND a.status = TRUE
          AND a.deUnUso = FALSE
        ORDER BY a.nombre
        """)
    List<ActividadEntity> findByDisciplina_CodigoAndCapturaMovilHabilitadaTrueAndStatusTrueOrderByNombreAsc(
            @Param("disciplinaCodigo") String disciplinaCodigo);

    @Query("""
        SELECT a FROM ActividadEntity a
        WHERE a.capturaMovilHabilitada = TRUE AND a.status = TRUE AND a.deUnUso = FALSE
        ORDER BY a.nombre
        """)
    List<ActividadEntity> findByCapturaMovilHabilitadaTrueAndStatusTrueOrderByNombreAsc();

    @Query("""
        SELECT a FROM ActividadEntity a
        WHERE a.disciplina.codigo = :disciplinaCodigo AND a.deUnUso = FALSE
        ORDER BY a.nombre
        """)
    List<ActividadEntity> findByDisciplina_CodigoOrderByNombreAsc(@Param("disciplinaCodigo") String disciplinaCodigo);

    @Query("SELECT a FROM ActividadEntity a WHERE a.deUnUso = FALSE ORDER BY a.nombre")
    List<ActividadEntity> findAllByOrderByNombreAsc();
}
