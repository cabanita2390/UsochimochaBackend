package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.MedidaValorResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionMedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * El único texto de lo medido en un elemento (D13, D27), igual en el historial de ediciones, la hoja de vida, el
 * Excel y el F18: «Pata coja Sí; Desalineación horizontal 0.12 mm». Con grupo, cada grupo con su título:
 * «Antes de alinear: Horizontal 0.42 mm; Vertical 0.10 mm · Después de alinear: Horizontal 0.03 mm».
 */
public final class FormatoMedidas {

    /** Entre grupos. Dentro de un grupo las medidas van separadas por «; ». */
    static final String ENTRE_GRUPOS = " · ";

    private FormatoMedidas() {
    }

    /** Una medida tomada, ya en el orden en que se muestra. {@code grupo} null = sin grupo. */
    public record Valor(String grupo, String nombre, String unidad, String valor, String fueraDeRango) {
        /** Dentro del rango (o sin rango). */
        public Valor(String grupo, String nombre, String unidad, String valor) {
            this(grupo, nombre, unidad, valor, null);
        }
    }

    /** El texto de esas medidas; null si no hay ninguna. */
    public static String texto(List<Valor> valores) {
        if (valores == null || valores.isEmpty()) {
            return null;
        }
        // Los grupos salen en el orden de su primera medida; dentro de cada uno, en el orden dado.
        Map<String, List<Valor>> porGrupo = new LinkedHashMap<>();
        for (Valor v : valores) {
            porGrupo.computeIfAbsent(v.grupo() == null ? "" : v.grupo(), k -> new ArrayList<>()).add(v);
        }
        return porGrupo.entrySet().stream()
                .map(g -> (g.getKey().isEmpty() ? "" : g.getKey() + ": ")
                        + g.getValue().stream().map(FormatoMedidas::una).collect(Collectors.joining("; ")))
                .collect(Collectors.joining(ENTRE_GRUPOS));
    }

    /** Lo medido y guardado en un elemento de una visita, en el orden de la medida. */
    public static String deGuardadas(Collection<EjecucionMedidaEntity> medidas) {
        return texto(ordenadas(medidas).stream()
                .map(m -> new Valor(m.getGrupo(), m.getNombre(), m.getUnidad(), m.getValor(), avisoRango(m.getMedida(), m.getValor())))
                .toList());
    }

    /** Lo medido antes de guardar (medida del catálogo + valor normalizado), en el orden de la medida. */
    public static String deCatalogo(List<Map.Entry<MedidaEntity, String>> medidas) {
        return medidas == null ? null : texto(medidas.stream()
                .sorted(Comparator.comparing((Map.Entry<MedidaEntity, String> x) -> orden(x.getKey()))
                        .thenComparing(x -> x.getKey().getId()))
                .map(x -> new Valor(x.getKey().getGrupo(), x.getKey().getNombre(), x.getKey().getUnidad(), x.getValue(),
                        avisoRango(x.getKey(), x.getValue())))
                .toList());
    }

    /** Lo medido como lo devuelve la API (ya ordenado), para el Excel. */
    public static String deRespuesta(List<MedidaValorResponse> medidas) {
        return medidas == null ? null : texto(medidas.stream()
                .map(m -> new Valor(m.grupo(), m.nombre(), m.unidad(), m.valor(),
                        Boolean.TRUE.equals(m.fueraDeRango()) ? m.rango() : null))
                .toList());
    }

    /** En el orden de la medida (y por id si empatan): el mismo en la API, la hoja de vida y el Excel. */
    public static List<EjecucionMedidaEntity> ordenadas(Collection<EjecucionMedidaEntity> medidas) {
        return medidas == null ? List.of() : medidas.stream()
                .sorted(Comparator.comparing((EjecucionMedidaEntity x) -> orden(x.getMedida()))
                        .thenComparing(x -> x.getMedida().getId()))
                .toList();
    }

    /** «SI» / «NO» guardados se leen «Sí» / «No»; lo demás tal cual. */
    public static String valorLegible(String valor) {
        return CatalogoMedidas.SI.equals(valor) ? "Sí" : CatalogoMedidas.NO.equals(valor) ? "No" : valor;
    }

    private static String una(Valor v) {
        return v.nombre() + " " + valorLegible(v.valor()) + (v.unidad() != null ? " " + v.unidad() : "")
                + (v.fueraDeRango() != null ? " (fuera de rango: " + v.fueraDeRango() + ")" : "");
    }

    /** El rango que incumple el valor («-0.05 a 0.05 mm»); null si está dentro o la medida no tiene rango. */
    static String avisoRango(MedidaEntity m, String valor) {
        return CatalogoMedidas.fueraDeRango(m, valor) ? CatalogoMedidas.rango(m) : null;
    }

    private static int orden(MedidaEntity m) {
        return Objects.requireNonNullElse(m.getOrden(), 0);
    }
}
