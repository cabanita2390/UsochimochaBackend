package com.app.usochicamochabackend.common.excel;

import com.app.usochicamochabackend.common.excel.reporte.MotorReportes;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.reporte.Reporte;
import com.app.usochicamochabackend.common.excel.reporte.ReporteExcel;
import com.app.usochicamochabackend.context.application.dto.MachineCurriculumDTO;
import com.app.usochicamochabackend.context.application.dto.MachineInspectionRecordDTO;
import com.app.usochicamochabackend.context.application.dto.VehicleCurriculumDTO;
import com.app.usochicamochabackend.fuel.application.dto.FuelBudgetProjectionRow;
import com.app.usochicamochabackend.fuel.application.dto.FuelPerformanceResponse;
import com.app.usochicamochabackend.fuel.application.dto.RefuelingRecordResponse;
import com.app.usochicamochabackend.fuel.application.port.GetFuelDashboardUseCase;
import com.app.usochicamochabackend.fuel.application.port.GetFuelPerformanceUseCase;
import com.app.usochicamochabackend.fuel.application.port.GetRefuelingReportUseCase;
import com.app.usochicamochabackend.fuel.application.service.FuelExcelExportService;
import com.app.usochicamochabackend.fuel.application.service.FuelMonthlyPerformanceExcelExportService;
import com.app.usochicamochabackend.fuel.application.service.FuelPerformanceHistoryExcelExportService;
import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelTypesEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelTypesRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import com.app.usochicamochabackend.machine.application.dto.MachineResponse;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.moto.application.dto.MotoMonitoringDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithMachineDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithVehicleDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithoutInspectionResponse;
import com.app.usochicamochabackend.order.application.dto.VehicleOrderSummaryDTO;
import com.app.usochicamochabackend.performance.application.dto.LaborResponse;
import com.app.usochicamochabackend.performance.application.dto.ResultDTO;
import com.app.usochicamochabackend.performance.application.dto.SparePartResponse;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.update.application.dto.ConsolidateHydraulicAndMotorOilDTO;
import com.app.usochicamochabackend.update.application.dto.ConsolidateMotorOilDTO;
import com.app.usochicamochabackend.update.application.dto.CurrentData;
import com.app.usochicamochabackend.update.application.service.ExcelGenerationService;
import com.app.usochicamochabackend.user.application.dto.UserResponse;
import com.app.usochicamochabackend.vehicle.application.dto.VehicleMonitoringDTO;
import com.app.usochicamochabackend.vehicle.application.dto.VehicleResponse;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.vehicleinspection.application.dto.VehicleInspectionReportDTO;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Los 15 reportes anteriores al motor salen como en producción: mismas hojas, títulos, orden, tipo de
 * cada dato y nombre de archivo. Hay gráficas hechas por fuera que los leen: si una de estas pruebas
 * falla, esas gráficas se dañan. Un dato nuevo va en una columna al final.
 *
 * <p>Cada fila se escribe "a | b | c": #5.0 es un número, ∅ una celda en blanco y lo demás texto.
 */
class ReportesClasicosTest {

    private static final LocalDateTime F = LocalDateTime.of(2026, 3, 5, 8, 30, 15);
    private final ExcelGenerationService excel = new ExcelGenerationService();

    // --- Flota ---

    @Test
    void consolidadoDeAceitesDeMaquinaria() throws Exception {
        var sinAceite = new ConsolidateHydraulicAndMotorOilDTO(maquina(null), null, null, null);
        var conMotor = new ConsolidateHydraulicAndMotorOilDTO(maquina(null), new CurrentData("Distrito", "Tractor 1", 1200.5, F),
                new ConsolidateMotorOilDTO(null, 1L, "MOTOR", null, 4.5, 250, LocalDate.of(2026, 1, 9), 1000.0, 1250.0, 1.8, 49.5, "Próximo"), null);

        assertEquals(Map.of("Consolidado de Máquinas", List.of(
                "Pertenece | Maquina | Horometro Actual | Último Reporte"
                        + BLOQUE_ACEITE + BLOQUE_ACEITE,
                "Distrito | Tractor 1 | #1200.5 | 2026-03-05 08:30:15 |  | #4.5 | #250.0 | 2026-01-09 | #1000.0 | #1250.0 | #1.8 | #49.5 | Próximo"
                        + " | ".repeat(9),
                "Distrito | Tractor 1" + " | ".repeat(20))), hojas(l -> excel.llenarConsolidadoAceites(l, List.of(conMotor, sinAceite))));
    }

    private static final String BLOQUE_ACEITE = " | Tipo / Marca | Cantidad (GI) | Promedio Cambio (Horas) | Fecha Ultimo Cambio"
            + " | Horómetro Último Cambio | Horómetro Próximo Cambio | Tiempo Último Cambio (Mes) | Restante Cambio (Horas) | Estado Actual";
    private static final String CONSOLIDADO_KM = "Pertenece a | Placa | Km Actual | Días sin Reporte | Fecha Último Reporte | Marca | Cant."
            + " | Intervalo | Fecha Últ. Cambio | Km Últ. Cambio | Próximo Cambio | Días desde Cambio | Km Restantes | Filtro Aire | Estado";
    private static final String KM_LLENO = "Distrito | ABC123 | #5000.0 | #3.0 | 2026-03-05 08:30:15 | Mobil | #1.5 | #5000.0 | 2026-01-09"
            + " | #2000.0 | #7000.0 | #55.0 | #2000.0 | Sí | Al día";
    private static final String KM_VACIO = " | ABC123 | #0.0 | #0.0 |  |  | #0.0 | #0.0 |  | #0.0 | #0.0 | #0.0 | #0.0 |  | ";

    @Test
    void consolidadoDeVehiculos() throws Exception {
        var lleno = new VehicleMonitoringDTO("ABC123", "Distrito", 5000, F, 3L, null, null, new VehicleMonitoringDTO.OilStatus(
                "Mobil", 1.5, 5000, LocalDate.of(2026, 1, 9), 2000, 7000, 2000, 55L, true, "Al día", 0.0, null, null));
        var vacio = new VehicleMonitoringDTO("ABC123", null, null, null, null, null, null, null);

        assertEquals(Map.of("Consolidado Vehículos", List.of(CONSOLIDADO_KM, KM_LLENO, KM_VACIO)),
                hojas(l -> excel.llenarConsolidadoVehiculos(l, List.of(lleno, vacio))));
    }

    @Test
    void consolidadoDeMotos() throws Exception {
        var lleno = new MotoMonitoringDTO("Distrito", null, null, "ABC123", 5000, null, null, new MotoMonitoringDTO.OilStatus(
                "Mobil", 1.5, 5000, LocalDate.of(2026, 1, 9), 2000, 7000, 2000, 55L, true, "Al día", 0.0, null, null), null, F, 3L, null);
        var vacio = new MotoMonitoringDTO(null, null, null, "ABC123", null, null, null, null, null, null, null, null);

        assertEquals(Map.of("Consolidado Motos", List.of(CONSOLIDADO_KM, KM_LLENO, KM_VACIO)),
                hojas(l -> excel.llenarConsolidadoMotos(l, List.of(lleno, vacio))));
    }

    @Test
    void hojasDeVidaDeMaquinaria() throws Exception {
        var inspeccion = new MachineInspectionRecordDTO(1L, F, 1200.5, null, null, null, null, null, null, null, null, null,
                null, null, null, null, List.of(trabajo(true), trabajo(false)));

        // Filas 3 y 4 en blanco: los trabajos empiezan en la 5.
        assertEquals(Map.of("Tractor 1", List.of(
                "Equipo | N Interno de identificacion | Modelo | Numero de Motor | Vigencia soat | Vigencia runt",
                "Tractor 1 | INT-1 | ∅ | MOT-1 | 2026-12-31 | ", "", "",
                "Fecha | Horometro | Descripcion | REF | Nombre | Cantidad | Valor | Mecanico de planta | Contratista | Tiempo empleado"
                        + " | Valor | Valor total | Descripcion mano de obre",
                "2026-03-05 08:30:15 | #1200.5 | Cambio | R-1 | Filtro | 2 | 12000.50 |  | Taller | 2 horas | 35000 | 47000.50 | Ajuste",
                "2026-03-05 08:30:15 | #1200.5 | ∅ |  |  |  |  |  |  | ∅ |  | 0 | ")),
                hojas(l -> excel.llenarHojasDeVidaMaquinaria(l, List.of(new MachineCurriculumDTO(maquina(LocalDate.of(2026, 12, 31)),
                        List.of(inspeccion))), Periodo.todo())));
    }

    /** Vehículos y motos usan la misma hoja de vida. */
    @Test
    void hojasDeVidaDeVehiculosYMotos() throws Exception {
        var vehiculo = new VehicleResponse(1, "ABC123", "Toyota", 1, 1, "CAMIONETA", null, "Distrito", null, null, true, null, null, null);

        assertEquals(Map.of("ABC123", List.of(
                "Placa | Marca | Tipo | Km Actual | Área | Ubicación",
                "ABC123 | Toyota | CAMIONETA | #0.0 | Distrito | ", "", "",
                "Fecha | Kilómetro | Descripción | REF | Nombre repuesto | Cantidad | Valor repuesto | Mecánico de planta | Contratista"
                        + " | Tiempo empleado | Valor mano de obra | Valor total | Observaciones",
                "2026-03-05 08:30:15 | #900.0 | Cambio | R-1 | Filtro | 2 | 12000.50 |  | Taller | 2 horas | 35000 | 47000.50 | Ajuste",
                "2026-03-05 08:30:15 | #0.0 |  |  |  |  |  |  |  |  |  | 0 | ")),
                hojas(l -> excel.llenarHojasDeVidaVehiculos(l, List.of(new VehicleCurriculumDTO(vehiculo,
                        List.of(trabajo(true), trabajo(false)))), Periodo.todo())));
    }

    @Test
    void inspeccionesDeMaquinaria() throws Exception {
        InspectionEntity i = InspectionEntity.builder().dateStamp(F).machine(MachineEntity.builder().name("Tractor 1").build())
                .hourMeter(1200.5).leakStatus("Malo").oilStatus("Bueno").observations("Nota").greasingAction("Sí").build();
        // El mes sale en el idioma del servidor, como siempre.
        String mes = Month.MARCH.getDisplayName(TextStyle.FULL, Locale.getDefault());

        assertEquals(Map.of("Inspecciones", List.of(
                "Mes | Marca Temporal | Maquina | Horometro | Fugas en el Sistema | Sistema de Frenos | Estado de Correas y Poleas"
                        + " | Estado de Llantas y/o Carriles | Sistema de Encendido | Sistema Eléctrico | Sistema Mecánico | Nivel de Temperatura"
                        + " | Nivel de Aceite | Nivel de Hidraulico | Nivel de Refrigerante | Estado Estructural en General | Vigencia EXTINTOR"
                        + " | Observaciones | Engrasado | Observaciones Engrasado | Responsable Inspección",
                mes + " | 2026-03-05 08:30:15 | Tractor 1 | 1200.5 | Malo" + " | ".repeat(8) + "Bueno" + " | ".repeat(5) + "Nota | Sí |  | ")),
                hojas(l -> excel.llenarInspeccionesMaquinaria(l, List.of(i), Periodo.todo())));
    }

    /** Vehículos y motos: las 34 columnas de siempre y «Licencia», que llegó después, de última. */
    @Test
    void inspeccionesDeVehiculosYMotos() throws Exception {
        var i = new VehicleInspectionReportDTO(1L, F, "ABC123", "Toyota", "CAMIONETA", "Distrito", "Base", "Ana", null, true, "Nota",
                "aceite", "refrigerante", "frenos", "llantas", "luces", "visual", "limpieza", "soat", "tecno", "extintor", "licencia",
                true, false, null, "repuesto", "gato", true, false, true, false, true, null, "mecánico", "contratista", "1 h", null, null);

        assertEquals(Map.of("Inspecciones", List.of(
                "Fecha Registro | Placa | Marca | Tipo Vehículo | Área | Ubicación | Responsable | Kilometraje | Aprobado Ruta | Nivel Aceite"
                        + " | Nivel Refrigerante | Nivel Frenos | Estado Llantas | Luces | Estado Visual | Limpieza | Check SOAT | Check Tecnomecánica"
                        + " | Check Extintor | Botiquín | Señalización | Líneas Emergencia | Llanta Repuesto | Gato Hidráulico | Salud Física"
                        + " | Salud Mental | Sobriedad | Medicamentos | Condición para Conducir | Consciente Responsabilidad | Mecánico de Planta"
                        + " | Contratista | Tiempo Empleado | Observaciones | Licencia",
                "2026-03-05 08:30:15 | ABC123 | Toyota | CAMIONETA | Distrito | Base | Ana | #0.0 | Sí | aceite | refrigerante | frenos | llantas"
                        + " | luces | visual | limpieza | soat | tecno | extintor | Sí | No |  | repuesto | gato | Sí | No | Sí | No | Sí | "
                        + " | mecánico | contratista | 1 h | Nota | licencia")),
                hojas(l -> excel.llenarInspeccionesVehiculos(l, List.of(i), Periodo.todo())));
    }

    @Test
    void ordenesDeMaquinaria() throws Exception {
        assertEquals(Map.of("Órdenes Maquinaria", List.of(
                "Consecutivo | Fecha | Estado | Descripción | Asignado por | Máquina | Área | Proveedor Repuesto | Tiempo",
                "MAQ-1 | 2026-03-05 08:30:15 | Completado | Arreglo | Ana Ruiz | Tractor 1 | Distrito | Taller | 2h 30m",
                "MAQ-1 | 2026-03-05 08:30:15 | Completado | Arreglo | Ana Ruiz |  |  | Taller | —")),
                hojas(l -> excel.llenarOrdenesMaquinaria(l, List.of(new OrderWithMachineDTO(orden(2, 30), maquina(null)),
                        new OrderWithMachineDTO(orden(null, 0), null)), Periodo.todo())));
    }

    /** Vehículos y motos: la hoja se llama igual en los dos. */
    @Test
    void ordenesDeVehiculosYMotos() throws Exception {
        VehicleOrderSummaryDTO vehiculo = mock(VehicleOrderSummaryDTO.class);
        when(vehiculo.placa()).thenReturn("ABC123");
        when(vehiculo.marca()).thenReturn("Toyota");
        when(vehiculo.tipoVehiculo()).thenReturn("CAMIONETA");
        when(vehiculo.fechaInspeccion()).thenReturn(F.minusDays(1));

        assertEquals(Map.of("Órdenes Vehículos", List.of(
                "Consecutivo | Fecha | Estado | Descripción | Asignado por | Placa | Marca | Tipo Vehículo | Fecha Inspección | Proveedor Repuesto | Tiempo",
                "MAQ-1 | 2026-03-05 08:30:15 | Completado | Arreglo | Ana Ruiz | ABC123 | Toyota | CAMIONETA | 2026-03-04 08:30:15 | Taller | 45m",
                "MAQ-1 | 2026-03-05 08:30:15 | Completado | Arreglo | Ana Ruiz |  |  |  |  | Taller | 3h")),
                hojas(l -> excel.llenarOrdenesVehiculos(l, List.of(new OrderWithVehicleDTO(orden(null, 45), vehiculo),
                        new OrderWithVehicleDTO(orden(3, null), null)), Periodo.todo())));
    }

    // --- Combustible ---

    @Test
    void tanqueos() throws Exception {
        GetRefuelingReportUseCase reporte = mock(GetRefuelingReportUseCase.class);
        GetFuelDashboardUseCase tablero = mock(GetFuelDashboardUseCase.class);
        when(reporte.obtenerReporte(any(), any(), any(), any())).thenReturn(List.of(new RefuelingRecordResponse(1L, 5, null, "BOMBA",
                "DISTRITO", 1L, new BigDecimal("10.50"), BigDecimal.ZERO, false, new BigDecimal("15800.00"), null, null,
                new BigDecimal("165900.00"), true, null, null, 1L, F, false, false, null, false, BigDecimal.ZERO, null, null, null, null,
                "ABC123", "Vehículo")));
        when(tablero.obtenerProyeccionPresupuestal(any())).thenReturn(List.of(
                new FuelBudgetProjectionRow(LocalDate.of(2026, 2, 1), new BigDecimal("200000"), false),
                new FuelBudgetProjectionRow(LocalDate.of(2026, 3, 1), new BigDecimal("300000"), true)));

        MotorReportes.Archivo a = MotorReportes.generar(new FuelExcelExportService(reporte, tablero),
                PeticionReporte.de(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), Map.of("tipo", "VEHICULO"), "ana"));

        assertEquals("tanqueos_export.xlsx", a.nombre());
        assertEquals(Map.of("Tanqueos", List.of(
                "Fecha | Activo (Tipo) | Activo (Nombre) | Lugar | Área de costo | Cantidad (gal) | Precio unitario | Total calculado"
                        + " | Total ingresado | Discrepancia valor | Capacidad excedida | Cantidad fuera de rango | Precio fuera de rango"
                        + " | Full inconsistente | Cantidad reintegrada",
                "2026-03-05 08:30:15 | Vehículo | ABC123 | BOMBA | DISTRITO | 10.50 | 15800.00 | 165900.00 |  | Sí | No | No | No | No | 0"),
                "Proyección Presupuestal", List.of("Mes | Gasto neto | Tipo", "2026-02 | #200000.0 | Histórico", "2026-03 | #300000.0 | Proyectado")),
                leer(a.contenido()));
    }

    @Test
    void rendimientoMensual() throws Exception {
        RefuelingRecordsRepository tanqueos = mock(RefuelingRecordsRepository.class);
        AssetFuelConfigRepository configs = mock(AssetFuelConfigRepository.class);
        MachineRepository maquinas = mock(MachineRepository.class);
        when(configs.findAll()).thenReturn(List.of(AssetFuelConfigEntity.builder().machineId(1L).consumoEstandar(new BigDecimal("1.5"))
                .unidadConsumo("HORA_POR_GALON").build()));
        when(maquinas.findById(1L)).thenReturn(Optional.of(MachineEntity.builder().id(1L).name("Tractor 1").build()));
        when(tanqueos.findByFechaRegistroBetweenAndStatusTrue(any(), any())).thenReturn(List.of(
                RefuelingRecordsEntity.builder().machineId(1L).cantidadGalones(new BigDecimal("10")).horometroKm(new BigDecimal("100"))
                        .fechaRegistro(Timestamp.valueOf(F)).build(),
                RefuelingRecordsEntity.builder().machineId(1L).cantidadGalones(new BigDecimal("10")).horometroKm(new BigDecimal("163"))
                        .fechaRegistro(Timestamp.valueOf(F.plusDays(9))).build()));

        MotorReportes.Archivo a = MotorReportes.generar(
                new FuelMonthlyPerformanceExcelExportService(tanqueos, configs, mock(VehicleRepository.class), maquinas,
                        mock(com.app.usochicamochabackend.fuel.infrastructure.repository.FuelReintegrationsRepository.class)),
                PeticionReporte.de(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 30), Map.of(), "ana"));

        String titulos = "MAQUINARIA//VEHICULO | CONSUMO ESTANDAR | HORAS/KILOMETRAJE PRIMER TANQUEO MES"
                + " | HORAS/KILOMETRAJE ULTIMO TANQUEO MES | CONSUMO COMBUSTIBLE | RECORRIDO MES | CONSUMO * HORA/GALON";
        assertEquals("rendimiento_mensual.xlsx", a.nombre());
        assertEquals(Map.of(
                "2026-03", List.of("MARZO 2026", titulos, "Tractor 1 | 1,50 H/Gl | #100.0 | #163.0 | #20.0 | #63.0 | #3.15"),
                "2026-04", List.of("ABRIL 2026", titulos, "Tractor 1 | 1,50 H/Gl | - | - | #0.0 | - | #0.0")), leer(a.contenido()));
    }

    @Test
    void rendimientoDeUnActivo() throws Exception {
        GetFuelPerformanceUseCase rendimiento = mock(GetFuelPerformanceUseCase.class);
        AssetFuelConfigRepository configs = mock(AssetFuelConfigRepository.class);
        FuelTypesRepository tipos = mock(FuelTypesRepository.class);
        FuelTypesEntity diesel = FuelTypesEntity.builder().id(1L).nombre("Diésel").unidadMedida("GALON").build();
        when(rendimiento.obtenerRendimiento(any(), any(), any())).thenReturn(List.of(new FuelPerformanceResponse(1L, 5, null, 1L, F,
                new BigDecimal("1000"), new BigDecimal("1250.5"), new BigDecimal("250.5"), new BigDecimal("30"), null, new BigDecimal("10"),
                null, true, false, "ABC-123 — Toyota", null)));
        when(configs.findByVehicleId(5)).thenReturn(Optional.of(AssetFuelConfigEntity.builder().vehicleId(5).fuelTypeDefaultId(1L)
                .unidadConsumo("KM_POR_GALON").tanqueCapacidadGal(new BigDecimal("12")).build()));
        when(tipos.findById(1L)).thenReturn(Optional.of(diesel));
        when(tipos.findAllById(any())).thenReturn(List.of(diesel));

        MotorReportes.Archivo a = MotorReportes.generar(new FuelPerformanceHistoryExcelExportService(rendimiento, configs, tipos),
                PeticionReporte.de(null, null, Map.of("tipo", "VEHICULO", "activoId", "5"), "ana"));

        assertEquals("rendimiento_ABC_123_Toyota.xlsx", a.nombre());
        assertEquals(Map.of("2026-03", List.of(
                "Activo | Producto | Fecha | Consumo estándar (A) | Tamaño tanque (gal) | Total tanqueado, último registro (F)"
                        + " | Kilometraje anterior (B) | Kilometraje actual (C) | Km esperadas por el combustible (H = F×A) | Km ejecutadas (D = C−B)"
                        + " | Diferencia ejecutado / esperado (D − H) | % Eficiencia (D ÷ H) | ¿Tanque lleno? | Alerta",
                "ABC-123 — Toyota | Diésel | 05/03/2026 08:30:15 | 30,00 Km/Gl | 12,00 gal | 10,00 gal | 1.000,00 km | 1.250,50 km"
                        + " | 300,00 km | 250,50 km | −49,50 km | 83,50% | N/A | SÍ *")), leer(a.contenido()));
    }

    // --- Lo común ---

    /** La estructura es la de antes, pero los colores son los del sistema. */
    @Test
    void conLosColoresDelSistema() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(generar(l -> excel.llenarOrdenesMaquinaria(l,
                List.of(new OrderWithMachineDTO(orden(1, 0), null)), Periodo.todo()))))) {
            XSSFSheet s = wb.getSheetAt(0);
            assertEquals("FF5B3FA0", color(s.getRow(0).getCell(0)), "encabezado morado");
            assertEquals("FFE6F2E6", color(s.getRow(1).getCell(2)), "estado completado en verde");
            assertEquals(1, s.getPaneInformation().getHorizontalSplitPosition(), "encabezado fijo");
        }
    }

    @Test
    void sinRegistrosSoloLosTitulos() throws Exception {
        assertEquals(1, hojas(l -> excel.llenarOrdenesMaquinaria(l, List.of(), Periodo.todo())).get("Órdenes Maquinaria").size());
        // Sin ninguna máquina no habría hojas, y Excel no abre un libro vacío.
        assertEquals(Map.of("Sin registros", List.of()), hojas(l -> excel.llenarHojasDeVidaMaquinaria(l, List.of(), Periodo.todo())));
    }

    private static String color(Cell c) {
        return ((XSSFCellStyle) c.getCellStyle()).getFillForegroundColorColor().getARGBHex();
    }

    private static MachineResponse maquina(LocalDate soat) {
        return new MachineResponse(1L, "Tractor 1", "Distrito", null, soat, "JD", null, "MOT-1", "INT-1", 1200);
    }

    private static OrderWithoutInspectionResponse orden(Integer horas, Integer minutos) {
        return new OrderWithoutInspectionResponse(1L, "Completado", F, "Arreglo",
                new UserResponse(1L, "ana", "Ana Ruiz", null, "ADMIN", null, null, null), null, null, null, "MAQ-1", horas, minutos, "Taller", null);
    }

    private static ResultDTO trabajo(boolean completo) {
        return completo ? new ResultDTO(1L, F, "Cambio", 900.0, "2 horas",
                new LaborResponse(1L, F, new BigDecimal("35000"), false, null, "Taller", "Ajuste"),
                new SparePartResponse(1L, "R-1", "Filtro", "2", new BigDecimal("12000.50"), null), new BigDecimal("47000.50"))
                : new ResultDTO(2L, F, null, null, null, null, null, BigDecimal.ZERO);
    }

    private interface Llenar {
        void en(LibroExcel libro);
    }

    private static byte[] generar(Llenar llenar) throws Exception {
        ReporteExcel r = Reporte.builder("prueba", "Prueba", ReporteExcel.FLOTA).clasico("prueba").llenando((l, p) -> llenar.en(l)).build();
        return MotorReportes.generar(r, PeticionReporte.de(null, null, Map.of(), "ana")).contenido();
    }

    private static Map<String, List<String>> hojas(Llenar llenar) throws Exception {
        return leer(generar(llenar));
    }

    /** Cada hoja con sus filas desde la primera, para que una portada o un título de más se note. */
    private static Map<String, List<String>> leer(byte[] contenido) throws Exception {
        Map<String, List<String>> hojas = new java.util.LinkedHashMap<>();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(contenido))) {
            wb.sheetIterator().forEachRemaining(s -> {
                List<String> filas = new ArrayList<>();
                for (int i = 0; i <= s.getLastRowNum(); i++) {
                    Row r = s.getRow(i);
                    List<String> celdas = new ArrayList<>();
                    for (int c = 0; r != null && c < r.getLastCellNum(); c++) {
                        Cell x = r.getCell(c);
                        celdas.add(x == null || x.getCellType() == CellType.BLANK ? "∅"
                                : x.getCellType() == CellType.NUMERIC ? "#" + x.getNumericCellValue() : x.getStringCellValue());
                    }
                    filas.add(String.join(" | ", celdas));
                }
                hojas.put(s.getSheetName(), filas);
            });
        }
        return hojas;
    }
}
