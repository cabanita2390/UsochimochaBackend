package com.app.usochicamochabackend.fuel.infrastructure.repository;

import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Timestamp;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Un tanqueo eliminado (status = false) no cuenta en ningún total, rendimiento, promedio ni alerta:
 * toda consulta nueva de aquí debe filtrar {@code r.status = true}.
 */
public interface RefuelingRecordsRepository extends JpaRepository<RefuelingRecordsEntity, Long> {
    Page<RefuelingRecordsEntity> findByStatus(Boolean status, Pageable pageable);

    Optional<RefuelingRecordsEntity> findByIdAndStatus(Long id, Boolean status);

    @Query("SELECT COALESCE(SUM(r.totalCalculado), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'BOMBA' AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true")
    BigDecimal sumTotalCalculadoBombaBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Descuento aplicado en tanqueos de BOMBA — totalCalculado ya lo resta (ver
    // RefuelingRecordService), así que esto sirve para reconstruir el bruto (neto +
    // descuento) y para que "ahorro" del dashboard no ignore los descuentos de bomba.
    @Query("SELECT COALESCE(SUM(r.descuento), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'BOMBA' AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true")
    BigDecimal sumDescuentoBombaBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r.fuelTypeId, COALESCE(SUM(r.cantidadGalones), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true GROUP BY r.fuelTypeId")
    List<Object[]> sumCantidadPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r.fuelTypeId, COALESCE(SUM(r.totalCalculado), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'BOMBA' AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true GROUP BY r.fuelTypeId")
    List<Object[]> sumTotalCalculadoBombaPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Cantidad SOLO de bomba por tipo — separada de sumCantidadPorTipoBetween (que
    // mezcla bomba+almacén) para poder calcular un precio/unidad real (gasto bomba
    // ÷ cantidad bomba) sin diluirlo con galones de almacén, que no tienen costo.
    @Query("SELECT r.fuelTypeId, COALESCE(SUM(r.cantidadGalones), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'BOMBA' AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true GROUP BY r.fuelTypeId")
    List<Object[]> sumCantidadBombaPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Solo la cantidad que tiene costo: la del precio por unidad del tablero.
    @Query("SELECT r.fuelTypeId, COALESCE(SUM(r.cantidadGalones), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'BOMBA' AND r.totalCalculado IS NOT NULL AND r.fechaRegistro BETWEEN :inicio AND :fin "
            + "AND r.status = true GROUP BY r.fuelTypeId")
    List<Object[]> sumCantidadBombaConCostoPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Las salidas de la conciliación de almacén (Task 11) deben separarse por área de costo,
    // mismo motivo que sumCantidadPorAreaYTipoBetween en FuelPurchaseRepository.
    @Query("SELECT r.areaCosto, r.fuelTypeId, COALESCE(SUM(r.cantidadGalones), 0) FROM RefuelingRecordsEntity r "
            + "WHERE r.lugar = 'ALMACEN' AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true GROUP BY r.areaCosto, r.fuelTypeId")
    List<Object[]> sumCantidadAlmacenPorAreaYTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.vehicleId = :vehicleId "
            + "AND r.status = true AND r.fechaRegistro < :antesDe ORDER BY r.fechaRegistro DESC LIMIT 1")
    Optional<RefuelingRecordsEntity> findAnteriorPorVehicleId(@Param("vehicleId") Integer vehicleId, @Param("antesDe") Timestamp antesDe);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.machineId = :machineId "
            + "AND r.status = true AND r.fechaRegistro < :antesDe ORDER BY r.fechaRegistro DESC LIMIT 1")
    Optional<RefuelingRecordsEntity> findAnteriorPorMachineId(@Param("machineId") Long machineId, @Param("antesDe") Timestamp antesDe);

    // Último tanqueo que sí trae lectura (0 = sin lectura): horómetro o kilometraje vigente del activo.
    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.vehicleId = :vehicleId AND r.status = true "
            + "AND r.horometroKm > 0 ORDER BY r.fechaRegistro DESC, r.id DESC LIMIT 1")
    Optional<RefuelingRecordsEntity> findUltimoConLecturaPorVehicleId(@Param("vehicleId") Integer vehicleId);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.machineId = :machineId AND r.status = true "
            + "AND r.horometroKm > 0 ORDER BY r.fechaRegistro DESC, r.id DESC LIMIT 1")
    Optional<RefuelingRecordsEntity> findUltimoConLecturaPorMachineId(@Param("machineId") Long machineId);

    // Historial cronológico completo de un activo (no acotado por rango de fechas) —
    // usado por FuelPerformanceService para "aprender" la tolerancia de alerta a
    // partir del propio historial del activo, en vez de un % fijo igual para todos.
    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.vehicleId = :vehicleId ORDER BY r.fechaRegistro, r.id")
    List<RefuelingRecordsEntity> findByVehicleIdOrderByFechaRegistroAsc(@Param("vehicleId") Integer vehicleId);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.machineId = :machineId ORDER BY r.fechaRegistro, r.id")
    List<RefuelingRecordsEntity> findByMachineIdOrderByFechaRegistroAsc(@Param("machineId") Long machineId);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.areaCosto = :areaCosto AND r.fechaRegistro BETWEEN :inicio AND :fin")
    List<RefuelingRecordsEntity> findByAreaCostoAndFechaRegistroBetween(@Param("areaCosto") String areaCosto,
            @Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.machineId IS NOT NULL AND r.fechaRegistro BETWEEN :inicio AND :fin")
    List<RefuelingRecordsEntity> findByMachineIdIsNotNullAndFechaRegistroBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.vehicleId IS NOT NULL AND r.fechaRegistro BETWEEN :inicio AND :fin")
    List<RefuelingRecordsEntity> findByVehicleIdIsNotNullAndFechaRegistroBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.status = true AND r.fechaRegistro BETWEEN :inicio AND :fin")
    List<RefuelingRecordsEntity> findByFechaRegistroBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Para el export mensual de Rendimiento (FuelMonthlyPerformanceExcelExportService):
    // sin los eliminados, como todas las demás consultas de aquí.
    List<RefuelingRecordsEntity> findByFechaRegistroBetweenAndStatusTrue(Timestamp inicio, Timestamp fin);

    // @Query explícito (en vez de derivado) para filtrar status=true sin cambiar la
    // firma del método: el reporte de Tanqueo y Distribución (RefuelingReportService)
    // alimenta la grilla editable de FuelHistory/TanqueoDistribucion, y sin este
    // filtro mostraba tanqueos ya eliminados (soft-delete) — al intentar eliminarlos
    // de nuevo, eliminar() (que sí exige status=true) respondía 404.
    @Query("SELECT r FROM RefuelingRecordsEntity r WHERE r.lugar = :lugar "
            + "AND r.fechaRegistro BETWEEN :inicio AND :fin AND r.status = true")
    List<RefuelingRecordsEntity> findByLugarAndFechaRegistroBetween(@Param("lugar") String lugar,
            @Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT COUNT(r) FROM RefuelingRecordsEntity r WHERE r.status = true AND r.discrepanciaValor = true AND r.fechaRegistro BETWEEN :inicio AND :fin")
    long countByDiscrepanciaValorTrueAndFechaRegistroBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Tipos de combustible con al menos un tanqueo alguna vez — ver nota en
    // FuelPurchaseRepository.findDistinctFuelTypeIds().
    @Query("SELECT DISTINCT r.fuelTypeId FROM RefuelingRecordsEntity r")
    List<Long> findDistinctFuelTypeIds();

    // Precio promedio reciente del mismo combustible en BOMBA — línea base para
    // FuelPriceAnomalyService. excludeId excluye el propio registro al editar (si no,
    // un precio ya guardado se compara contra un promedio que lo incluye a él mismo).
    @Query("SELECT AVG(r.precioUnitario) FROM RefuelingRecordsEntity r WHERE r.lugar = 'BOMBA' AND r.status = true "
            + "AND r.fuelTypeId = :fuelTypeId AND r.fechaRegistro BETWEEN :desde AND :hasta AND r.precioUnitario IS NOT NULL "
            + "AND (:excludeId IS NULL OR r.id <> :excludeId)")
    BigDecimal avgPrecioUnitarioBombaRecienteByFuelType(@Param("fuelTypeId") Long fuelTypeId,
            @Param("desde") Timestamp desde, @Param("hasta") Timestamp hasta, @Param("excludeId") Long excludeId);
}
