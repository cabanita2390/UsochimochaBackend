package com.app.usochicamochabackend.update.infrastructure.repository;

import com.app.usochicamochabackend.update.infrastructure.entity.VehicleOilChangeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VehicleOilChangeRepository extends JpaRepository<VehicleOilChangeEntity, Long> {

    Optional<VehicleOilChangeEntity> findFirstByVehicleIdVehiculoAndStatusOrderByDateStampDescIdDesc(Integer vehicleId, Boolean status);

    @Query("SELECT v FROM VehicleOilChangeEntity v WHERE v.vehicle.placa = :placa AND v.status = true ORDER BY v.dateStamp DESC, v.id DESC")
    List<VehicleOilChangeEntity> findAllByPlacaOrderByDateStampDesc(@Param("placa") String placa);

    /**
     * Último cambio de aceite vigente de cada vehículo, todos en una sola consulta.
     * Si dos tienen la misma fecha vienen ambos, primero el registrado de último.
     */
    @Query("SELECT c FROM VehicleOilChangeEntity c LEFT JOIN FETCH c.brand "
            + "WHERE c.vehicle.idVehiculo IN :ids AND c.status = true AND c.dateStamp = ("
            + "SELECT MAX(o.dateStamp) FROM VehicleOilChangeEntity o "
            + "WHERE o.vehicle.idVehiculo = c.vehicle.idVehiculo AND o.status = true) ORDER BY c.id DESC")
    List<VehicleOilChangeEntity> findUltimosPorVehiculo(@Param("ids") java.util.Collection<Integer> ids);

    Optional<VehicleOilChangeEntity> findByIdAndStatus(Long id, Boolean status);

    Optional<VehicleOilChangeEntity> findByUuidCliente(String uuidCliente);
}
