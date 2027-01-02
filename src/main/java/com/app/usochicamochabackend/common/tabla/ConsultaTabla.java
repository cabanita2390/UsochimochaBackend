package com.app.usochicamochabackend.common.tabla;

import com.app.usochicamochabackend.common.text.ClaveNombre;

import java.util.List;

/**
 * Lo que se pidió en la tabla de una lista paginada: qué buscar y por cuál columna ordenar. Se resuelve en el servidor
 * porque el navegador solo tiene la página visible.
 *
 * @param buscar texto del cuadro «Filtrar»; sin él, todas las filas
 * @param orden  «columna,asc» o «columna,desc»; sin él, el orden de siempre (lo más reciente primero)
 */
public record ConsultaTabla(String buscar, String orden) {

    private static final int MAX_TEXTO = 200;

    public boolean vacia() {
        return palabras().isEmpty() && (orden == null || orden.isBlank());
    }

    public List<String> palabras() {
        return palabras(buscar);
    }

    /** Palabras de la búsqueda, sin tildes ni mayúsculas: la fila debe tenerlas todas, en cualquier columna. */
    public static List<String> palabras(String buscar) {
        if (buscar == null || buscar.isBlank()) {
            return List.of();
        }
        String texto = buscar.strip();
        return List.of(ClaveNombre.de(texto.substring(0, Math.min(texto.length(), MAX_TEXTO))).split(" "));
    }
}
