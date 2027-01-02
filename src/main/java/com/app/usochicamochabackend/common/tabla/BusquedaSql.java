package com.app.usochicamochabackend.common.tabla;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Condiciones de búsqueda de texto para una Specification: sin tildes ni mayúsculas, en cualquier parte del texto. */
public final class BusquedaSql {

    private static final String CON_TILDE = "áéíóúüñÁÉÍÓÚÜÑ";
    private static final String SIN_TILDE = "aeiouunaeiouun";

    private BusquedaSql() {
    }

    /** @param palabra ya normalizada, de {@link ConsultaTabla#palabras(String)} */
    public static Predicate contiene(CriteriaBuilder cb, Expression<String> texto, String palabra) {
        Expression<String> clave = cb.lower(cb.function("translate", String.class, texto,
                cb.literal(CON_TILDE), cb.literal(SIN_TILDE)));
        String patron = palabra.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return cb.like(clave, "%" + patron + "%", '\\');
    }

    /** La fecha como se ve en la tabla: dd/mm/aaaa. */
    public static Predicate contieneFecha(CriteriaBuilder cb, Expression<LocalDate> fecha, String palabra) {
        return contiene(cb, cb.function("to_char", String.class, fecha, cb.literal("DD/MM/YYYY")), palabra);
    }

    /** Códigos cuya etiqueta en pantalla contiene la palabra («intervencion» → REQUIERE_INTERVENCION). */
    public static List<String> codigos(Map<String, String> etiquetas, String palabra) {
        return etiquetas.entrySet().stream()
                .filter(e -> ClaveNombre.de(e.getValue()).contains(palabra))
                .map(Map.Entry::getKey).toList();
    }
}
