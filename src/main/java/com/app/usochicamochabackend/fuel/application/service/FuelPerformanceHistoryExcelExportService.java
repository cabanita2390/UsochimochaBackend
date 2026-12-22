package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.common.excel.ColumnaExcel;
import com.app.usochicamochabackend.common.excel.ColumnaExcel.Estado;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.common.excel.reporte.FiltroReporte;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.reporte.ReporteExcel;
import com.app.usochicamochabackend.fuel.application.dto.FuelPerformanceResponse;
import com.app.usochicamochabackend.fuel.application.port.GetFuelPerformanceUseCase;
import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelTypesEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelTypesRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Exportación a Excel del historial de rendimiento de UN activo puntual — pantalla
 * "Historial de rendimiento" del front (FuelPerformanceHistory.svelte). Una hoja por
 * mes, con las mismas columnas que la tabla "Historial detallado" en pantalla (ver
 * createFuelPerformanceColumns en el front).
 *
 * Reutiliza {@link GetFuelPerformanceUseCase#obtenerRendimiento} — la misma fuente
 * que ya consume esa pantalla — y filtra al activo pedido. La config del activo
 * (tanque/unidad de consumo) es constante para todas las filas de un mismo activo,
 * así que se resuelve una sola vez en vez de por fila (a diferencia del reporte de
 * tanqueos, donde cada fila puede ser de un activo distinto).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FuelPerformanceHistoryExcelExportService implements ReporteExcel {

    private static final String MAQUINARIA = "MAQUINARIA";
    private static final String VEHICULO = "VEHICULO";
    private static final String MOTOCICLETA = "MOTOCICLETA";

    // Mismo criterio de "todo el histórico" que FECHA_INICIO_HISTORICO en
    // FuelPerformanceHistory.svelte: el backend de Rendimiento asume el mes actual
    // si las fechas vienen vacías, así que acá se fuerza un rango amplio explícito.
    private static final LocalDate FECHA_INICIO_HISTORICO = LocalDate.of(2000, 1, 1);

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    // Nombre de hoja: yyyy-MM (sin caracteres inválidos para Excel, ordena
    // cronológicamente solo con orden alfabético de las pestañas).
    private static final DateTimeFormatter MES_SHEET_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    private static final Map<String, String> UNIDAD_CONSUMO_LABELS = Map.of(
            "KM_POR_GALON", "Km/Gl",
            "HORA_POR_GALON", "H/Gl",
            "KM_POR_M3", "Km/M3",
            "HORA_POR_M3", "H/M3");

    private final GetFuelPerformanceUseCase getFuelPerformanceUseCase;
    private final AssetFuelConfigRepository assetFuelConfigRepository;
    private final FuelTypesRepository fuelTypesRepository;

    // --- Reporte del motor único (GET /api/v1/reportes/rendimiento-historial) ---

    @Override public String clave() { return "rendimiento-historial"; }
    @Override public String titulo() { return "Historial de rendimiento de un activo"; }
    @Override public String modulo() { return ReporteExcel.COMBUSTIBLE; }
    @Override public boolean usaPeriodo() { return true; }
    @Override public String periodoInicial() { return "todo"; }
    @Override public boolean clasico() { return true; }

    @Override
    public List<FiltroReporte> filtros() {
        return List.of(FiltroReporte.contexto("tipo", "Tipo de activo", true),
                FiltroReporte.contexto("activoId", "Activo", true));
    }

    /** Si el activo no tiene nombre; con nombre es "rendimiento_ABC_123" (ver llenar). */
    @Override
    public String nombreArchivo(PeticionReporte p) {
        return "rendimiento_historial_" + p.filtroObligatorio("tipo").toLowerCase(Locale.ROOT) + "_" + p.filtroObligatorio("activoId");
    }

    @Override
    public void llenar(LibroExcel libro, PeticionReporte p) {
        String tipo = p.filtroObligatorio("tipo");
        Long activoId = p.filtroLong("activoId");
        if (activoId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el activo.");
        }
        Periodo periodo = p.periodo();
        LocalDate desde = periodo.desde();
        LocalDate hasta = periodo.hasta();
        if (!MAQUINARIA.equals(tipo) && !VEHICULO.equals(tipo) && !MOTOCICLETA.equals(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tipo debe ser MAQUINARIA, VEHICULO o MOTOCICLETA.");
        }
        boolean esMaquina = MAQUINARIA.equals(tipo);

        List<FuelPerformanceResponse> filas = getFuelPerformanceUseCase
                .obtenerRendimiento(tipo, desde != null ? desde : FECHA_INICIO_HISTORICO, hasta != null ? hasta : LocalDate.now()).stream()
                .filter(r -> esMaquina ? activoId.equals(r.machineId()) : activoId.intValue() == safeInt(r.vehicleId()))
                .filter(r -> periodo.contiene(r.fechaRegistro()))
                .sorted(Comparator.comparing(FuelPerformanceResponse::fechaRegistro))
                .toList();
        if (filas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No hay historial de rendimiento para este activo.");
        }

        Optional<AssetFuelConfigEntity> config = esMaquina
                ? assetFuelConfigRepository.findByMachineId(activoId)
                : assetFuelConfigRepository.findByVehicleId(activoId.intValue());
        BigDecimal tanqueCapacidadGal = config.map(AssetFuelConfigEntity::getTanqueCapacidadGal).orElse(null);
        String unidadConsumo = config.map(AssetFuelConfigEntity::getUnidadConsumo).orElse(null);
        String unidadFisica = config.map(AssetFuelConfigEntity::getFuelTypeDefaultId)
                .flatMap(fuelTypesRepository::findById)
                .map(FuelTypesEntity::getUnidadMedida)
                .orElse("GALON");

        Set<Long> fuelTypeIds = filas.stream().map(FuelPerformanceResponse::fuelTypeId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> nombreFuelTypeById = fuelTypesRepository.findAllById(fuelTypeIds).stream()
                .collect(Collectors.toMap(FuelTypesEntity::getId, FuelTypesEntity::getNombre));

        Map<YearMonth, List<FuelPerformanceResponse>> porMes = filas.stream()
                .collect(Collectors.groupingBy(f -> YearMonth.from(f.fechaRegistro()), TreeMap::new, Collectors.toList()));

        String medicion = esMaquina ? "Horómetro" : "Kilometraje";
        String ejec = esMaquina ? "Horas" : "Km";
        String sufijo = esMaquina ? " h" : " km";
        String unidadFisicaLabel = "M3".equals(unidadFisica) ? " m³" : " gal";
        List<ColumnaExcel<FuelPerformanceResponse>> cols = List.of(
                ColumnaExcel.texto("Activo", f -> vacio(f.identificacionActivo())),
                ColumnaExcel.texto("Producto", f -> vacio(nombreFuelTypeById.get(f.fuelTypeId()))),
                ColumnaExcel.texto("Fecha", f -> f.fechaRegistro().format(FECHA)),
                ColumnaExcel.general("Consumo estándar (A)", f -> fmt2(f.consumoEstandar()) + " " + unidadConsumoLabel(unidadConsumo)),
                ColumnaExcel.general("Tamaño tanque (gal)", f -> tanqueCapacidadGal != null ? fmt2(tanqueCapacidadGal) + " gal" : "—"),
                ColumnaExcel.general("Total tanqueado, último registro (F)", f -> fmt2(f.galonesReal()) + unidadFisicaLabel),
                ColumnaExcel.general(medicion + " anterior (B)", f -> fmt2(f.horometroAnterior()) + sufijo),
                ColumnaExcel.general(medicion + " actual (C)", f -> fmt2(f.horometroActual()) + sufijo),
                ColumnaExcel.general(ejec + " esperadas por el combustible (H = F×A)", f -> fmt2(esperado(f)) + sufijo),
                ColumnaExcel.general(ejec + " ejecutadas (D = C−B)", f -> fmt2(f.ejecutado()) + sufijo),
                ColumnaExcel.general("Diferencia ejecutado / esperado (D − H)", (FuelPerformanceResponse f) ->
                                (diferencia(f).signum() >= 0 ? "+" : "−") + fmt2(diferencia(f).abs()) + sufijo)
                        .conEstado(f -> diferencia(f).signum() < 0 ? Estado.ALERTA : null),
                ColumnaExcel.general("% Eficiencia (D ÷ H)", f -> eficiencia(f) != null ? fmt2(eficiencia(f)) + "%" : "—"),
                ColumnaExcel.texto("¿Tanque lleno?", f -> siNo(f.esFull())),
                ColumnaExcel.texto("Alerta", (FuelPerformanceResponse f) -> siNo(f.alerta())
                        + (Boolean.FALSE.equals(f.usaRangoAprendido()) ? " *" : ""))
                        .conEstado(f -> Boolean.TRUE.equals(f.alerta()) ? Estado.MAL : null));

        porMes.forEach((mes, delMes) -> libro.tablaClasica(mes.format(MES_SHEET_FORMATTER), cols, delMes));
        // "rendimiento_ABC_123": el nombre del activo, como siempre salió el archivo.
        String activo = vacio(filas.get(0).identificacionActivo());
        if (!activo.isBlank()) {
            libro.nombreArchivo("rendimiento_" + activo.replaceAll("[^A-Za-z0-9]+", "_"));
        }
        log.info("Excel de historial de rendimiento generado: activo {} ({}), {} meses, {} filas",
                activoId, tipo, porMes.size(), filas.size());
    }

    private BigDecimal esperado(FuelPerformanceResponse f) {
        return nullToZero(f.galonesReal()).multiply(nullToZero(f.consumoEstandar()));
    }

    private BigDecimal eficiencia(FuelPerformanceResponse f) {
        BigDecimal esp = esperado(f);
        return esp.signum() == 0 ? null
                : nullToZero(f.ejecutado()).divide(esp, 6, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
    }

    private BigDecimal diferencia(FuelPerformanceResponse f) {
        return nullToZero(f.ejecutado()).subtract(esperado(f));
    }

    /** Formato es-CO (punto de miles, coma decimal), como se lee en pantalla. */
    private String fmt2(BigDecimal value) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"));
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return nf.format(nullToZero(value));
    }

    private static String vacio(String s) {
        return s == null ? "" : s;
    }

    private int safeInt(Integer value) {
        return value != null ? value : -1;
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private String unidadConsumoLabel(String codigo) {
        if (codigo == null) return "—";
        return UNIDAD_CONSUMO_LABELS.getOrDefault(codigo, codigo);
    }

    // Sí/No/N/A — mismo criterio de 3 estados que yn() en el front (a diferencia de
    // siONo en FuelExcelExportService, que solo distingue Sí/No para un DTO donde el
    // campo nunca es null).
    private String siNo(Boolean value) {
        if (Boolean.TRUE.equals(value)) return "SÍ";
        if (Boolean.FALSE.equals(value)) return "NO";
        return "N/A";
    }
}
