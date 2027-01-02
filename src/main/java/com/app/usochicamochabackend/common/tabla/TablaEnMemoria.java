package com.app.usochicamochabackend.common.tabla;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.exception.BadRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Busca y ordena una lista completa por lo que muestran sus columnas y devuelve la página pedida. Es para listas cuyas
 * columnas se calculan (la descripción de una orden trae varias) y no se pueden filtrar en la base.
 */
public final class TablaEnMemoria<T> {

    /** @param clave id de la columna en la web, sin el prefijo de su tabla */
    public record Columna<T>(String clave, Function<T, Comparable<?>> valor) {
    }

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");

    private final List<Columna<T>> columnas;

    public TablaEnMemoria(List<Columna<T>> columnas) {
        this.columnas = columnas;
    }

    /** @param filas en el orden de siempre, que también desempata */
    public Page<T> pagina(List<T> filas, ConsultaTabla consulta, Pageable pageable) {
        return cortar(aplicar(filas, consulta), pageable);
    }

    public List<T> aplicar(List<T> filas, ConsultaTabla consulta) {
        List<String> palabras = consulta.palabras();
        Comparator<T> orden = comparador(consulta.orden());
        return filas.stream()
                .filter(f -> palabras.isEmpty() || contiene(f, palabras))
                .sorted(orden)
                .toList();
    }

    /** La página pedida; una que ya no existe sale vacía. */
    public static <T> Page<T> cortar(List<T> filas, Pageable pageable) {
        if (pageable.isUnpaged()) {
            return new PageImpl<>(filas);
        }
        int desde = (int) Math.min(pageable.getOffset(), filas.size());
        int hasta = Math.min(desde + pageable.getPageSize(), filas.size());
        return new PageImpl<>(filas.subList(desde, hasta), pageable, filas.size());
    }

    private boolean contiene(T fila, List<String> palabras) {
        StringBuilder texto = new StringBuilder();
        columnas.forEach(c -> texto.append(texto(c.valor().apply(fila))).append('\n'));
        String clave = ClaveNombre.de(texto.toString());
        return palabras.stream().allMatch(clave::contains);
    }

    private static String texto(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof LocalDateTime fecha) {
            return FECHA.format(fecha);
        }
        if (valor instanceof LocalTime) {
            return ""; // ya va con la fecha
        }
        if (valor instanceof Number numero) {
            // Como se ve (12.345,5) y como se escribe (12345.5).
            NumberFormat formato = NumberFormat.getNumberInstance(COLOMBIA);
            formato.setMaximumFractionDigits(1);
            return formato.format(numero) + " " + numero;
        }
        return valor.toString();
    }

    private Comparator<T> comparador(String orden) {
        if (orden == null || orden.isBlank()) {
            return (a, b) -> 0;
        }
        String[] partes = orden.split(",", 2);
        Columna<T> columna = columnas.stream().filter(c -> c.clave().equals(partes[0].strip())).findFirst()
                .orElseThrow(() -> new BadRequestException("No se puede ordenar por " + partes[0] + "."));
        boolean descendente = partes.length > 1 && partes[1].strip().equalsIgnoreCase("desc");
        Comparator<Comparable<Object>> valores = Comparator.naturalOrder();
        // Lo que no tiene dato va siempre al final.
        return Comparator.comparing((T f) -> comparable(columna.valor().apply(f)),
                Comparator.nullsLast(descendente ? valores.reversed() : valores));
    }

    @SuppressWarnings("unchecked")
    private static Comparable<Object> comparable(Object valor) {
        if (valor instanceof String texto) {
            return texto.isBlank() ? null : (Comparable<Object>) (Comparable<?>) ClaveNombre.de(texto);
        }
        return (Comparable<Object>) valor;
    }
}
