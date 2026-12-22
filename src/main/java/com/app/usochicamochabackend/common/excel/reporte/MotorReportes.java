package com.app.usochicamochabackend.common.excel.reporte;

import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * El único motor de descargas a Excel. Junta todos los {@link ReporteExcel} del sistema y los
 * genera siempre igual: mismo libro ({@link LibroExcel}), misma portada, mismo nombre de archivo y
 * mismos permisos (los {@link ReporteExcel#clasico()} conservan su estructura y su nombre de antes). Ningún reporte arma su archivo por su cuenta.
 */
@Slf4j
@Service
public class MotorReportes {

    private final Map<String, ReporteExcel> reportes = new LinkedHashMap<>();

    public MotorReportes(List<ReporteExcel> todos) {
        todos.stream()
                .sorted(Comparator.comparing(ReporteExcel::modulo).thenComparing(ReporteExcel::titulo))
                .forEach(r -> {
                    if (reportes.put(r.clave(), r) != null) {
                        throw new IllegalStateException("Dos reportes con la clave " + r.clave());
                    }
                });
        log.info("Reportes a Excel registrados: {}", reportes.keySet());
    }

    /** El archivo generado y su nombre ("ordenes_maquinaria_2026-01-01_a_2026-12-31.xlsx"). */
    public record Archivo(String nombre, byte[] contenido) {
    }

    /** Lo que la web necesita para el botón y el panel de cada reporte. */
    public record Info(String clave, String titulo, String modulo, boolean usaPeriodo, String periodoInicial,
            List<FiltroReporte> filtros, List<ColumnaReporte> columnas, boolean clasico) {
    }

    /** Los reportes que puede descargar quien tenga alguno de esos roles. */
    public List<Info> listar(Collection<String> roles) {
        return reportes.values().stream()
                .filter(r -> puede(r, roles))
                .map(r -> new Info(r.clave(), r.titulo(), r.modulo(), r.usaPeriodo(), r.periodoInicial(), r.filtros(),
                        r.columnas(), r.clasico()))
                .toList();
    }

    public ReporteExcel buscar(String clave) {
        ReporteExcel r = reportes.get(clave);
        if (r == null) {
            throw new ResourceNotFoundException("Reporte desconocido: " + clave);
        }
        return r;
    }

    /**
     * Genera el reporte para quien tenga esos roles (403 si no puede). Sin transacción propia: cada
     * reporte lee como lo hace su pantalla (algunas lecturas de flota guardan de paso, p. ej. alertas).
     */
    public Archivo generar(String clave, PeticionReporte p, Collection<String> roles) throws IOException {
        ReporteExcel r = buscar(clave);
        if (!puede(r, roles)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permiso para descargar " + r.titulo());
        }
        r.filtros().stream()
                .filter(FiltroReporte::obligatorio)
                .forEach(f -> p.filtroObligatorio(f.clave()));
        return generar(r, p);
    }

    /** Genera un reporte sin pasar por el registro ni los permisos (pruebas y servicios que ya validaron). */
    public static Archivo generar(ReporteExcel r, PeticionReporte p) throws IOException {
        PeticionReporte efectiva = r.usaPeriodo() ? p : new PeticionReporte(Periodo.todo(), p.filtros(), p.columnas(), p.usuario());
        Periodo periodo = r.periodo(efectiva);
        String titulo = r.tituloLibro(efectiva);
        try (LibroExcel libro = r.clasico() ? LibroExcel.clasico(titulo, efectiva.usuario(), periodo)
                : new LibroExcel(titulo, efectiva.usuario(), periodo)) {
            r.llenar(libro, efectiva);
            String nombre = libro.nombreArchivo() != null ? libro.nombreArchivo() + ".xlsx" : nombre(r, efectiva, periodo);
            return new Archivo(nombre, libro.bytes());
        }
    }

    private static String nombre(ReporteExcel r, PeticionReporte p, Periodo periodo) {
        String base = r.nombreArchivo(p);
        if (r.clasico()) {
            return base + ".xlsx";
        }
        String sufijo = periodo.esTodo()
                ? (r.usaPeriodo() ? "" : "_" + LocalDate.now())
                : periodo.sufijoArchivo();
        return base + sufijo + ".xlsx";
    }

    private static boolean puede(ReporteExcel r, Collection<String> roles) {
        return roles.stream().map(x -> x.startsWith("ROLE_") ? x.substring(5) : x).anyMatch(r.roles()::contains);
    }
}
