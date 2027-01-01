package com.app.usochicamochabackend.fuel.infrastructure.repository;

import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelMonthlyDiscountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

public interface FuelMonthlyDiscountRepository extends JpaRepository<FuelMonthlyDiscountEntity, Long> {

    List<FuelMonthlyDiscountEntity> findByStatusTrueOrderByFechaInicioDesc();

    List<FuelMonthlyDiscountEntity> findByStatusTrueAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
            LocalDate fin, LocalDate inicio);

    /**
     * Lo descontado en el rango. Un descuento que cruza de mes se reparte entre sus meses según los días que
     * tiene en cada uno; la parte de un mes cuenta completa si alguno de sus días cae en el rango. La suma de
     * las partes es siempre el monto exacto.
     */
    default BigDecimal sumMontoSolapado(LocalDate inicio, LocalDate fin) {
        BigDecimal total = BigDecimal.ZERO;
        for (FuelMonthlyDiscountEntity d : findByStatusTrueAndFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(fin, inicio)) {
            LocalDate desde = d.getFechaInicio();
            while (!desde.isAfter(d.getFechaFin())) {
                LocalDate finDeMes = YearMonth.from(desde).atEndOfMonth();
                LocalDate hasta = finDeMes.isBefore(d.getFechaFin()) ? finDeMes : d.getFechaFin();
                if (!desde.isAfter(fin) && !hasta.isBefore(inicio)) {
                    total = total.add(acumulado(d, hasta)).subtract(acumulado(d, desde.minusDays(1)));
                }
                desde = hasta.plusDays(1);
            }
        }
        return total;
    }

    /** Parte del monto que corresponde a los días desde el inicio del descuento hasta {@code dia}. */
    private static BigDecimal acumulado(FuelMonthlyDiscountEntity d, LocalDate dia) {
        long dias = ChronoUnit.DAYS.between(d.getFechaInicio(), dia) + 1;
        long totalDias = ChronoUnit.DAYS.between(d.getFechaInicio(), d.getFechaFin()) + 1;
        return d.getMonto().multiply(BigDecimal.valueOf(dias)).divide(BigDecimal.valueOf(totalDias), 2, RoundingMode.HALF_UP);
    }
}
