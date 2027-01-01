package com.app.usochicamochabackend.vehicleinspection.infrastructure.repository;

import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.List;

@Repository
public interface InspPreOperativaRepository extends JpaRepository<InspPreOperativaEntity, Long> {

    Optional<InspPreOperativaEntity> findByUuidCliente(String uuidCliente);
    
    @Query("SELECT i FROM InspPreOperativaEntity i WHERE i.idVehiculo = :vehicleId ORDER BY i.fechaRegistro DESC LIMIT 1")
    Optional<InspPreOperativaEntity> findLatestByVehicleId(@Param("vehicleId") Integer vehicleId);

    @Query("SELECT i FROM InspPreOperativaEntity i WHERE i.idVehiculo = :vehicleId AND i.kilometrajeReportado > 0 "
            + "ORDER BY i.fechaRegistro DESC, i.idInspeccion DESC LIMIT 1")
    Optional<InspPreOperativaEntity> findUltimaConKilometraje(@Param("vehicleId") Integer vehicleId);

    interface UltimaInspeccion {
        Integer getIdVehiculo();
        java.time.LocalDateTime getFecha();
    }

    /** Fecha de la última inspección de cada vehículo, todas en una sola consulta. */
    @Query("SELECT i.idVehiculo AS idVehiculo, MAX(i.fechaRegistro) AS fecha FROM InspPreOperativaEntity i "
            + "WHERE i.idVehiculo IN :ids GROUP BY i.idVehiculo")
    List<UltimaInspeccion> findUltimaFechaPorVehiculo(@Param("ids") java.util.Collection<Integer> ids);

    /**
     * Última inspección de cada vehículo, todas en una sola consulta.
     * Si dos tienen la misma fecha vienen ambas, primero la registrada de última.
     */
    @Query("SELECT i FROM InspPreOperativaEntity i WHERE i.idVehiculo IN :ids AND i.fechaRegistro = ("
            + "SELECT MAX(o.fechaRegistro) FROM InspPreOperativaEntity o WHERE o.idVehiculo = i.idVehiculo) "
            + "ORDER BY i.idInspeccion DESC")
    List<InspPreOperativaEntity> findUltimasPorVehiculo(@Param("ids") java.util.Collection<Integer> ids);

    /** Última inspección de cada vehículo o moto activo, primero la registrada de última. */
    @Query("SELECT i FROM InspPreOperativaEntity i JOIN FETCH i.vehiculo v WHERE (v.activo IS NULL OR v.activo = true) "
            + "AND i.fechaRegistro = (SELECT MAX(o.fechaRegistro) FROM InspPreOperativaEntity o "
            + "WHERE o.idVehiculo = i.idVehiculo) ORDER BY i.idInspeccion DESC")
    List<InspPreOperativaEntity> findUltimasDeVehiculosActivos();

    @Query("SELECT i FROM InspPreOperativaEntity i JOIN i.vehiculo v WHERE v.idTipoVehiculo = :typeId ORDER BY i.fechaRegistro DESC")
    List<InspPreOperativaEntity> findAllByVehicleType(@Param("typeId") Integer typeId);

    @Query("SELECT i FROM InspPreOperativaEntity i JOIN i.vehiculo v JOIN v.tipoVehiculo t WHERE UPPER(t.nombreTipo) != 'MOTOCICLETA' ORDER BY i.fechaRegistro DESC")
    List<InspPreOperativaEntity> findAllNonMoto();

    @Query("SELECT i FROM InspPreOperativaEntity i JOIN i.vehiculo v JOIN v.tipoVehiculo t WHERE UPPER(t.nombreTipo) = UPPER(:typeName) ORDER BY i.fechaRegistro DESC")
    List<InspPreOperativaEntity> findAllByVehicleTypeName(@Param("typeName") String typeName);
}
