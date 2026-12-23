package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.common.excel.ColumnaExcel;
import com.app.usochicamochabackend.common.excel.ColumnaExcel.Estado;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.reporte.FiltroReporte;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.reporte.ReporteExcel;
import com.app.usochicamochabackend.fuel.application.dto.FuelBudgetProjectionRow;
import com.app.usochicamochabackend.fuel.application.dto.RefuelingRecordResponse;
import com.app.usochicamochabackend.fuel.application.port.GetFuelDashboardUseCase;
import com.app.usochicamochabackend.fuel.application.port.GetRefuelingReportUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

/**
 * Exportación a Excel del reporte de "Tanqueo y Distribución" (detalle completo, no
 * la vista colapsada de 1 fila por activo), más la hoja de proyección presupuestal
 * calculada por {@link GetFuelDashboardUseCase#obtenerProyeccionPresupuestal}
 * (compartida con el Dashboard Financiero). Sustituto acordado con el usuario de la
 * "auditoría física y monetaria" del cronograma original: el sistema no audita por
 * sí mismo, pero entrega los datos reales para revisión manual por parte de
 * Asociación/Distrito. Conserva su estructura de siempre, con los números como texto
 * ({@link ReporteExcel#clasico()}).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FuelExcelExportService implements ReporteExcel {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("yyyy-MM");

    private final GetRefuelingReportUseCase getRefuelingReportUseCase;
    private final GetFuelDashboardUseCase getFuelDashboardUseCase;

    // --- Reporte del motor único (GET /api/v1/reportes/tanqueos) ---

    @Override public String clave() { return "tanqueos"; }
    @Override public String titulo() { return "Tanqueo y distribución de combustible"; }
    @Override public String modulo() { return ReporteExcel.COMBUSTIBLE; }
    @Override public boolean usaPeriodo() { return true; }
    @Override public String periodoInicial() { return "mes"; }
    @Override public boolean clasico() { return true; }
    @Override public String nombreArchivo(PeticionReporte p) { return "tanqueos_export"; }

    @Override
    public List<FiltroReporte> filtros() {
        return List.of(FiltroReporte.contexto("tipo", "Tipo de activo", true),
                FiltroReporte.contexto("area", "Área de costo", false));
    }

    @Override
    public void llenar(LibroExcel libro, PeticionReporte p) {
        String tipo = p.filtroObligatorio("tipo");
        String area = p.filtro("area");
        LocalDate fechaInicio = p.periodo().desde();
        LocalDate fechaFin = p.periodo().hasta();
        List<RefuelingRecordResponse> tanqueos = getRefuelingReportUseCase.obtenerReporte(tipo, area, fechaInicio, fechaFin);
        List<FuelBudgetProjectionRow> proyeccion = getFuelDashboardUseCase.obtenerProyeccionPresupuestal(fechaFin);

        libro.tablaClasica("Tanqueos", List.of(
                ColumnaExcel.texto("Fecha", t -> t.fechaRegistro() != null ? t.fechaRegistro().format(FECHA) : ""),
                ColumnaExcel.texto("Activo (Tipo)", t -> vacio(t.assetType())),
                ColumnaExcel.texto("Activo (Nombre)", t -> vacio(t.assetName())),
                ColumnaExcel.texto("Lugar", t -> vacio(t.lugar())),
                ColumnaExcel.texto("Área de costo", t -> vacio(t.areaCosto())),
                ColumnaExcel.general("Cantidad (gal)", t -> comoTexto(t.cantidadGalones())),
                ColumnaExcel.general("Precio unitario", t -> comoTexto(t.precioUnitario())),
                ColumnaExcel.general("Total calculado", t -> comoTexto(t.totalCalculado())),
                ColumnaExcel.general("Total ingresado", t -> comoTexto(t.totalIngresado())),
                alerta("Discrepancia valor", RefuelingRecordResponse::discrepanciaValor),
                alerta("Capacidad excedida", RefuelingRecordResponse::capacidadExcedida),
                alerta("Cantidad fuera de rango", RefuelingRecordResponse::cantidadFueraDeRango),
                alerta("Precio fuera de rango", RefuelingRecordResponse::precioFueraDeRango),
                alerta("Full inconsistente", RefuelingRecordResponse::fullInconsistente),
                ColumnaExcel.general("Cantidad reintegrada", t -> comoTexto(t.cantidadReintegrada()))), tanqueos);
        libro.tablaClasica("Proyección Presupuestal", List.of(
                ColumnaExcel.texto("Mes", f -> f.mes() != null ? f.mes().format(MES) : ""),
                ColumnaExcel.general("Gasto neto", FuelBudgetProjectionRow::gastoNeto),
                ColumnaExcel.texto("Tipo", (FuelBudgetProjectionRow f) -> f.proyectado() ? "Proyectado" : "Histórico")
                        .conEstado(f -> f.proyectado() ? Estado.ALERTA : null)), proyeccion);
        log.info("Excel de tanqueos generado: {} tanqueos, {} filas de proyección", tanqueos.size(), proyeccion.size());
    }

    private static ColumnaExcel<RefuelingRecordResponse> alerta(String titulo, Function<RefuelingRecordResponse, Boolean> v) {
        return ColumnaExcel.texto(titulo, (RefuelingRecordResponse t) -> Boolean.TRUE.equals(v.apply(t)) ? "Sí" : "No")
                .conEstado(t -> Boolean.TRUE.equals(v.apply(t)) ? Estado.MAL : null);
    }

    private static String vacio(String s) {
        return s == null ? "" : s;
    }

    private static String comoTexto(BigDecimal v) {
        return v == null ? "" : v.toString();
    }
}
