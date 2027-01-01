package com.app.usochicamochabackend.fuel.infrastructure.repository;

import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelPurchaseEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.*;

/** Lo eliminado (status = false) no puede sumar en el gasto, el rendimiento ni las alertas. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TanqueosEliminadosTest {

    private static final Timestamp INICIO = Timestamp.valueOf("2026-12-01 00:00:00");
    private static final Timestamp FIN = Timestamp.valueOf("2026-12-31 23:59:59");

    @Autowired private RefuelingRecordsRepository tanqueos;
    @Autowired private FuelPurchaseRepository compras;

    private void tanqueo(int dia, String total, boolean vigente) {
        tanqueos.save(RefuelingRecordsEntity.builder().machineId(77L).lugar("BOMBA").areaCosto("DISTRITO").fuelTypeId(1L)
                .cantidadGalones(BigDecimal.TEN).horometroKm(BigDecimal.valueOf(100 + dia)).esFull(true)
                .precioUnitario(new BigDecimal(total).divide(BigDecimal.TEN)).descuento(BigDecimal.ONE)
                .totalIngresado(new BigDecimal(total)).totalCalculado(new BigDecimal(total)).discrepanciaValor(true)
                .urlFactura("x").responsableId(1L).fechaRegistro(Timestamp.valueOf("2026-12-%02d 08:00:00".formatted(dia)))
                .status(vigente).build());
    }

    private static void vale(String esperado, BigDecimal valor) {
        assertEquals(0, new BigDecimal(esperado).compareTo(valor), () -> "era " + valor);
    }

    @Test
    void losTanqueosEliminadosNoCuentan() {
        tanqueo(1, "1000", true);
        tanqueo(2, "9000", false);
        tanqueo(3, "2000", true);

        vale("3000", tanqueos.sumTotalCalculadoBombaBetween(INICIO, FIN));
        vale("2", tanqueos.sumDescuentoBombaBetween(INICIO, FIN));
        vale("20", (BigDecimal) tanqueos.sumCantidadPorTipoBetween(INICIO, FIN).get(0)[1]);
        vale("3000", (BigDecimal) tanqueos.sumTotalCalculadoBombaPorTipoBetween(INICIO, FIN).get(0)[1]);
        vale("20", (BigDecimal) tanqueos.sumCantidadBombaPorTipoBetween(INICIO, FIN).get(0)[1]);
        vale("150", tanqueos.avgPrecioUnitarioBombaRecienteByFuelType(1L, INICIO, FIN, null));
        // El del día 3 no cuenta para un tanqueo del día 2.
        vale("100", tanqueos.avgPrecioUnitarioBombaRecienteByFuelType(1L, INICIO, Timestamp.valueOf("2026-12-02 08:00:00"), null));
        vale("20", (BigDecimal) tanqueos.sumCantidadBombaConCostoPorTipoBetween(INICIO, FIN).get(0)[1]);
        assertEquals(2, tanqueos.countByDiscrepanciaValorTrueAndFechaRegistroBetween(INICIO, FIN));
        assertEquals(2, tanqueos.findByFechaRegistroBetween(INICIO, FIN).size());
        assertEquals(2, tanqueos.findByAreaCostoAndFechaRegistroBetween("DISTRITO", INICIO, FIN).size());
        assertEquals(2, tanqueos.findByMachineIdIsNotNullAndFechaRegistroBetween(INICIO, FIN).size());
        assertEquals(2, tanqueos.findByMachineIdOrderByFechaRegistroAsc(77L).size());
        vale("101", tanqueos.findAnteriorPorMachineId(77L, Timestamp.valueOf("2026-12-03 08:00:00"))
                .orElseThrow().getHorometroKm());
    }

    @Test
    void lasComprasEliminadasNoCuentan() {
        for (boolean vigente : new boolean[]{true, false}) {
            compras.save(FuelPurchaseEntity.builder().areaCosto("DISTRITO").fuelTypeId(1L).cantidad(BigDecimal.TEN)
                    .precioUnitario(BigDecimal.TEN).descuento(BigDecimal.ONE).totalIngresado(new BigDecimal("99"))
                    .totalCalculado(new BigDecimal("99")).discrepanciaValor(true).urlFactura("x").responsableId(1L)
                    .fechaCompra(Timestamp.valueOf("2026-12-10 08:00:00")).status(vigente).build());
        }
        vale("99", compras.sumTotalCalculadoBetween(INICIO, FIN));
        vale("1", compras.sumDescuentoBetween(INICIO, FIN));
        vale("10", compras.sumCantidadBetween(INICIO, FIN));
        vale("10", (BigDecimal) compras.sumCantidadPorAreaYTipoBetween(INICIO, FIN).get(0)[2]);
        assertEquals(1, compras.findByFechaCompraBetweenOrderByFechaCompraDesc(INICIO, FIN).size());
        assertEquals(1, compras.countByDiscrepanciaValorTrueAndFechaCompraBetween(INICIO, FIN));
    }
}
