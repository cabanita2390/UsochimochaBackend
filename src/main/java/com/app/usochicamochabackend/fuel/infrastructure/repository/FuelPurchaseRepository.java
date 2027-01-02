package com.app.usochicamochabackend.fuel.infrastructure.repository;

import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelPurchaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public interface FuelPurchaseRepository extends JpaRepository<FuelPurchaseEntity, Long> {

    @Query("SELECT COALESCE(SUM(f.totalCalculado), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true")
    BigDecimal sumTotalCalculadoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT COALESCE(SUM(f.descuento), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true")
    BigDecimal sumDescuentoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT f.fuelTypeId, COALESCE(SUM(f.cantidad), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true GROUP BY f.fuelTypeId")
    List<Object[]> sumCantidadPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT f.fuelTypeId, COALESCE(SUM(f.totalCalculado), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true GROUP BY f.fuelTypeId")
    List<Object[]> sumTotalCalculadoPorTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Las entradas de la conciliación de almacén (Task 11) deben separarse por área de costo:
    // los inventarios de DISTRITO y ASOCIACION son independientes desde Fase 0-1.
    @Query("SELECT f.areaCosto, f.fuelTypeId, COALESCE(SUM(f.cantidad), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true GROUP BY f.areaCosto, f.fuelTypeId")
    List<Object[]> sumCantidadPorAreaYTipoBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT f FROM FuelPurchaseEntity f WHERE f.status = true AND f.fechaCompra BETWEEN :inicio AND :fin ORDER BY f.fechaCompra DESC")
    List<FuelPurchaseEntity> findByFechaCompraBetweenOrderByFechaCompraDesc(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT COALESCE(SUM(f.cantidad), 0) FROM FuelPurchaseEntity f "
            + "WHERE f.fechaCompra BETWEEN :inicio AND :fin AND f.status = true")
    BigDecimal sumCantidadBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    @Query("SELECT COUNT(f) FROM FuelPurchaseEntity f WHERE f.status = true AND f.discrepanciaValor = true AND f.fechaCompra BETWEEN :inicio AND :fin")
    long countByDiscrepanciaValorTrueAndFechaCompraBetween(@Param("inicio") Timestamp inicio, @Param("fin") Timestamp fin);

    // Tipos de combustible con al menos una compra alguna vez (sin importar fecha) — usado
    // para no mostrar en Saldos/Conciliación tipos del catálogo que la organización nunca
    // ha manejado (fuel_inventory se siembra para los 4 tipos desde el inicio, los usen o no).
    @Query("SELECT DISTINCT f.fuelTypeId FROM FuelPurchaseEntity f")
    List<Long> findDistinctFuelTypeIds();
}
