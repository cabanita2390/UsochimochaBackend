package com.app.usochicamochabackend.update.application.service;

/** UUID que manda el móvil con cada cambio de aceite pendiente, para no duplicarlo al reintentar. */
public final class ReintentoMovil {

    private ReintentoMovil() {
    }

    /** Limpio; null si no viene o no cabe en la columna (se registra como antes, sin protección). */
    public static String uuidCliente(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.length() <= 36 ? limpio : null;
    }
}
