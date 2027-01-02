package com.app.usochicamochabackend.catalog.infrastructure.repository;

import com.app.usochicamochabackend.catalog.infrastructure.entity.UbicacionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UbicacionRepository extends JpaRepository<UbicacionEntity, Integer> {
    List<UbicacionEntity> findByActivoTrue();

    boolean existsByNombreUbicacionIgnoreCase(String nombreUbicacion);
    List<UbicacionEntity> findByStatusTrue();
    Optional<UbicacionEntity> findByIdAndStatusTrue(Integer id);
    Optional<UbicacionEntity> findFirstByNombreUbicacionIgnoreCase(String nombreUbicacion);

    boolean existsByNombreUbicacionIgnoreCaseAndIdNot(String nombreUbicacion, Integer id);
}
