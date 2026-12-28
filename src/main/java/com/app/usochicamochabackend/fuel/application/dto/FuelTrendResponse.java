package com.app.usochicamochabackend.fuel.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un punto mensual de la tendencia histórica del dashboard financiero. */
public record FuelTrendResponse(
    LocalDate mes,
    BigDecimal gastoBruto,
    BigDecimal gastoNeto,
    BigDecimal galonesTotal,
    // Aparte: el gas se mide en m³ y no se puede sumar con los galones.
    BigDecimal m3Total
) {}
