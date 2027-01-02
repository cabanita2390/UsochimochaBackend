package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cómo se valida y normaliza lo que se mide en una visita (D13). */
class CatalogoMedidasTest {

    private static final MedidaEntity ANILLOS = MedidaEntity.builder().nombre("Anillos instalados").tipo(MedidaEntity.NUMERO)
            .minimo(BigDecimal.ONE).maximo(new BigDecimal("20")).entero(true).build();
    private static final MedidaEntity LONGITUD = MedidaEntity.builder().nombre("Longitud instalada").tipo(MedidaEntity.NUMERO)
            .unidad("cm").minimo(BigDecimal.ZERO).maximo(new BigDecimal("500")).build();
    private static final MedidaEntity PATA_COJA = MedidaEntity.builder().nombre("Pata coja").tipo(MedidaEntity.SI_NO).build();
    private static final MedidaEntity RESULTADO = MedidaEntity.builder().nombre("Resultado").tipo(MedidaEntity.OPCION)
            .opciones("Dentro de tolerancia|Aceptable con observación|Fuera de tolerancia").build();

    @Test
    void losNumerosAceptanComaYQuedanSinCerosDeMas() {
        assertEquals("28", CatalogoMedidas.normalizar(LONGITUD, " 28,0 "));
        assertEquals("111.5", CatalogoMedidas.normalizar(LONGITUD, "111.50"));
        assertEquals("3", CatalogoMedidas.normalizar(ANILLOS, "3.0"), "3,0 es un entero");
    }

    @Test
    void unNumeroConDecimalesDondeVaEnteroOConTextoNoSeAcepta() {
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(ANILLOS, "2.5"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(LONGITUD, "28 cm"));
    }

    @Test
    void unNumeroFueraDeRangoSeGuardaYSoloAvisa() {
        assertEquals("600", CatalogoMedidas.normalizar(LONGITUD, "600"), "el rango avisa, no bloquea");
        assertTrue(CatalogoMedidas.fueraDeRango(LONGITUD, "600"));
        assertTrue(CatalogoMedidas.fueraDeRango(LONGITUD, "-1"));
        assertFalse(CatalogoMedidas.fueraDeRango(LONGITUD, "500"));
        assertFalse(CatalogoMedidas.fueraDeRango(PATA_COJA, "SI"), "solo los números tienen rango");
        assertEquals("0 a 500 cm", CatalogoMedidas.rango(LONGITUD));
        assertEquals("1 a 20", CatalogoMedidas.rango(ANILLOS));
        assertNull(CatalogoMedidas.rango(PATA_COJA));
        assertEquals("Longitud instalada 600 cm (fuera de rango: 0 a 500 cm)",
                FormatoMedidas.texto(java.util.List.of(new FormatoMedidas.Valor(null, "Longitud instalada", "cm", "600",
                        FormatoMedidas.avisoRango(LONGITUD, "600")))));
    }

    @Test
    void siNoYOpcionesSeComparanSinMayusculasNiTildes() {
        assertEquals(CatalogoMedidas.SI, CatalogoMedidas.normalizar(PATA_COJA, "Sí"));
        assertEquals(CatalogoMedidas.NO, CatalogoMedidas.normalizar(PATA_COJA, "no"));
        assertEquals("Aceptable con observación", CatalogoMedidas.normalizar(RESULTADO, "ACEPTABLE CON OBSERVACION"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(RESULTADO, "Detro de tolerancia"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(PATA_COJA, "quizá"));
    }

    @Test
    void vacioEsQueNoSeMidio() {
        assertNull(CatalogoMedidas.normalizar(LONGITUD, "  "));
        assertNull(CatalogoMedidas.normalizar(RESULTADO, null));
    }

    @Test
    void unNumeroGiganteODiminutoNoSeAceptaYNoTumbaElServidor() {
        // Revisión 2026-12-22: «1E+999999999» escrito sin notación científica son mil millones de caracteres.
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(LONGITUD, "1E+999999999"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(LONGITUD, "1E-999999999"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(LONGITUD, "1234567890123"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoMedidas.normalizar(LONGITUD, "0.1234567"));
        assertEquals("123456789012", CatalogoMedidas.normalizar(LONGITUD, "123456789012"));
        assertEquals("100000", CatalogoMedidas.normalizar(LONGITUD, "1E+5"));
        assertEquals("0.000001", CatalogoMedidas.normalizar(LONGITUD, "0,000001"));
        assertEquals("0", CatalogoMedidas.normalizar(LONGITUD, "0E+999999999"));
        assertTrue(CatalogoMedidas.texto(new BigDecimal("1E+999999999")).length() <= 120, "se escribe corto");
    }
}
