package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.PublicacionSemanaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PublicacionSemanaRepository extends JpaRepository<PublicacionSemanaEntity, Long> {

    List<PublicacionSemanaEntity> findByPublicacion_IdOrderById(Long publicacionId);
}
