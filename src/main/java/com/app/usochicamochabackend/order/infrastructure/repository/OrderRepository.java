package com.app.usochicamochabackend.order.infrastructure.repository;

import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
    List<OrderEntity> getAllByInspectionId(Long inspectionId);

    /** Las que no se han ejecutado (estado distinto del que recibe). */
    @Query("SELECT o FROM OrderEntity o WHERE o.status IS NULL OR o.status <> :estado")
    List<OrderEntity> findAllConEstadoDistinto(@Param("estado") String estado);

    List<OrderEntity> findAllByInspection_IdIn(java.util.Collection<Long> ids);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection.idInspeccion IN :ids")
    List<OrderEntity> findAllByVehicleInspectionIds(@Param("ids") java.util.Collection<Long> ids);
    Page<OrderEntity> findAllByInspectionIsNotNull(Pageable pageable);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection.idInspeccion = :vehicleInspectionId")
    List<OrderEntity> getAllByVehicleInspectionId(@Param("vehicleInspectionId") Long vehicleInspectionId);

    Page<OrderEntity> findAllByVehicleInspectionIsNotNull(Pageable pageable);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection.idVehiculo = :vehicleId")
    List<OrderEntity> findAllByVehicleId(@Param("vehicleId") Integer vehicleId);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection IS NOT NULL " +
            "AND LOWER(o.vehicleInspection.vehiculo.tipoVehiculo.nombreTipo) = LOWER(:tipo)")
    Page<OrderEntity> findAllByVehicleInspectionIsNotNullAndTipoVehiculo(@Param("tipo") String tipo, Pageable pageable);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection IS NOT NULL " +
            "AND (o.vehicleInspection.vehiculo.tipoVehiculo.nombreTipo IS NULL " +
            "     OR LOWER(o.vehicleInspection.vehiculo.tipoVehiculo.nombreTipo) <> LOWER(:tipo))")
    Page<OrderEntity> findAllByVehicleInspectionIsNotNullAndTipoVehiculoNot(@Param("tipo") String tipo, Pageable pageable);
}