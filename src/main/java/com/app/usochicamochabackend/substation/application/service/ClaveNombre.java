package com.app.usochicamochabackend.substation.application.service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * La clave con que se comparan los nombres del catálogo, la misma en Java y en la base
 * ({@code mant_clave_nombre}, V53): sin espacios de más, sin mayúsculas y sin tildes. «Papúas», « papuas » y
 * «PAPUAS» son la misma estación; «Motor  1» y «Motor 1», el mismo equipo.
 */
public final class ClaveNombre {

    private static final Locale ES = Locale.forLanguageTag("es-CO");

    private ClaveNombre() {
    }

    /** Clave de un nombre: recortado, espacios juntados, sin tildes ni mayúsculas. null → null. */
    public static String de(String nombre) {
        if (nombre == null) {
            return null;
        }
        return Normalizer.normalize(nombre.strip().replaceAll("\\s+", " "), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(ES);
    }

    /**
     * Clave de una referencia (D26): además sin separadores. «6311-ZZ», «6311 zz» y «6311ZZ» son el mismo rodamiento.
     * Igual a {@code mant_clave_referencia} en la base.
     */
    public static String sinSeparadores(String referencia) {
        String clave = de(referencia);
        return clave == null ? null : clave.replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
