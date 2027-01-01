package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.excel.ColumnaExcel;
import com.app.usochicamochabackend.common.excel.ColumnaExcel.Estado;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.common.excel.reporte.FiltroReporte;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.reporte.ReporteExcel;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ProgramacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El cronograma del año a Excel: una hoja como la grilla de la web (estación y actividad por mes) y otra con una cita
 * por fila, para filtrar. Sale lo publicado, que es lo que ven los técnicos; el borrador no.
 */
@Component
@RequiredArgsConstructor
public class ReporteCronograma implements ReporteExcel {

    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto",
            "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    private static final String EJECUTADA = "Ejecutada";
    private static final String NO_EJECUTADA = "No ejecutada";
    private static final String PENDIENTE = "Pendiente (mes actual)";
    private static final String PROGRAMADA = "Programada";

    private final ProgramacionRepository programacionRepository;
    private final EstacionRepository estacionRepository;
    private final ActividadRepository actividadRepository;
    private final CalendarioMantenimiento calendario;

    /** Una cita con lo que se escribe de ella. */
    record Cita(String estacion, String disciplina, String actividad, Integer mes, Integer semana, String estado,
            LocalDate ejecutadaEl) {

        Estado color() {
            return switch (estado) {
                case EJECUTADA -> Estado.OK;
                case NO_EJECUTADA -> Estado.MAL;
                case PENDIENTE -> Estado.ALERTA;
                default -> null;
            };
        }

        /** "✓ S2": cómo va y en qué semana. */
        String corto() {
            String signo = switch (estado) {
                case EJECUTADA -> "✓";
                case NO_EJECUTADA -> "✕";
                default -> "●";
            };
            return semana == null ? signo : signo + " S" + semana;
        }
    }

    /** Una estación con una actividad: sus citas por mes (clave 0 = sin mes). */
    record Fila(String estacion, String disciplina, String actividad, Map<Integer, Cita> porMes) {
    }

    @Override public String clave() { return "estaciones-cronograma"; }
    @Override public String titulo() { return "Cronograma"; }
    @Override public String modulo() { return ESTACIONES; }

    @Override
    public List<FiltroReporte> filtros() {
        return List.of(FiltroReporte.elegible("disciplina", "Disciplina", "DISCIPLINA"),
                FiltroReporte.elegible("anio", "Año", "ANIO"),
                FiltroReporte.elegible("estacionId", "Estación", "ESTACION"));
    }

    @Override
    public Periodo periodo(PeticionReporte p) {
        int anio = anio(p);
        return new Periodo(LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31));
    }

    @Override public String tituloLibro(PeticionReporte p) { return ESTACIONES + " · Cronograma " + anio(p); }

    @Override
    public String nombreArchivo(PeticionReporte p) {
        String disciplina = p.filtro("disciplina");
        return "estaciones_cronograma" + (disciplina == null ? "" : "_" + disciplina.toLowerCase());
    }

    private int anio(PeticionReporte p) {
        Integer anio = p.filtroEntero("anio");
        return anio != null ? anio : calendario.anioActual();
    }

    @Override
    public void llenar(LibroExcel libro, PeticionReporte p) {
        int anio = anio(p);
        String disciplina = p.filtro("disciplina");
        Long estacionId = p.filtroLong("estacionId");
        Map<Long, EstacionEntity> estaciones = estacionRepository.findAll().stream()
                .collect(Collectors.toMap(EstacionEntity::getId, Function.identity()));
        Map<Long, ActividadEntity> actividades = actividadRepository.findAll().stream()
                .collect(Collectors.toMap(ActividadEntity::getId, Function.identity()));

        List<Cita> citas = new ArrayList<>();
        String nombreDisciplina = null;
        for (Object[] f : programacionRepository.citasDelCronograma(anio)) {
            ActividadEntity actividad = actividades.get((Long) f[3]);
            if (!ProgramacionEntity.PUBLICADA.equals(f[5]) || disciplina != null && !disciplina.equals(f[4])
                    || estacionId != null && !estacionId.equals(f[2])) {
                continue;
            }
            String nombre = actividad.getDisciplina().getNombre() != null ? actividad.getDisciplina().getNombre() : (String) f[4];
            nombreDisciplina = nombre;
            Integer mes = f[1] == null ? null : ((Number) f[1]).intValue();
            citas.add(new Cita(estaciones.get((Long) f[2]).getNombre(), nombre, actividad.getNombre(), mes,
                    (Integer) f[9], estado(anio, mes, f[7] != null), (LocalDate) f[7]));
        }
        citas.sort(Comparator.comparing(Cita::estacion).thenComparing(Cita::disciplina).thenComparing(Cita::actividad)
                .thenComparing(c -> c.mes() == null ? 13 : c.mes()));

        long ejecutadas = citas.stream().filter(c -> c.mes() != null && EJECUTADA.equals(c.estado())).count();
        long conMes = citas.stream().filter(c -> c.mes() != null).count();
        libro.filtro("Disciplina", disciplina == null ? "Todas las disciplinas" : nombreDisciplina == null ? disciplina : nombreDisciplina);
        libro.filtro("Estación", estacionId == null ? "Todas las estaciones"
                : estaciones.containsKey(estacionId) ? estaciones.get(estacionId).getNombre() : "#" + estacionId);
        libro.cifra("Citas con mes", conMes);
        libro.cifra("Ejecutadas", ejecutadas);
        libro.cifra("Citas sin mes", citas.size() - conMes);
        libro.nota("Sale lo publicado a los técnicos; los cambios en borrador no.");
        libro.nota("✓ ejecutada · ✕ no ejecutada · ● programada. S1 a S4: semana del mes (S4 va del 22 al último día).");

        libro.tabla("Cronograma", "Cronograma " + anio, columnasGrilla(citas.size() > conMes), filas(citas));
        libro.tabla("Citas", "Citas del cronograma " + anio, columnasCitas(), citas);
    }

    private String estado(int anio, Integer mes, boolean ejecutada) {
        if (ejecutada) {
            return EJECUTADA;
        }
        if (calendario.mesCerrado(anio, mes)) {
            return NO_EJECUTADA;
        }
        return mes != null && anio == calendario.anioActual() && mes == calendario.mesActual() ? PENDIENTE : PROGRAMADA;
    }

    /** {@code citas} ya viene en orden de estación, disciplina y actividad. */
    private static List<Fila> filas(List<Cita> citas) {
        Map<String, Fila> filas = new LinkedHashMap<>();
        for (Cita c : citas) {
            filas.computeIfAbsent(String.join("\u0000", c.estacion(), c.disciplina(), c.actividad()),
                            k -> new Fila(c.estacion(), c.disciplina(), c.actividad(), new java.util.HashMap<>()))
                    .porMes().put(c.mes() == null ? 0 : c.mes(), c);
        }
        return List.copyOf(filas.values());
    }

    private static List<ColumnaExcel<Fila>> columnasGrilla(boolean conSinMes) {
        List<ColumnaExcel<Fila>> cols = new ArrayList<>();
        cols.add(ColumnaExcel.texto("Estación", Fila::estacion));
        cols.add(ColumnaExcel.texto("Disciplina", Fila::disciplina));
        cols.add(ColumnaExcel.texto("Actividad", Fila::actividad));
        for (int m = 1; m <= 12; m++) {
            cols.add(mes(MESES[m - 1], m));
        }
        if (conSinMes) {
            cols.add(mes("Sin mes", 0));
        }
        return cols;
    }

    private static ColumnaExcel<Fila> mes(String titulo, int clave) {
        return ColumnaExcel.texto(titulo, (Fila f) -> f.porMes().containsKey(clave) ? f.porMes().get(clave).corto() : null)
                .conEstado(f -> f.porMes().containsKey(clave) ? f.porMes().get(clave).color() : null);
    }

    private static List<ColumnaExcel<Cita>> columnasCitas() {
        return List.of(
                ColumnaExcel.texto("Estación", Cita::estacion),
                ColumnaExcel.texto("Disciplina", Cita::disciplina),
                ColumnaExcel.texto("Actividad", Cita::actividad),
                ColumnaExcel.texto("Mes", c -> c.mes() == null ? "Sin mes" : MESES[c.mes() - 1]),
                ColumnaExcel.texto("Semana", c -> c.semana() == null ? "" : "Semana " + c.semana()),
                ColumnaExcel.texto("Estado", Cita::estado).conEstado(Cita::color),
                ColumnaExcel.fecha("Ejecutada el", Cita::ejecutadaEl));
    }
}
