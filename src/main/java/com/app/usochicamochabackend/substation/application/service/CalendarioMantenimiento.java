package com.app.usochicamochabackend.substation.application.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Única fuente de "hoy", "mes actual" y "mes cerrado" del módulo, siempre en hora de Colombia
 * y calculada en el servidor (nunca con la fecha del navegador ni del teléfono).
 * Mes cerrado = mes anterior al actual del año en curso; los años pasados están cerrados
 * completos y los futuros, abiertos completos.
 */
@Component
public class CalendarioMantenimiento {

    public static final ZoneId ZONA = ZoneId.of("America/Bogota");

    private final Clock reloj;

    public CalendarioMantenimiento() {
        this(Clock.system(ZONA));
    }

    /** Para tests: un reloj fijo. */
    public CalendarioMantenimiento(Clock reloj) {
        this.reloj = reloj;
    }

    public LocalDate hoy() {
        return LocalDate.now(reloj.withZone(ZONA));
    }

    public LocalDateTime ahora() {
        return LocalDateTime.now(reloj.withZone(ZONA));
    }

    public int anioActual() {
        return hoy().getYear();
    }

    /** 1..12 */
    public int mesActual() {
        return hoy().getMonthValue();
    }

    /** Se programa el año actual y el siguiente (en 2027: 2027 y 2028), nunca uno pasado. */
    public boolean esAnioProgramable(int anio) {
        int actual = anioActual();
        return anio == actual || anio == actual + 1;
    }

    /** {@code mes} null = cita sin mes (V62): su plazo es el 31/12, así que se cierra con el año. */
    public boolean mesCerrado(int anio, Integer mes) {
        int actual = anioActual();
        return anio < actual || (anio == actual && mes != null && mes < mesActual());
    }

    /** Último día para hacer la cita: el fin de su mes, o el 31/12 si no tiene mes (V62). */
    public static LocalDate plazo(int anio, Integer mes) {
        return mes == null ? LocalDate.of(anio, 12, 31) : java.time.YearMonth.of(anio, mes).atEndOfMonth();
    }
}
