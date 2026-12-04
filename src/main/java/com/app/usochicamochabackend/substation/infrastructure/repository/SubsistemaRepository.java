package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.SubsistemaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubsistemaRepository extends JpaRepository<SubsistemaEntity, Long> {

    /** Subsistemas de una estación, en su orden (Configuración muestra también los quitados). */
    List<SubsistemaEntity> findByEstacion_IdOrderByOrdenAscNombreAsc(Long estacionId);
}
