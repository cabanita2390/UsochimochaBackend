package com.app.usochicamochabackend.update.application.service;

import com.app.usochicamochabackend.common.excel.ColumnaExcel;
import com.app.usochicamochabackend.common.excel.ColumnaExcel.Estado;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.context.application.dto.MachineCurriculumDTO;
import com.app.usochicamochabackend.context.application.dto.VehicleCurriculumDTO;
import com.app.usochicamochabackend.moto.application.dto.MotoMonitoringDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithMachineDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithVehicleDTO;
import com.app.usochicamochabackend.order.application.dto.OrderWithoutInspectionResponse;
import com.app.usochicamochabackend.performance.application.dto.ResultDTO;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.update.application.dto.ConsolidateHydraulicAndMotorOilDTO;
import com.app.usochicamochabackend.vehicle.application.dto.VehicleMonitoringDTO;
import com.app.usochicamochabackend.vehicleinspection.application.dto.VehicleInspectionReportDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Descargas a Excel de flota y maquinaria (consolidados, hojas de vida, inspecciones y órdenes).
 *
 * <p>Son los reportes de siempre y hay gráficas hechas por fuera que los leen, así que su estructura
 * no se toca ({@code ReporteExcel.clasico()}): mismas hojas, mismos títulos (con sus repetidos y su
 * ortografía), mismo orden, fechas como texto y vacíos como "" o 0. Una columna nueva va al final.
 * Los colores sí son los del sistema ({@link LibroExcel}).
 */
@Slf4j
@Service
public class ExcelGenerationService {

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ---------------------------------------------------------------------
    // Consolidado de aceites de maquinaria
    // ---------------------------------------------------------------------

    public void llenarConsolidadoAceites(LibroExcel libro, List<ConsolidateHydraulicAndMotorOilDTO> datos) {
        log.info("Excel consolidado de maquinaria: {} máquinas", datos.size());
        List<ColumnaExcel<ConsolidateHydraulicAndMotorOilDTO>> cols = new ArrayList<>(List.of(
                ColumnaExcel.texto("Pertenece", d -> d.machine().belongsTo()),
                ColumnaExcel.texto("Maquina", d -> d.machine().name()),
                ColumnaExcel.general("Horometro Actual", d -> d.currentData() != null ? d.currentData().currentHourMeter() : ""),
                ColumnaExcel.texto("Último Reporte", d -> d.currentData() != null ? fecha(d.currentData().lastUpdate()) : "")));
        cols.addAll(columnasAceite(d -> d.consolidateMotorOil() == null ? null : new Aceite(
                d.consolidateMotorOil().brand() != null ? d.consolidateMotorOil().brand().getName() : "",
                d.consolidateMotorOil().quantity(), d.consolidateMotorOil().averageChangeHours(),
                d.consolidateMotorOil().dateLastUpdate(), d.consolidateMotorOil().hourMeterLastUpdate(),
                d.consolidateMotorOil().hourMeterNextUpdate(), d.consolidateMotorOil().timeLastUpdateMouths(),
                d.consolidateMotorOil().remainingHoursNextUpdateMouths(), d.consolidateMotorOil().status())));
        cols.addAll(columnasAceite(d -> d.consolidateHydraulicOil() == null ? null : new Aceite(
                d.consolidateHydraulicOil().brand() != null ? d.consolidateHydraulicOil().brand().getName() : "",
                d.consolidateHydraulicOil().quantity(), d.consolidateHydraulicOil().averageChangeHours(),
                d.consolidateHydraulicOil().dateLastUpdate(), d.consolidateHydraulicOil().hourMeterLastUpdate(),
                d.consolidateHydraulicOil().hourMeterNextUpdate(), d.consolidateHydraulicOil().timeLastUpdateMouths(),
                d.consolidateHydraulicOil().remainingHoursNextUpdateMouths(), d.consolidateHydraulicOil().status())));
        libro.tablaClasica("Consolidado de Máquinas", cols, datos);
    }

    /** Lo común del aceite de motor e hidráulico en el consolidado de maquinaria. */
    private record Aceite(String marca, Double cantidad, Integer promedioHoras, LocalDate fechaUltimo,
            Double horometroUltimo, Double horometroProximo, Double mesesDesdeUltimo, Double horasRestantes, String estado) {
    }

    /** Los títulos se repiten a propósito: primero el bloque del motor y luego el hidráulico. */
    private static <T> List<ColumnaExcel<T>> columnasAceite(Function<T, Aceite> a) {
        return List.of(
                ColumnaExcel.texto("Tipo / Marca", de(a, Aceite::marca, "")),
                ColumnaExcel.general("Cantidad (GI)", de(a, Aceite::cantidad, "")),
                ColumnaExcel.general("Promedio Cambio (Horas)", de(a, Aceite::promedioHoras, "")),
                ColumnaExcel.texto("Fecha Ultimo Cambio", de(a, x -> fecha(x.fechaUltimo()), "")),
                ColumnaExcel.general("Horómetro Último Cambio", de(a, Aceite::horometroUltimo, "")),
                ColumnaExcel.general("Horómetro Próximo Cambio", de(a, Aceite::horometroProximo, "")),
                ColumnaExcel.general("Tiempo Último Cambio (Mes)", de(a, Aceite::mesesDesdeUltimo, "")),
                ColumnaExcel.general("Restante Cambio (Horas)", de(a, Aceite::horasRestantes, "")),
                ColumnaExcel.texto("Estado Actual", de(a, Aceite::estado, ""))
                        .conEstado(t -> estadoDe(a.apply(t) == null ? null : a.apply(t).estado())));
    }

    // ---------------------------------------------------------------------
    // Consolidados de vehículos y motos
    // ---------------------------------------------------------------------

    public void llenarConsolidadoVehiculos(LibroExcel libro, List<VehicleMonitoringDTO> datos) {
        log.info("Excel consolidado de vehículos: {} registros", datos.size());
        libro.tablaClasica("Consolidado Vehículos", columnasConsolidadoKm(d -> new FilaKm(d.area(), d.placa(), d.kmActual(),
                d.diasUltimoReporte(), d.fechaUltimoReporte(), d.maintenance() == null ? null : new AceiteKm(
                        d.maintenance().brandName(), d.maintenance().quantity(), d.maintenance().intervalKm(),
                        d.maintenance().fechaUltimoCambio(), d.maintenance().kmCambio(), d.maintenance().kmProximoCambio(),
                        d.maintenance().diasDesdeUltimoCambio(), d.maintenance().kmParaProximo(),
                        d.maintenance().filtroAire(), d.maintenance().estado()))), datos);
    }

    public void llenarConsolidadoMotos(LibroExcel libro, List<MotoMonitoringDTO> datos) {
        log.info("Excel consolidado de motos: {} registros", datos.size());
        libro.tablaClasica("Consolidado Motos", columnasConsolidadoKm(d -> new FilaKm(d.departamento(), d.placa(), d.kmActual(),
                d.diasUltimoReporte(), d.fechaUltimoReporte(), d.oil() == null ? null : new AceiteKm(
                        d.oil().brandName(), d.oil().quantity(), d.oil().intervalKm(), d.oil().fechaUltimoCambio(),
                        d.oil().kmCambio(), d.oil().kmProximoCambio(), d.oil().diasDesdeUltimoCambio(),
                        d.oil().kmParaProximo(), d.oil().filtroAire(), d.oil().estado()))), datos);
    }

    private record FilaKm(String area, String placa, Number km, Number diasSinReporte, LocalDateTime ultimoReporte, AceiteKm aceite) {
    }

    private record AceiteKm(String marca, Number cantidad, Number intervalo, LocalDate fechaUltimo, Number kmCambio,
            Number kmProximo, Number diasDesde, Number kmRestantes, Boolean filtroAire, String estado) {
    }

    private static <T> List<ColumnaExcel<T>> columnasConsolidadoKm(Function<T, FilaKm> f) {
        Function<T, AceiteKm> a = t -> f.apply(t).aceite();
        return List.of(
                ColumnaExcel.texto("Pertenece a", t -> vacio(f.apply(t).area())),
                ColumnaExcel.texto("Placa", t -> vacio(f.apply(t).placa())),
                ColumnaExcel.general("Km Actual", t -> cero(f.apply(t).km())),
                ColumnaExcel.general("Días sin Reporte", (T t) -> cero(f.apply(t).diasSinReporte()))
                        .conEstado(t -> diasSinReporte(f.apply(t).diasSinReporte())),
                ColumnaExcel.texto("Fecha Último Reporte", t -> fecha(f.apply(t).ultimoReporte())),
                ColumnaExcel.texto("Marca", de(a, x -> vacio(x.marca()), "")),
                ColumnaExcel.general("Cant.", de(a, x -> cero(x.cantidad()), 0)),
                ColumnaExcel.general("Intervalo", de(a, x -> cero(x.intervalo()), 0)),
                ColumnaExcel.texto("Fecha Últ. Cambio", de(a, x -> fecha(x.fechaUltimo()), "")),
                ColumnaExcel.general("Km Últ. Cambio", de(a, x -> cero(x.kmCambio()), 0)),
                ColumnaExcel.general("Próximo Cambio", de(a, x -> cero(x.kmProximo()), 0)),
                ColumnaExcel.general("Días desde Cambio", de(a, x -> cero(x.diasDesde()), 0)),
                ColumnaExcel.general("Km Restantes", de(a, x -> cero(x.kmRestantes()), 0)),
                ColumnaExcel.texto("Filtro Aire", de(a, x -> siNo(x.filtroAire()), "")),
                ColumnaExcel.texto("Estado", de(a, x -> vacio(x.estado()), ""))
                        .conEstado(t -> estadoDe(a.apply(t) == null ? null : a.apply(t).estado())));
    }

    // ---------------------------------------------------------------------
    // Hojas de vida (una hoja por máquina o vehículo)
    // ---------------------------------------------------------------------

    public void llenarHojasDeVidaMaquinaria(LibroExcel libro, List<MachineCurriculumDTO> hojas, Periodo periodo) {
        log.info("Excel de hojas de vida de {} máquinas", hojas.size());
        List<ColumnaExcel<MachineCurriculumDTO>> ficha = List.of(
                ColumnaExcel.texto("Equipo", h -> h.machine().name()),
                ColumnaExcel.texto("N Interno de identificacion", h -> h.machine().numInterIdentification()),
                ColumnaExcel.texto("Modelo", h -> h.machine().model()),
                ColumnaExcel.texto("Numero de Motor", h -> h.machine().numEngine()),
                ColumnaExcel.texto("Vigencia soat", h -> fecha(h.machine().soat())),
                ColumnaExcel.texto("Vigencia runt", h -> fecha(h.machine().runt())));
        List<ColumnaExcel<Trabajo>> trabajos = columnasTrabajo(null, "Fecha", "Horometro", "Descripcion", "REF", "Nombre",
                "Cantidad", "Valor", "Mecanico de planta", "Contratista", "Tiempo empleado", "Valor", "Valor total",
                "Descripcion mano de obre");
        for (MachineCurriculumDTO h : hojas) {
            hojaDeVida(libro, h.machine().name(), ficha, h, trabajos, h.inspections().stream()
                    .filter(i -> periodo.contiene(i.dateStamp()))
                    .flatMap(i -> i.results().stream().map(r -> new Trabajo(i.dateStamp(), i.hourMeter(), r)))
                    .toList());
        }
    }

    public void llenarHojasDeVidaVehiculos(LibroExcel libro, List<VehicleCurriculumDTO> hojas, Periodo periodo) {
        log.info("Excel de hojas de vida de {} vehículos o motos", hojas.size());
        List<ColumnaExcel<VehicleCurriculumDTO>> ficha = List.of(
                ColumnaExcel.texto("Placa", h -> vacio(h.vehicle().placa())),
                ColumnaExcel.texto("Marca", h -> vacio(h.vehicle().marca())),
                ColumnaExcel.texto("Tipo", h -> vacio(h.vehicle().tipoVehiculo())),
                ColumnaExcel.general("Km Actual", h -> cero(h.vehicle().kilometrajeActual())),
                ColumnaExcel.texto("Área", h -> vacio(h.vehicle().belongsTo())),
                ColumnaExcel.texto("Ubicación", h -> vacio(h.vehicle().ubicacionBase())));
        List<ColumnaExcel<Trabajo>> trabajos = columnasTrabajo("", "Fecha", "Kilómetro", "Descripción", "REF",
                "Nombre repuesto", "Cantidad", "Valor repuesto", "Mecánico de planta", "Contratista", "Tiempo empleado",
                "Valor mano de obra", "Valor total", "Observaciones");
        for (VehicleCurriculumDTO h : hojas) {
            hojaDeVida(libro, h.vehicle().placa() != null ? h.vehicle().placa() : "SIN_PLACA", ficha, h, trabajos,
                    h.results().stream()
                            .filter(r -> periodo.contiene(r.date()))
                            .map(r -> new Trabajo(r.date(), r.hourMeter() != null ? r.hourMeter() : Double.valueOf(0), r))
                            .toList());
        }
    }

    /** La ficha en las filas 1 y 2, dos filas en blanco y los trabajos desde la 5. */
    private static <H> void hojaDeVida(LibroExcel libro, String nombre, List<ColumnaExcel<H>> ficha, H hoja,
            List<ColumnaExcel<Trabajo>> columnas, List<Trabajo> trabajos) {
        libro.hojaClasica(nombre).tabla(ficha, List.of(hoja)).saltar(2).tabla(columnas, trabajos).terminar();
    }

    /** Un trabajo de la hoja de vida: el resultado de una orden, con la fecha y el horómetro/km. */
    private record Trabajo(LocalDateTime fecha, Double medida, ResultDTO r) {
    }

    /**
     * Los mismos 13 datos en maquinaria y vehículos; cambian los títulos y cómo queda un texto que falta
     * (en blanco en maquinaria, "" en vehículos). Los valores en pesos van como texto.
     */
    private static List<ColumnaExcel<Trabajo>> columnasTrabajo(String siFalta, String... t) {
        return List.of(
                ColumnaExcel.texto(t[0], f -> fecha(f.fecha())),
                ColumnaExcel.general(t[1], Trabajo::medida),
                ColumnaExcel.texto(t[2], f -> o(f.r().description(), siFalta)),
                ColumnaExcel.texto(t[3], f -> f.r().sparePart() != null ? f.r().sparePart().ref() : ""),
                ColumnaExcel.texto(t[4], f -> f.r().sparePart() != null ? f.r().sparePart().name() : ""),
                ColumnaExcel.general(t[5], f -> f.r().sparePart() != null ? f.r().sparePart().quantity() : ""),
                ColumnaExcel.general(t[6], f -> f.r().sparePart() != null ? comoTexto(f.r().sparePart().price()) : ""),
                ColumnaExcel.texto(t[7], f -> f.r().labor() != null && f.r().labor().user() != null
                        ? f.r().labor().user().getFullName() : ""),
                ColumnaExcel.texto(t[8], f -> f.r().labor() != null ? f.r().labor().contractor() : ""),
                ColumnaExcel.texto(t[9], f -> o(f.r().timeSpent(), siFalta)),
                ColumnaExcel.general(t[10], f -> f.r().labor() != null ? comoTexto(f.r().labor().price()) : ""),
                ColumnaExcel.general(t[11], f -> comoTexto(f.r().totalPrice())),
                ColumnaExcel.texto(t[12], f -> f.r().labor() != null ? o(f.r().labor().observations(), siFalta) : ""));
    }

    // ---------------------------------------------------------------------
    // Inspecciones
    // ---------------------------------------------------------------------

    public void llenarInspeccionesMaquinaria(LibroExcel libro, List<InspectionEntity> todas, Periodo periodo) {
        List<InspectionEntity> inspecciones = todas.stream().filter(i -> periodo.contiene(i.getDateStamp())).toList();
        log.info("Excel de inspecciones de maquinaria: {} de {}", inspecciones.size(), todas.size());
        libro.tablaClasica("Inspecciones", List.of(
                // El mes en el idioma del servidor, como siempre salió.
                ColumnaExcel.texto("Mes", i -> i.getDateStamp() == null ? ""
                        : i.getDateStamp().getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault())),
                ColumnaExcel.texto("Marca Temporal", i -> fecha(i.getDateStamp())),
                ColumnaExcel.texto("Maquina", i -> i.getMachine() != null ? i.getMachine().getName() : ""),
                ColumnaExcel.general("Horometro", i -> comoTexto(i.getHourMeter())),
                revision("Fugas en el Sistema", InspectionEntity::getLeakStatus),
                revision("Sistema de Frenos", InspectionEntity::getBrakeStatus),
                revision("Estado de Correas y Poleas", InspectionEntity::getBeltsPulleysStatus),
                revision("Estado de Llantas y/o Carriles", InspectionEntity::getTireLanesStatus),
                revision("Sistema de Encendido", InspectionEntity::getCarIgnitionStatus),
                revision("Sistema Eléctrico", InspectionEntity::getElectricalStatus),
                revision("Sistema Mecánico", InspectionEntity::getMechanicalStatus),
                revision("Nivel de Temperatura", InspectionEntity::getTemperatureStatus),
                revision("Nivel de Aceite", InspectionEntity::getOilStatus),
                revision("Nivel de Hidraulico", InspectionEntity::getHydraulicStatus),
                revision("Nivel de Refrigerante", InspectionEntity::getCoolantStatus),
                revision("Estado Estructural en General", InspectionEntity::getStructuralStatus),
                ColumnaExcel.texto("Vigencia EXTINTOR", i -> vacio(i.getExpirationDateFireExtinguisher())),
                ColumnaExcel.texto("Observaciones", i -> vacio(i.getObservations())),
                ColumnaExcel.texto("Engrasado", i -> vacio(i.getGreasingAction())),
                ColumnaExcel.texto("Observaciones Engrasado", i -> vacio(i.getGreasingObservations())),
                ColumnaExcel.texto("Responsable Inspección", i -> i.getUser() != null ? i.getUser().getFullName() : "")),
                inspecciones);
    }

    public void llenarInspeccionesVehiculos(LibroExcel libro, List<VehicleInspectionReportDTO> todas, Periodo periodo) {
        List<VehicleInspectionReportDTO> inspecciones = todas.stream().filter(i -> periodo.contiene(i.fechaRegistro())).toList();
        log.info("Excel de inspecciones de vehículos o motos: {} de {}", inspecciones.size(), todas.size());
        libro.tablaClasica("Inspecciones", List.of(
                ColumnaExcel.texto("Fecha Registro", d -> fecha(d.fechaRegistro())),
                ColumnaExcel.texto("Placa", d -> vacio(d.placa())),
                ColumnaExcel.texto("Marca", d -> vacio(d.marca())),
                ColumnaExcel.texto("Tipo Vehículo", d -> vacio(d.tipoVehiculo())),
                ColumnaExcel.texto("Área", d -> vacio(d.areaOrganizacional())),
                ColumnaExcel.texto("Ubicación", d -> vacio(d.ubicacion())),
                ColumnaExcel.texto("Responsable", d -> vacio(d.responsable())),
                ColumnaExcel.general("Kilometraje", d -> cero(d.kilometraje())),
                siNoCol("Aprobado Ruta", VehicleInspectionReportDTO::aprobadoRuta),
                revision("Nivel Aceite", VehicleInspectionReportDTO::nivelAceite),
                revision("Nivel Refrigerante", VehicleInspectionReportDTO::nivelRefrigerante),
                revision("Nivel Frenos", VehicleInspectionReportDTO::nivelFrenos),
                revision("Estado Llantas", VehicleInspectionReportDTO::estadoLlantas),
                revision("Luces", VehicleInspectionReportDTO::lucesGeneral),
                revision("Estado Visual", VehicleInspectionReportDTO::estadoVisual),
                revision("Limpieza", VehicleInspectionReportDTO::limpiezaGeneral),
                revision("Check SOAT", VehicleInspectionReportDTO::checkSoat),
                revision("Check Tecnomecánica", VehicleInspectionReportDTO::checkTecno),
                revision("Check Extintor", VehicleInspectionReportDTO::checkExtintor),
                siNoCol("Botiquín", VehicleInspectionReportDTO::tieneBotiquin),
                siNoCol("Señalización", VehicleInspectionReportDTO::tieneSeñalizacion),
                siNoCol("Líneas Emergencia", VehicleInspectionReportDTO::tieneLineasEmergencia),
                ColumnaExcel.texto("Llanta Repuesto", d -> vacio(d.tieneLlantaRepuesto())),
                ColumnaExcel.texto("Gato Hidráulico", d -> vacio(d.tieneGatoHidraulico())),
                siNoCol("Salud Física", VehicleInspectionReportDTO::saludFisica),
                siNoCol("Salud Mental", VehicleInspectionReportDTO::saludMental),
                siNoCol("Sobriedad", VehicleInspectionReportDTO::sobrio),
                // Aquí lo malo es el "Sí": consume medicamentos que afectan los sentidos.
                siNoCol("Medicamentos", VehicleInspectionReportDTO::medicamentos, false),
                siNoCol("Condición para Conducir", VehicleInspectionReportDTO::condicionParaConducir),
                siNoCol("Consciente Responsabilidad", VehicleInspectionReportDTO::conscienteResponsabilidad),
                ColumnaExcel.texto("Mecánico de Planta", d -> vacio(d.mechanicName())),
                ColumnaExcel.texto("Contratista", d -> vacio(d.contractorName())),
                ColumnaExcel.texto("Tiempo Empleado", d -> vacio(d.timeSpent())),
                ColumnaExcel.texto("Observaciones", d -> vacio(d.observacionesFinales())),
                // Posterior al formato original: de última, para no correr las demás.
                revision("Licencia", VehicleInspectionReportDTO::checkLicencia)), inspecciones);
    }

    // ---------------------------------------------------------------------
    // Órdenes de trabajo
    // ---------------------------------------------------------------------

    public void llenarOrdenesMaquinaria(LibroExcel libro, List<OrderWithMachineDTO> todas, Periodo periodo) {
        List<OrderWithMachineDTO> ordenes = todas.stream().filter(o -> o.order() != null && periodo.contiene(o.order().date())).toList();
        log.info("Excel de órdenes de maquinaria: {} de {}", ordenes.size(), todas.size());
        List<ColumnaExcel<OrderWithMachineDTO>> cols = new ArrayList<>(columnasOrden(OrderWithMachineDTO::order));
        cols.addAll(5, List.of(
                ColumnaExcel.texto("Máquina", o -> o.machine() != null ? vacio(o.machine().name()) : ""),
                ColumnaExcel.texto("Área", o -> o.machine() != null ? vacio(o.machine().belongsTo()) : "")));
        libro.tablaClasica("Órdenes Maquinaria", cols, ordenes);
    }

    /** Órdenes de vehículos y de motos: la hoja siempre se llamó igual en los dos. */
    public void llenarOrdenesVehiculos(LibroExcel libro, List<OrderWithVehicleDTO> todas, Periodo periodo) {
        List<OrderWithVehicleDTO> ordenes = todas.stream().filter(o -> o.order() != null && periodo.contiene(o.order().date())).toList();
        log.info("Excel de órdenes de vehículos o motos: {} de {}", ordenes.size(), todas.size());
        List<ColumnaExcel<OrderWithVehicleDTO>> cols = new ArrayList<>(columnasOrden(OrderWithVehicleDTO::order));
        cols.addAll(5, List.of(
                ColumnaExcel.texto("Placa", o -> o.vehicle() != null ? vacio(o.vehicle().placa()) : ""),
                ColumnaExcel.texto("Marca", o -> o.vehicle() != null ? vacio(o.vehicle().marca()) : ""),
                ColumnaExcel.texto("Tipo Vehículo", o -> o.vehicle() != null ? vacio(o.vehicle().tipoVehiculo()) : ""),
                ColumnaExcel.texto("Fecha Inspección", o -> o.vehicle() != null ? fecha(o.vehicle().fechaInspeccion()) : "")));
        libro.tablaClasica("Órdenes Vehículos", cols, ordenes);
    }

    /** Lo común de las órdenes; la máquina o el vehículo va después de "Asignado por". */
    private static <T> List<ColumnaExcel<T>> columnasOrden(Function<T, OrderWithoutInspectionResponse> o) {
        return List.of(
                ColumnaExcel.texto("Consecutivo", t -> vacio(o.apply(t).consecutive())),
                ColumnaExcel.texto("Fecha", t -> fecha(o.apply(t).date())),
                ColumnaExcel.texto("Estado", (T t) -> vacio(o.apply(t).status())).conEstado(t -> estadoDe(o.apply(t).status())),
                ColumnaExcel.texto("Descripción", t -> vacio(o.apply(t).description())),
                ColumnaExcel.texto("Asignado por", t -> o.apply(t).assignerUser() != null ? o.apply(t).assignerUser().fullName() : ""),
                ColumnaExcel.texto("Proveedor Repuesto", t -> vacio(o.apply(t).suppliers())),
                ColumnaExcel.texto("Tiempo", t -> tiempoEjecucion(o.apply(t))));
    }

    // ---------------------------------------------------------------------
    // Auxiliares
    // ---------------------------------------------------------------------

    /** "2h 30m" desde las horas y minutos de la orden, el texto que ya traiga, o "—" si no hay. */
    static String tiempoEjecucion(OrderWithoutInspectionResponse o) {
        if (o.timeSpent() != null && !o.timeSpent().isBlank()) {
            return o.timeSpent();
        }
        int h = o.hoursSpent() != null ? o.hoursSpent() : 0;
        int m = o.minutesSpent() != null ? o.minutesSpent() : 0;
        if (h == 0 && m == 0) {
            return "—";
        }
        return h == 0 ? m + "m" : m == 0 ? h + "h" : h + "h " + m + "m";
    }

    /** El dato de una parte que puede faltar (el aceite de una máquina que nunca lo ha cambiado). */
    private static <T, P> Function<T, Object> de(Function<T, P> parte, Function<P, Object> dato, Object siFalta) {
        return t -> {
            P p = parte.apply(t);
            return p == null ? siFalta : dato.apply(p);
        };
    }

    /** Una revisión de la inspección, con color según lo que diga (bueno / regular / malo). */
    private static <T> ColumnaExcel<T> revision(String titulo, Function<T, String> valor) {
        return ColumnaExcel.texto(titulo, (T t) -> vacio(valor.apply(t))).conEstado(t -> estadoDe(valor.apply(t)));
    }

    /** Sí/No donde lo bueno es el "Sí": el "No" sale en rojo. */
    private static <T> ColumnaExcel<T> siNoCol(String titulo, Function<T, Boolean> valor) {
        return siNoCol(titulo, valor, true);
    }

    /** Sí/No con la respuesta buena de la pregunta: la otra sale en rojo. */
    static <T> ColumnaExcel<T> siNoCol(String titulo, Function<T, Boolean> valor, boolean siEsBueno) {
        return ColumnaExcel.texto(titulo, (T t) -> siNo(valor.apply(t)))
                .conEstado(t -> valor.apply(t) == null || valor.apply(t) == siEsBueno ? null : Estado.MAL);
    }

    /**
     * Color según el texto que guarda el sistema: vencido, malo, no aprobado → rojo; próximo, regular
     * → amarillo; bueno, al día, cerrada → verde. Lo que no se reconoce queda sin color.
     */
    static Estado estadoDe(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String t = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(ES).trim();
        if (t.contains("venc") || t.equals("malo") || t.equals("mal") || t.contains("critic") || t.contains("no cumple")
                || t.contains("deficiente") || t.equals("bajo") || t.contains("fuga") && !t.contains("sin")) {
            return Estado.MAL;
        }
        if (t.contains("prox") || t.contains("regular") || t.contains("pendiente") || t.contains("proceso")
                || t.contains("asignad") || t.contains("revis")) {
            return Estado.ALERTA;
        }
        if (t.equals("bueno") || t.equals("buena") || t.equals("ok") || t.contains("al dia") || t.contains("vigente")
                || t.contains("cerrad") || t.contains("completad") || t.contains("finaliz") || t.equals("cumple")
                || t.equals("normal") || t.equals("adecuado") || t.startsWith("sin ")) {
            return Estado.OK;
        }
        return null;
    }

    private static Estado diasSinReporte(Number dias) {
        if (dias == null) {
            return null;
        }
        return dias.longValue() > 30 ? Estado.MAL : dias.longValue() > 7 ? Estado.ALERTA : null;
    }

    private static String fecha(LocalDate d) {
        return d == null ? "" : d.format(FECHA);
    }

    private static String fecha(LocalDateTime d) {
        return d == null ? "" : d.format(FECHA_HORA);
    }

    private static String siNo(Boolean b) {
        return b == null ? "" : b ? "Sí" : "No";
    }

    private static String vacio(String s) {
        return s == null ? "" : s;
    }

    private static String o(String s, String siFalta) {
        return s == null ? siFalta : s;
    }

    private static Number cero(Number n) {
        return n == null ? 0 : n;
    }

    private static String comoTexto(Object v) {
        return v == null ? "" : v.toString();
    }
}
