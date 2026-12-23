package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.MotivoRetrasoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MotivoRetrasoRepository extends JpaRepository<MotivoRetrasoEntity, Long> {

    /** Todos, en su orden (Configuración muestra también los quitados). */
    List<MotivoRetrasoEntity> findAllByOrderByOrdenAscNombreAsc();

    /** Los que ofrece el móvil. */
    List<MotivoRetrasoEntity> findByStatusTrueOrderByOrdenAscNombreAsc();
}
