package com.app.usochicamochabackend.order.infrastructure.repository;

import com.app.usochicamochabackend.order.application.service.FilaOrden;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
    List<OrderEntity> getAllByInspectionId(Long inspectionId);

    /** Para ejecutarla: la segunda petición espera a la primera y ya la ve ejecutada (dos personas o un doble envío). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrderEntity o WHERE o.id = :id")
    Optional<OrderEntity> findByIdForUpdate(@Param("id") Long id);

    /** Las órdenes de flota ejecutadas o las que faltan, con la misma regla de las listas ({@link #EJECUTADA}). */
    @Query("SELECT o FROM OrderEntity o WHERE " + EJECUTADA)
    List<OrderEntity> segunEjecutada(@Param("ejecutada") boolean ejecutada);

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

    /** Lo mismo que muestra la lista como completada; «Done» es de órdenes antiguas. */
    String EJECUTADA = "(CASE WHEN LOWER(COALESCE(o.status, '')) IN ('completada', 'done') THEN TRUE ELSE FALSE END) = :ejecutada";

    @Query("SELECT o FROM OrderEntity o WHERE o.inspection IS NOT NULL AND " + EJECUTADA)
    Page<OrderEntity> deMaquinaria(@Param("ejecutada") boolean ejecutada, Pageable pageable);

    @Query("SELECT o FROM OrderEntity o WHERE o.inspection.machine.id = :maquinaId AND " + EJECUTADA + " ORDER BY o.id")
    List<OrderEntity> deLaMaquina(@Param("maquinaId") Long maquinaId, @Param("ejecutada") boolean ejecutada);

    @Query("SELECT o FROM OrderEntity o WHERE o.vehicleInspection.idVehiculo = :vehiculoId AND " + EJECUTADA + " ORDER BY o.id")
    List<OrderEntity> delVehiculo(@Param("vehiculoId") Integer vehiculoId, @Param("ejecutada") boolean ejecutada);

    /** Las columnas de la lista de órdenes de máquinas, sin cargar cada orden completa; primero la más reciente. */
    @Query("SELECT new com.app.usochicamochabackend.order.application.service.FilaOrden(o.id, o.consecutive, o.description, "
            + "o.status, o.date, m.name, m.model, m.numInterIdentification) "
            + "FROM OrderEntity o JOIN o.inspection i LEFT JOIN i.machine m ORDER BY o.id DESC")
    List<FilaOrden> filasDeMaquinaria();

    /** Lo mismo para vehículos o motos. */
    @Query("SELECT new com.app.usochicamochabackend.order.application.service.FilaOrden(o.id, o.consecutive, o.description, "
            + "o.status, o.date, v.placa, ma.descripcion, t.nombreTipo) "
            + "FROM OrderEntity o JOIN o.vehicleInspection vi LEFT JOIN vi.vehiculo v LEFT JOIN v.marca ma LEFT JOIN v.tipoVehiculo t "
            + "WHERE (CASE WHEN LOWER(COALESCE(t.nombreTipo, '')) = 'motocicleta' THEN TRUE ELSE FALSE END) = :motos ORDER BY o.id DESC")
    List<FilaOrden> filasDeVehiculos(@Param("motos") boolean motos);

    /** De motos o de los demás vehículos (incluye los que no tienen tipo). */
    @Query("SELECT o FROM OrderEntity o JOIN o.vehicleInspection vi LEFT JOIN vi.vehiculo v LEFT JOIN v.tipoVehiculo t WHERE "
            + "(CASE WHEN LOWER(COALESCE(t.nombreTipo, '')) = 'motocicleta' THEN TRUE ELSE FALSE END) = :motos AND " + EJECUTADA)
    Page<OrderEntity> deVehiculos(@Param("motos") boolean motos, @Param("ejecutada") boolean ejecutada, Pageable pageable);
}
