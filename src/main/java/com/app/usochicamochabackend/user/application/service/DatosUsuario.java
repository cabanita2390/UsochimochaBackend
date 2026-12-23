package com.app.usochicamochabackend.user.application.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reglas de los datos de un usuario. Antes se aceptaba cualquier rol escrito a mano (un usuario
 * con rol "SUPERADMIN" iniciaba sesión y entraba a lo que pedía solo "estar autenticado"), una
 * contraseña de un carácter y un correo sin @. Lanza IllegalArgumentException → 400 con el mensaje.
 */
final class DatosUsuario {

    static final Set<String> ROLES = Set.of("ADMIN", "SUPERVISOR_OPERATIVO", "OPERARIO");
    static final int LARGO_MINIMO_CONTRASENA = 8;
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private DatosUsuario() {
    }

    static String nombreDeUsuario(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("El nombre de usuario es obligatorio.");
        }
        return username.trim();
    }

    /** El rol guardado, en mayúsculas y sin espacios. */
    static String rol(String rol) {
        String normalizado = rol == null ? "" : rol.trim().toUpperCase(Locale.ROOT);
        if (!ROLES.contains(normalizado)) {
            throw new IllegalArgumentException(
                    "El rol debe ser ADMIN, SUPERVISOR_OPERATIVO u OPERARIO.");
        }
        return normalizado;
    }

    static String correo(String correo) {
        if (correo == null || correo.isBlank()) {
            throw new IllegalArgumentException("El correo es obligatorio.");
        }
        String limpio = correo.trim();
        if (!CORREO.matcher(limpio).matches()) {
            throw new IllegalArgumentException("El correo '" + limpio + "' no es válido.");
        }
        return limpio;
    }

    static String contrasena(String contrasena) {
        if (contrasena == null || contrasena.length() < LARGO_MINIMO_CONTRASENA) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener al menos " + LARGO_MINIMO_CONTRASENA + " caracteres.");
        }
        return contrasena;
    }
}
