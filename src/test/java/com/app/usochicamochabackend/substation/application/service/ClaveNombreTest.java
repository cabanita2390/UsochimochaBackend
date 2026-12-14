package com.app.usochicamochabackend.substation.application.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ClaveNombreTest {

    @Test
    void ignoraMayusculasTildesYEspaciosDeMas() {
        assertEquals("papuas", ClaveNombre.de("Papúas"));
        assertEquals(ClaveNombre.de("Papúas"), ClaveNombre.de("  PAPUAS "));
        assertEquals(ClaveNombre.de("Motor 1"), ClaveNombre.de("Motor\t 1"));
        assertEquals("cana", ClaveNombre.de("Caña"));
        assertNull(ClaveNombre.de(null));
    }

    @Test
    void laClaveDeNombreConservaLosSeparadores() {
        assertNotEquals(ClaveNombre.de("6311-ZZ"), ClaveNombre.de("6311 ZZ"));
    }

    @Test
    void laClaveDeReferenciaIgnoraGuionesEspaciosYPuntos() {
        assertEquals("6311zz", ClaveNombre.sinSeparadores("6311-ZZ"));
        assertEquals(ClaveNombre.sinSeparadores("6311-ZZ"), ClaveNombre.sinSeparadores("6311 zz"));
        assertEquals(ClaveNombre.sinSeparadores("6311-ZZ"), ClaveNombre.sinSeparadores("6311.ZZ"));
        assertEquals("nu2215ecp", ClaveNombre.sinSeparadores("NU 2215 ECP"));
        assertNull(ClaveNombre.sinSeparadores(null));
    }
}
