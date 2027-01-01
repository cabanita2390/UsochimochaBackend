package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TipoEquipoRepository extends JpaRepository<TipoEquipoEntity, Long> {

    List<TipoEquipoEntity> findAllByOrderByNombreAsc();
}
