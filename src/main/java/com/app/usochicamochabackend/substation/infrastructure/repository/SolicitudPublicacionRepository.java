package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.SolicitudPublicacionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SolicitudPublicacionRepository extends JpaRepository<SolicitudPublicacionEntity, Long> {

    Optional<SolicitudPublicacionEntity> findFirstByAnioAndEstado(Integer anio, String estado);

    List<SolicitudPublicacionEntity> findByEstadoOrderById(String estado);

    List<SolicitudPublicacionEntity> findByAnioOrderByIdDesc(Integer anio);

    /** Bloqueada para escritura: dos respuestas a la vez no la aprueban y la rechazan. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudPublicacionEntity s WHERE s.id = :id")
    Optional<SolicitudPublicacionEntity> findByIdParaResponder(@Param("id") Long id);
}
