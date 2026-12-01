package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.common.excel.reporte.FiltroReporte;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.reporte.ReporteExcel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;

/**
 * Los dos Excel de la hoja de vida en el motor único: «hoja-vida-estacion» (formato del sistema) y
 * «hoja-vida-estacion-f18» (formato F18-P01-M como el Excel de referencia). Misma información, mismos
 * filtros; la web deja elegir el formato al descargar. Solo ADMIN y SUPERVISOR_OPERATIVO.
 */
@Configuration
public class ReportesHojaVida {

    static final List<FiltroReporte> FILTROS = List.of(
            new FiltroReporte("estacionId", "Estación", "ESTACION", true),
            FiltroReporte.elegible("disciplina", "Disciplina", "DISCIPLINA"),
            FiltroReporte.elegible("anio", "Año", "ANIO"),
            FiltroReporte.contexto("equipoId", "Equipo", false));

    /** Un formato de la hoja de vida como reporte. */
    static final class HojaDeVida implements ReporteExcel {
        private final ExportacionHojaVidaService servicio;
        private final boolean f18;

        HojaDeVida(ExportacionHojaVidaService servicio, boolean f18) {
            this.servicio = servicio;
            this.f18 = f18;
        }

        @Override public String clave() { return f18 ? "hoja-vida-estacion-f18" : "hoja-vida-estacion"; }
        @Override public String titulo() { return f18 ? "Hoja de vida · formato F18-P01-M" : "Hoja de vida"; }
        @Override public String modulo() { return ReporteExcel.ESTACIONES; }
        @Override public List<FiltroReporte> filtros() { return FILTROS; }
        @Override public String nombreArchivo(PeticionReporte p) { return servicio.nombreArchivo(p, f18); }
        @Override public Periodo periodo(PeticionReporte p) { return servicio.periodo(p); }

        @Override
        public void llenar(LibroExcel libro, PeticionReporte p) throws IOException {
            if (f18) {
                servicio.llenarF18(libro, p);
            } else {
                servicio.llenarSistema(libro, p);
            }
        }
    }

    @Bean ReporteExcel reporteHojaVidaEstacion(ExportacionHojaVidaService s) { return new HojaDeVida(s, false); }

    @Bean ReporteExcel reporteHojaVidaEstacionF18(ExportacionHojaVidaService s) { return new HojaDeVida(s, true); }
}
