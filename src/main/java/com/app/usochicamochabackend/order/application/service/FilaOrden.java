package com.app.usochicamochabackend.order.application.service;

import com.app.usochicamochabackend.common.tabla.TablaEnMemoria;
import com.app.usochicamochabackend.common.tabla.TablaEnMemoria.Columna;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lo que muestra la lista de órdenes de flota de cada orden, para buscar y ordenar en todas las páginas. Las columnas son
 * las de la web ({@code config/table-definitions/work-orders.js}): si allá cambia una, aquí también.
 *
 * @param activo1 máquina: nombre, modelo y número interno; vehículo: placa, marca y tipo
 */
public record FilaOrden(Long id, String consecutivo, String descripcion, String status, LocalDateTime fecha,
                        String activo1, String activo2, String activo3) {

    private static final Pattern RAYA = Pattern.compile("\\s+[—–]\\s+");

    static final TablaEnMemoria<FilaOrden> TABLA = new TablaEnMemoria<>(List.of(
            new Columna<>("consecutive", FilaOrden::consecutivo),
            new Columna<>("activo", FilaOrden::activo),
            new Columna<>("sector", f -> f.parte(1)),
            new Columna<>("condicion", f -> f.parte(2)),
            new Columna<>("detalle", f -> f.parte(3)),
            new Columna<>("asignado_a", f -> f.parte(4)),
            new Columna<>("status", FilaOrden::estado),
            new Columna<>("fecha", FilaOrden::fecha)));

    boolean ejecutada() {
        String s = status == null ? "" : status.toLowerCase(Locale.ROOT);
        return s.equals("completada") || s.equals("done");
    }

    private String activo() {
        return Stream.of(activo1, activo2, activo3).filter(Objects::nonNull).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" - "));
    }

    private String estado() {
        if (ejecutada()) {
            return "Completada";
        }
        String s = status == null ? "" : status.toLowerCase(Locale.ROOT);
        return s.isEmpty() || s.equals("pending") || s.equals("pendiente") ? "Por ejecutar" : status;
    }

    /** Origen|Área|Condición|Detalle|Asignado; un texto libre se parte por rayas, igual que en la web. */
    private String parte(int i) {
        String texto = descripcion == null ? "" : descripcion.strip();
        String[] partes = texto.split("\\|", -1);
        if (partes.length >= 5) {
            return valor(partes[i]);
        }
        if (i == 3) {
            return valor(texto);
        }
        String[] trozos = Stream.of(RAYA.split(texto)).filter(s -> !s.isBlank()).toArray(String[]::new);
        if (trozos.length < 2 || trozos.length <= (i == 4 ? 3 : i)) {
            return null;
        }
        return i == 4 ? valor(Stream.of(trozos).skip(3).collect(Collectors.joining(" — "))) : valor(trozos[i]);
    }

    private static String valor(String s) {
        String limpio = s.strip();
        return limpio.isEmpty() || limpio.equals("N/A") ? null : limpio;
    }
}
