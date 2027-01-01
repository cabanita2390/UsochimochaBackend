package com.app.usochicamochabackend.fuel.infrastructure.repository;

import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelMonthlyDiscountEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DescuentoRepartidoPorMesTest {

    @Autowired private FuelMonthlyDiscountRepository descuentos;

    private void descuento(String desde, String hasta, String monto, boolean vigente) {
        descuentos.save(FuelMonthlyDiscountEntity.builder().fechaInicio(LocalDate.parse(desde)).fechaFin(LocalDate.parse(hasta))
                .monto(new BigDecimal(monto)).responsableId(1L).fechaRegistro(Timestamp.valueOf("2026-12-01 08:00:00"))
                .status(vigente).build());
    }

    private void vale(String esperado, String desde, String hasta) {
        BigDecimal valor = descuentos.sumMontoSolapado(LocalDate.parse(desde), LocalDate.parse(hasta));
        assertEquals(0, new BigDecimal(esperado).compareTo(valor), () -> "era " + valor);
    }

    @Test
    void elQueCruzaDeMesSeRepartePorDias() {
        descuento("2036-07-16", "2036-08-15", "310000", true); // 16 días de julio y 15 de agosto
        vale("160000", "2036-07-01", "2036-07-31");
        vale("150000", "2036-08-01", "2036-08-31");
        vale("310000", "2036-07-01", "2036-08-31");
        vale("0", "2036-09-01", "2036-09-30");
        // Mes en curso: cuenta la parte del mes completa, no solo los días que van.
        vale("160000", "2036-07-01", "2036-07-20");
    }

    @Test
    void elDeUnSoloMesSigueContandoCompleto_YElEliminadoNoCuenta() {
        descuento("2036-07-01", "2036-07-31", "300000", true);
        descuento("2036-07-01", "2036-08-31", "999", false);
        vale("300000", "2036-07-01", "2036-07-31");
        vale("300000", "2036-07-01", "2036-07-10");
        vale("0", "2036-08-01", "2036-08-31");
    }

    @Test
    void lasPartesSumanElMontoExacto_AunqueNoSeaDivisible() {
        descuento("2036-01-31", "2036-04-01", "100000", true); // 1 + 29 + 31 + 1 = 62 días
        BigDecimal suma = BigDecimal.ZERO;
        for (int mes = 1; mes <= 4; mes++) {
            LocalDate inicio = LocalDate.of(2036, mes, 1);
            suma = suma.add(descuentos.sumMontoSolapado(inicio, inicio.plusMonths(1).minusDays(1)));
        }
        assertEquals(0, new BigDecimal("100000").compareTo(suma));
    }
}
