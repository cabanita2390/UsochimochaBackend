package com.app.usochicamochabackend.order.application.service;

import com.app.usochicamochabackend.order.application.dto.PendienteOrdenResponse;
import com.app.usochicamochabackend.order.application.port.GetPendientesOrdenUseCase;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import com.app.usochicamochabackend.order.infrastructure.repository.OrderRepository;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.HallazgoSeguimientoRepository;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleDocumentosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleElementosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleMecanicoEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspDetalleDocumentosRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspDetalleElementosRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspDetalleMecanicoRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspPreOperativaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * «Pendientes» de Órdenes de trabajo: lo que está mal en máquinas, vehículos, motos y estaciones y todavía no tiene
 * orden, en una sola lista.
 *
 * <p>De la flota cuenta la última inspección de cada activo. Un área deja de estar pendiente cuando la inspección
 * siguiente la trae bien, cuando esa inspección ya tuvo una orden para el área o mientras haya una sin ejecutar de una
 * inspección anterior. El área de una orden está en su descripción ({@code Origen|Área|Estado|Detalle|Asignado}) con el
 * título de la columna de la web: los títulos de aquí son los mismos de {@code config/table-definitions}.
 */
@Service
@RequiredArgsConstructor
public class PendientesOrdenService implements GetPendientesOrdenUseCase {

    static final String MALO = "MALO";
    static final String REGULAR = "REGULAR";
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");

    private final InspectionRepository inspectionRepository;
    private final InspPreOperativaRepository vehiculoInspeccionRepository;
    private final InspDetalleMecanicoRepository mecanicoRepository;
    private final InspDetalleDocumentosRepository documentosRepository;
    private final InspDetalleElementosRepository elementosRepository;
    private final OrderRepository orderRepository;
    private final HallazgoSeguimientoRepository hallazgoRepository;

    /** Un área de una inspección y cómo se reportó. */
    private record Area(String titulo, String estado) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<PendienteOrdenResponse> pendientes() {
        List<OrderEntity> sinEjecutar = orderRepository.segunEjecutada(false);
        return Stream.of(maquinas(sinEjecutar), vehiculos(sinEjecutar), estaciones())
                .flatMap(List::stream)
                .sorted(Comparator.comparing((PendienteOrdenResponse p) -> MALO.equals(p.nivel()) ? 0 : 1)
                        .thenComparing(PendienteOrdenResponse::fecha, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(PendienteOrdenResponse::clave))
                .toList();
    }

    private List<PendienteOrdenResponse> maquinas(List<OrderEntity> sinEjecutar) {
        List<InspectionEntity> ultimas = unaPorActivo(inspectionRepository.findUltimasPorMaquinaActiva(),
                i -> i.getMachine().getId());
        if (ultimas.isEmpty()) {
            return List.of();
        }
        List<Long> ids = ultimas.stream().map(InspectionEntity::getId).toList();
        Set<String> conOrden = areasConOrden(
                Stream.concat(sinEjecutar.stream(), orderRepository.findAllByInspection_IdIn(ids).stream())
                        .filter(o -> o.getInspection() != null && o.getInspection().getMachine() != null),
                o -> o.getInspection().getMachine().getId());
        List<PendienteOrdenResponse> filas = new ArrayList<>();
        for (InspectionEntity i : ultimas) {
            var m = i.getMachine();
            for (Area a : areasDeMaquina(i)) {
                String nivel = nivel(a.estado());
                if (nivel == null || conOrden.contains(clave(m.getId(), a.titulo()))) {
                    continue;
                }
                filas.add(new PendienteOrdenResponse("MAQUINARIA-" + i.getId() + "-" + a.titulo(), "MAQUINARIA",
                        unir(" ", m.getName(), m.getModel()), unir(" · ", m.getNumInterIdentification(), m.getBrand()),
                        a.titulo(), a.estado(), nivel, i.getDateStamp(),
                        i.getUser() == null ? null : i.getUser().getFullName(), i.getObservations(), i.getId(),
                        Boolean.TRUE.equals(i.getUnexpected()), null));
            }
        }
        return filas;
    }

    private static List<Area> areasDeMaquina(InspectionEntity i) {
        return List.of(
                new Area("Fugas Sistema", i.getLeakStatus()),
                new Area("Sistema Frenos", i.getBrakeStatus()),
                new Area("Correas y Poleas", i.getBeltsPulleysStatus()),
                new Area("Llantas/ Carriles", i.getTireLanesStatus()),
                new Area("Sistema Encendido", i.getCarIgnitionStatus()),
                new Area("Sistema Eléctrico", i.getElectricalStatus()),
                new Area("Sistema Mecánico", i.getMechanicalStatus()),
                new Area("Nivel Temperatura", i.getTemperatureStatus()),
                new Area("Nivel Aceite", i.getOilStatus()),
                new Area("Nivel Hidráulico", i.getHydraulicStatus()),
                new Area("Nivel Refrigerante", i.getCoolantStatus()),
                new Area("Estado Estructural", i.getStructuralStatus()),
                new Area("Vigencia Extintor", estadoExtintor(i.getExpirationDateFireExtinguisher(), LocalDate.now(ZONA))));
    }

    private List<PendienteOrdenResponse> vehiculos(List<OrderEntity> sinEjecutar) {
        List<InspPreOperativaEntity> ultimas = unaPorActivo(vehiculoInspeccionRepository.findUltimasDeVehiculosActivos(),
                InspPreOperativaEntity::getIdVehiculo);
        if (ultimas.isEmpty()) {
            return List.of();
        }
        List<Long> ids = ultimas.stream().map(InspPreOperativaEntity::getIdInspeccion).toList();
        Set<String> conOrden = areasConOrden(
                Stream.concat(sinEjecutar.stream(), orderRepository.findAllByVehicleInspectionIds(ids).stream())
                        .filter(o -> o.getVehicleInspection() != null),
                o -> o.getVehicleInspection().getIdVehiculo());
        var mecanicos = porInspeccion(mecanicoRepository.findByIdInspeccionIn(ids), InspDetalleMecanicoEntity::getIdInspeccion);
        var documentos = porInspeccion(documentosRepository.findByIdInspeccionIn(ids), InspDetalleDocumentosEntity::getIdInspeccion);
        var elementos = porInspeccion(elementosRepository.findByIdInspeccionIn(ids), InspDetalleElementosEntity::getIdInspeccion);
        List<PendienteOrdenResponse> filas = new ArrayList<>();
        for (InspPreOperativaEntity i : ultimas) {
            VehicleEntity v = i.getVehiculo();
            String tipo = v.getTipoVehiculo() == null ? null : v.getTipoVehiculo().getNombreTipo();
            boolean moto = tipo != null && tipo.toUpperCase(Locale.ROOT).contains("MOTO");
            String modulo = moto ? "MOTO" : "VEHICULO";
            for (Area a : areasDeVehiculo(moto, mecanicos.get(i.getIdInspeccion()), documentos.get(i.getIdInspeccion()),
                    elementos.get(i.getIdInspeccion()))) {
                String nivel = nivel(a.estado());
                if (nivel == null || conOrden.contains(clave(i.getIdVehiculo(), a.titulo()))) {
                    continue;
                }
                filas.add(new PendienteOrdenResponse(modulo + "-" + i.getIdInspeccion() + "-" + a.titulo(), modulo,
                        v.getPlaca(), unir(" · ", v.getMarca() == null ? null : v.getMarca().getDescripcion(), tipo),
                        a.titulo(), a.estado(), nivel, i.getFechaRegistro(), i.getLoginUser(),
                        i.getObservacionesFinales(), i.getIdInspeccion(), null, null));
            }
        }
        return filas;
    }

    /** Las preguntas de salud del conductor no van: no son algo que arregle una orden de trabajo. */
    private static List<Area> areasDeVehiculo(boolean moto, InspDetalleMecanicoEntity mecanico,
            InspDetalleDocumentosEntity documentos, InspDetalleElementosEntity elementos) {
        List<Area> areas = new ArrayList<>();
        // La inspección de moto pregunta menos, y con otros títulos (reportMotoColumns en la web).
        if (mecanico != null && moto) {
            areas.add(new Area("Nivel de Aceite", mecanico.getNivelAceite()));
            areas.add(new Area("Estado de Llantas", mecanico.getEstadoLlantas()));
            areas.add(new Area("Estado de Luces", mecanico.getLucesGeneral()));
            areas.add(new Area("Estado ACTUAL", mecanico.getEstadoVisual()));
        } else if (mecanico != null) {
            areas.add(new Area("Aceite", mecanico.getNivelAceite()));
            areas.add(new Area("Refrigerante", mecanico.getNivelRefrigerante()));
            areas.add(new Area("Líquido frenos", mecanico.getNivelFrenos()));
            areas.add(new Area("Llantas / aire", mecanico.getEstadoLlantas()));
            areas.add(new Area("Luces", mecanico.getLucesGeneral()));
            areas.add(new Area("Visual (pintura, golpes)", mecanico.getEstadoVisual()));
            areas.add(new Area("Limpieza general", mecanico.getLimpiezaGeneral()));
        }
        if (documentos != null) {
            areas.add(new Area(moto ? "DOCUMENTACIÓN  SOAT" : "SOAT", documentos.getCheckSoat()));
            areas.add(new Area(moto ? "DOCUMENTACIÓN  TECNICOMECÁNICA" : "Tecnomecánica", documentos.getCheckTecno()));
            if (!moto) {
                areas.add(new Area("Extintor", documentos.getCheckExtintor()));
            }
        }
        if (elementos != null && !moto) {
            areas.add(new Area("Botiquín", siNo(elementos.getTieneBotiquin())));
            areas.add(new Area("Señalización (conos)", siNo(elementos.getTieneSeñalizacion())));
            areas.add(new Area("Líneas emergencia", siNo(elementos.getTieneLineasEmergencia())));
            areas.add(new Area("Llanta repuesto", elementos.getTieneLlantaRepuesto()));
            areas.add(new Area("Gato / cruceta", elementos.getTieneGatoHidraulico()));
        }
        return areas;
    }

    private List<PendienteOrdenResponse> estaciones() {
        return hallazgoRepository.sinAtender().stream().map(h -> {
            EjecucionEntity e = h.getEjecucion();
            boolean malo = "REQUIERE_INTERVENCION".equals(e.getResultado());
            var d = e.getDisciplina();
            return new PendienteOrdenResponse("ESTACION-" + e.getId(), "ESTACION", e.getEstacion().getNombre(),
                    d.getNombre() != null ? d.getNombre() : d.getCodigo(),
                    e.getActividad() != null ? e.getActividad().getNombre() : e.getDescripcionLibre(),
                    malo ? "Requiere intervención" : "Con hallazgos", malo ? MALO : REGULAR, e.getFecha().atStartOfDay(),
                    e.getUsuario() == null ? null : e.getUsuario().getFullName(), e.getObservaciones(),
                    null, null, e.getId());
        }).toList();
    }

    // ---------------------------------------------------------------------

    /** Las consultas traen dos si coinciden en la fecha: la primera es la registrada de última. */
    private static <T> List<T> unaPorActivo(List<T> inspecciones, Function<T, Object> activo) {
        Map<Object, T> una = new LinkedHashMap<>();
        inspecciones.forEach(i -> una.putIfAbsent(activo.apply(i), i));
        return List.copyOf(una.values());
    }

    private static <T> Map<Long, T> porInspeccion(List<T> detalles, Function<T, Long> inspeccion) {
        return detalles.stream().collect(Collectors.toMap(inspeccion, Function.identity(), (a, b) -> a));
    }

    private static Set<String> areasConOrden(Stream<OrderEntity> ordenes, Function<OrderEntity, Object> activo) {
        return ordenes.filter(o -> areaDe(o.getDescription()) != null)
                .map(o -> clave(activo.apply(o), areaDe(o.getDescription())))
                .collect(Collectors.toSet());
    }

    /** El área de una orden según su descripción; null si es de texto libre. */
    static String areaDe(String descripcion) {
        return descripcion == null || !descripcion.contains("|") ? null : descripcion.split("\\|", -1)[1];
    }

    static String clave(Object activoId, String area) {
        return activoId + "-" + sinTildes(area).replaceAll("[^a-z0-9]+", "");
    }

    private static String sinTildes(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    /** La misma regla de color de la web ({@code utils/claseEstado.js}); null = está bien o no se sabe. */
    static String nivel(String estado) {
        String s = sinTildes(estado);
        if (s.equals("no")) {
            return MALO;
        }
        if (s.isEmpty() || s.equals("si") || s.equals("n/a") || s.equals("na")
                || Stream.of("optimo", "optima", "vigente", "bueno", "excelente").anyMatch(s::contains) || s.equals("ok")) {
            return null;
        }
        if (Stream.of("regular", "proximo", "medio").anyMatch(s::contains)) {
            return REGULAR;
        }
        return s.contains("malo") || s.contains("vencido") || (s.contains("cambio") && !s.contains("sin cambio"))
                ? MALO : null;
    }

    /** Vence al final de su mes ("2026-12") o en su día: vencido es Malo y a dos meses o menos, Regular. */
    static String estadoExtintor(String vence, LocalDate hoy) {
        if (vence == null || vence.isBlank()) {
            return null;
        }
        try {
            String s = vence.trim();
            LocalDate fecha = s.length() >= 10 ? LocalDate.parse(s.substring(0, 10)) : YearMonth.parse(s).atEndOfMonth();
            return fecha.isBefore(hoy) ? "Malo" : fecha.isAfter(hoy.plusMonths(2)) ? "Óptimo" : "Regular";
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String siNo(Boolean tiene) {
        return tiene == null ? null : tiene ? "Sí" : "No";
    }

    private static String unir(String separador, String... partes) {
        return Stream.of(partes).filter(p -> p != null && !p.isBlank()).collect(Collectors.joining(separador));
    }
}
