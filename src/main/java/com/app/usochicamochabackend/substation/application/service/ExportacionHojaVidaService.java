package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.excel.ColumnaExcel;
import com.app.usochicamochabackend.common.excel.FormatoF18;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoFila;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaProximoCambio;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaVisitaResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.SubsistemaEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.SubsistemaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Los dos Excel de la hoja de vida (V55), con el motor único:
 * <ul>
 *   <li><b>Sistema</b>: portada, hoja «Equipos» (la tabla de la web) y una hoja por equipo con los
 *   cuatro bloques del F18 en el estilo de todas las descargas.</li>
 *   <li><b>F18-P01-M</b>: una hoja por estación igual al Excel de referencia ({@link FormatoF18}).</li>
 * </ul>
 * Los dos salen de lo mismo que muestra la web: la hoja de vida que arma {@link SubstationHojaVidaService}.
 */
@Service
@RequiredArgsConstructor
public class ExportacionHojaVidaService {

    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Todas las visitas del año de un equipo (una hoja no se pagina). */

    private final SubstationHojaVidaService hojaVida;
    private final DisciplinaRepository disciplinaRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final SubsistemaRepository subsistemaRepository;
    private final EstacionRepository estacionRepository;
    private final EquipoRepository equipoRepository;
    private final CalendarioMantenimiento calendario;
    private final com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase tiposEquipo;
    private final com.app.usochicamochabackend.substation.application.port.SubstationPiezasEquipoUseCase piezasEquipo;

    /** Filtros pedidos: estación (obligatoria), disciplina (la primera con equipos si no viene), año (el actual) y equipo (opcional). */
    record Pedido(Long estacionId, String disciplina, String disciplinaNombre, int anio, Long equipoId) {
    }

    Pedido pedido(PeticionReporte p) {
        Long estacionId = p.filtroLong("estacionId");
        if (estacionId == null) {
            throw new BadRequestException("Elija la estación");
        }
        // Sin disciplina: la primera que usa equipos, según el orden de mant_disciplina (nunca un código escrito aquí).
        String disciplina = p.filtro("disciplina") != null ? p.filtro("disciplina")
                : disciplinaRepository.findAllByOrderByOrdenAscCodigoAsc().stream()
                        .filter(d -> Boolean.TRUE.equals(d.getUsaEquipos()))
                        .map(com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity::getCodigo)
                        .findFirst()
                        .orElseThrow(() -> new BadRequestException("Elija la disciplina"));
        String nombre = disciplinaRepository.findByCodigo(disciplina)
                .map(d -> d.getNombre() != null ? d.getNombre() : d.getCodigo())
                .orElseThrow(() -> new BadRequestException("Disciplina desconocida: " + disciplina));
        Integer anio = p.filtroEntero("anio");
        return new Pedido(estacionId, disciplina, nombre, anio != null ? anio : calendario.anioActual(), p.filtroLong("equipoId"));
    }

    // ---------------------------------------------------------------------
    // Formato del sistema
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public void llenarSistema(LibroExcel libro, PeticionReporte p) {
        Pedido q = pedido(p);
        SubstationHojaVidaService.FichasEstacion todo = hojaVida.fichasDeEstacion(q.estacionId(), q.disciplina(), q.anio());
        HojaVidaEstacionResponse estacion = todo.estacion();
        List<HojaVidaEquipoFila> filas = filasPedidas(estacion, q);
        Map<Long, SubstationHojaVidaService.FichaEquipo> fichas = todo.fichas().stream()
                .collect(Collectors.toMap(f -> f.fila().equipoId(), f -> f));
        portada(libro, estacion, q, filas);

        libro.tabla("Equipos", "Equipos de " + estacion.estacionNombre() + " · " + q.disciplinaNombre(), List.of(
                ColumnaExcel.<HojaVidaEquipoFila>texto("Conjunto", HojaVidaEquipoFila::conjuntoNombre),
                ColumnaExcel.<HojaVidaEquipoFila>texto("Equipo", f -> f.nombre() + (f.compartido() ? " (compartido)" : "")),
                ColumnaExcel.<HojaVidaEquipoFila>texto("Estado", f -> estadoTexto(f.estado())).conEstado(f -> estadoColor(f.estado())),
                ColumnaExcel.<HojaVidaEquipoFila>fecha("Última visita", HojaVidaEquipoFila::ultimaVisita),
                ColumnaExcel.<HojaVidaEquipoFila>numero("Visitas " + q.anio(), HojaVidaEquipoFila::visitasAnio),
                ColumnaExcel.<HojaVidaEquipoFila>texto("Próximo cambio de repuesto", f -> proximoTexto(f.proximoCambio()))
                        .conEstado(f -> proximoColor(f.proximoCambio())),
                ColumnaExcel.<HojaVidaEquipoFila>numero("Horas de motor", HojaVidaEquipoFila::horas)), filas);

        for (HojaVidaEquipoFila fila : filas) {
            SubstationHojaVidaService.FichaEquipo f = fichas.get(fila.equipoId());
            hojaEquipoSistema(libro, f.hoja(), f.visitas(), q);
        }
    }

    private void hojaEquipoSistema(LibroExcel libro, HojaVidaEquipoResponse e, List<HojaVidaVisitaResponse> visitas, Pedido q) {
        EquipoResponse eq = e.equipo();
        LibroExcel.Hoja hoja = libro.hoja(eq.nombre(), "Hoja de vida · " + eq.nombre(),
                eq.conjuntoNombre() + " · " + visitas.size() + (visitas.size() == 1 ? " visita en " : " visitas en ") + q.anio());
        hoja.ficha("1. Datos del equipo (Identificación del F18)", List.of(
                par("Estación", eq.estacionNombre()),
                par("Conjunto", eq.conjuntoNombre()),
                par("Disciplinas", nombresDisciplinas(eq.disciplinas()) + (eq.compartido() ? " (equipo compartido)" : "")),
                par("Marca", eq.marca()),
                par("Modelo", eq.modelo()),
                par("Potencia o capacidad", eq.potencia()),
                par("No. de serie", eq.serie()),
                par("Año de adquisición", eq.anioAdquisicion()),
                par("¿Tiene manual?", eq.tieneManual() == null ? null : eq.tieneManual() ? "Sí" : "No"),
                par("Cargo responsable", eq.cargoResponsable()),
                par("Código", eq.codigo()),
                par("Horas de motor", eq.ultimaLecturaHoras() == null ? null
                        : SubstationHojaVidaService.miles(eq.ultimaLecturaHoras()) + " (leídas el " + eq.ultimaLecturaFecha().format(DD_MM_YYYY) + ")"
                        + (Boolean.TRUE.equals(eq.ultimaLecturaSospechosa()) ? " · no cuadra con la lectura anterior: revisar" : ""))));
        // «N°» primero: la primera columna la comparten las fechas de las otras tablas y la ficha; con el nombre
        // del elemento ahí quedaba anchísima.
        List<HojaVidaEquipoResponse.Elemento> elementos = e.elementos();
        hoja.tabla("2. Elementos (Componentes del F18)", List.of(
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>numero("N°", el -> elementos.indexOf(el) + 1),
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>texto("Elemento", HojaVidaEquipoResponse.Elemento::nombre),
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>numero("Veces revisado " + q.anio(), HojaVidaEquipoResponse.Elemento::vecesAnio),
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>fecha("Última vez", HojaVidaEquipoResponse.Elemento::ultimaVez),
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>texto("Lo último que anotaron", HojaVidaEquipoResponse.Elemento::ultimaNota),
                ColumnaExcel.<HojaVidaEquipoResponse.Elemento>texto("Repuestos que usa", HojaVidaEquipoResponse.Elemento::repuestos)),
                e.elementos());
        hoja.tabla("3. Repuestos cambiados y próximo cambio (Mantenimiento preventivo necesario del F18)", List.of(
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>fecha("Fecha", HojaVidaEquipoResponse.Repuesto::fecha),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Repuesto", r -> r.repuesto() + (r.porRevisar() ? " (por revisar)" : "")),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Elemento", HojaVidaEquipoResponse.Repuesto::elemento),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Cantidad", HojaVidaEquipoResponse.Repuesto::cantidad),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Cambiar cada", HojaVidaEquipoResponse.Repuesto::vidaUtil),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Próximo cambio", r -> r.proximoCambioFecha() != null
                        ? r.proximoCambioFecha().format(DD_MM_YYYY)
                        : r.proximoCambioHoras() != null ? SubstationHojaVidaService.miles(r.proximoCambioHoras()) + " horas" : null),
                ColumnaExcel.<HojaVidaEquipoResponse.Repuesto>texto("Estado", r -> repuestoEstadoTexto(r.estado()))
                        .conEstado(r -> repuestoEstadoColor(r.estado()))),
                e.repuestos());
        hoja.tabla("4. Historial de mantenimientos (Historial del F18: una fila por visita u orden)", List.of(
                ColumnaExcel.<HojaVidaVisitaResponse>fecha("Fecha", HojaVidaVisitaResponse::fecha),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Origen", HojaVidaVisitaResponse::origen),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Actividad", HojaVidaVisitaResponse::actividad),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Tipo", v -> tipoTexto(v.tipoActividad()) + " · " + tipoTexto(v.tipoMantenimiento())),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Elementos revisados", HojaVidaVisitaResponse::elementos),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Resultado", v -> tipoTexto(v.resultado())).conEstado(v -> resultadoColor(v.resultado())),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Observaciones · avería encontrada",
                        v -> v.observaciones() + (v.seguimiento() != null ? " " + v.seguimiento() + "." : "")),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Repuestos", HojaVidaVisitaResponse::repuestos),
                ColumnaExcel.<HojaVidaVisitaResponse>numero("Horas", HojaVidaVisitaResponse::horas),
                ColumnaExcel.<HojaVidaVisitaResponse>texto("Responsable", HojaVidaVisitaResponse::responsable)),
                visitas);
        hoja.terminar(10);
    }

    // ---------------------------------------------------------------------
    // Formato F18-P01-M
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public void llenarF18(LibroExcel libro, PeticionReporte p) throws IOException {
        Pedido q = pedido(p);
        SubstationHojaVidaService.FichasEstacion todo = hojaVida.fichasDeEstacion(q.estacionId(), q.disciplina(), q.anio());
        HojaVidaEstacionResponse estacion = todo.estacion();
        List<HojaVidaEquipoFila> filas = filasPedidas(estacion, q);
        Map<Long, SubstationHojaVidaService.FichaEquipo> fichas = todo.fichas().stream()
                .collect(Collectors.toMap(f -> f.fila().equipoId(), f -> f));
        portada(libro, estacion, q, filas);
        libro.nota("Formato F18-P01-M como el Excel de referencia: una columna por subsistema y cada tipo de equipo a la misma "
                + "altura. El historial de cada máquina trae las visitas de todas las disciplinas. Las filas vacías al final de "
                + "cada bloque son para escribir a mano.");

        // Componentes y preventivo salen del tipo de cada equipo (V61); se leen todos de una vez.
        Map<Long, TipoEquipoResponse> tipos = tiposEquipo.porIds(todo.fichas().stream()
                .map(f -> f.hoja().equipo().tipoEquipoId()).filter(java.util.Objects::nonNull).distinct().toList());
        List<FormatoF18.Ubicada> ubicadas = new ArrayList<>();
        // Y las piezas solo de cada equipo (V78), que van con las de su tipo.
        Map<Long, List<TipoEquipoResponse.Componente>> piezas = piezasEquipo.porEquipos(
                filas.stream().map(HojaVidaEquipoFila::equipoId).toList());
        List<String> titulos = ubicarF18(filas, fichas, tipos, piezas, ubicadas);
        FormatoF18.escribir(libro.hojaLibre(estacion.estacionNombre().toUpperCase(),
                "Hoja de vida F18-P01-M · " + nEquipos(ubicadas.size())), titulos, ubicadas);
    }

    /**
     * Dónde va cada ficha (plan 5.5). Por líneas solo si la disciplina tiene un conjunto por par (Electromecánico): una
     * columna por subsistema, en su orden, y al final «OTROS EQUIPOS» con lo que no es de una línea. Sin pares (Eléctrico),
     * una sola columna sin título. Franjas: la bomba del par, el motor, una por cada tipo de válvula de línea (V68:
     * válvula de control, mariposas…, cada tipo a la misma altura en todas las líneas, como el Excel de referencia) y
     * después cada conjunto en el orden en que se crearon (lo que no es de una línea, como lo de Holanda). Devuelve el
     * título de cada columna.
     */
    private List<String> ubicarF18(List<HojaVidaEquipoFila> filas, Map<Long, SubstationHojaVidaService.FichaEquipo> fichas,
                                   Map<Long, TipoEquipoResponse> tipos, Map<Long, List<TipoEquipoResponse.Componente>> piezas,
                                   List<FormatoF18.Ubicada> ubicadas) {
        List<Long> conjuntoIds = filas.stream().map(HojaVidaEquipoFila::conjuntoId).filter(java.util.Objects::nonNull).distinct().toList();
        boolean porLineas = conjuntoRepository.findAllById(conjuntoIds).stream().anyMatch(c -> Boolean.TRUE.equals(c.getEsPar()));
        List<Long> lineas = !porLineas ? List.of() : subsistemaRepository.findAllById(filas.stream()
                        .map(HojaVidaEquipoFila::subsistemaId).filter(java.util.Objects::nonNull).distinct().toList()).stream()
                .sorted(Comparator.comparing((SubsistemaEntity x) -> x.getOrden() == null ? 0 : x.getOrden())
                        .thenComparing(SubsistemaEntity::getNombre, String.CASE_INSENSITIVE_ORDER))
                .map(SubsistemaEntity::getId).toList();
        Map<Long, String> nombresLinea = filas.stream().filter(f -> f.subsistemaId() != null)
                .collect(Collectors.toMap(HojaVidaEquipoFila::subsistemaId, HojaVidaEquipoFila::subsistemaNombre, (a, b) -> a));
        List<String> titulos = new ArrayList<>(lineas.stream().map(id -> nombresLinea.get(id).toUpperCase()).toList());
        boolean hayOtros = porLineas && filas.stream().anyMatch(f -> f.subsistemaId() == null || !lineas.contains(f.subsistemaId()));
        if (hayOtros) {
            titulos.add("OTROS EQUIPOS");
        }
        List<Long> franjas = filas.stream().map(HojaVidaEquipoFila::conjuntoId).filter(java.util.Objects::nonNull)
                .distinct().sorted().toList();
        // Válvulas de línea: una franja por tipo, ordenados por el «orden» del equipo y luego por nombre (control antes
        // que mariposas). Sin esto, la de control y la mariposa de una línea se apilan en la misma franja y la mariposa
        // queda más abajo en la línea cuya válvula de control tiene más historial.
        List<String> tiposValvula = !porLineas ? List.of() : filas.stream()
                .map(f -> fichas.get(f.equipoId()).hoja().equipo())
                .filter(eq -> EquipoEntity.ROL_VALVULA.equals(eq.rolPar()))
                .sorted(Comparator.comparing((EquipoResponse eq) -> eq.orden() == null ? 0 : eq.orden())
                        .thenComparing(eq -> eq.tipoEquipoNombre() != null ? eq.tipoEquipoNombre() : eq.nombre(),
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(ExportacionHojaVidaService::tipoDeValvula).distinct().toList();
        filas.stream()
                .sorted(Comparator.comparing(HojaVidaEquipoFila::conjuntoNombre, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(HojaVidaEquipoFila::nombre, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .forEach(f -> {
                    SubstationHojaVidaService.FichaEquipo ficha = fichas.get(f.equipoId());
                    HojaVidaEquipoResponse e = ficha.hoja();
                    int columna = !porLineas ? 0
                            : f.subsistemaId() != null && lineas.contains(f.subsistemaId()) ? lineas.indexOf(f.subsistemaId()) : lineas.size();
                    String rol = e.equipo().rolPar();
                    int franja = EquipoEntity.ROL_BOMBA.equals(rol) ? 0 : EquipoEntity.ROL_MOTOR.equals(rol) ? 1
                            : porLineas && EquipoEntity.ROL_VALVULA.equals(rol) ? 2 + tiposValvula.indexOf(tipoDeValvula(e.equipo()))
                            : 2 + tiposValvula.size() + (f.conjuntoId() == null ? franjas.size() : franjas.indexOf(f.conjuntoId()));
                    ubicadas.add(new FormatoF18.Ubicada(columna, franja, fichaF18(e, ficha.f18(),
                            e.equipo().tipoEquipoId() == null ? null : tipos.get(e.equipo().tipoEquipoId()),
                            piezas.getOrDefault(f.equipoId(), List.of()))));
                });
        return titulos;
    }

    /**
     * El tipo de una válvula de línea para su franja en el F18: su tipo de equipo si lo tiene; si no, el nombre sin el
     * número del final («Válvula control de bomba 3» → «válvula control de bomba»; «Mariposa 8"» queda igual).
     */
    static String tipoDeValvula(EquipoResponse eq) {
        if (eq.tipoEquipoId() != null) {
            return "#" + eq.tipoEquipoId();
        }
        String n = eq.nombre() == null ? "" : eq.nombre().trim().replaceAll("\\s+\\d+$", "");
        return n.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Una ficha F18. Componentes (con las piezas solo del equipo, V78) y preventivo son los del tipo (V61); sin nada, vacíos
     * como en el papel. La fila del preventivo enlazada a un repuesto lleva la vida útil del repuesto. El historial trae
     * las visitas de todas las disciplinas (la ficha es de la máquina); «Observaciones sobre el estado», cómo quedó cada
     * elemento y las horas.
     */
    private FormatoF18.Ficha fichaF18(HojaVidaEquipoResponse e, List<SubstationHojaVidaService.VisitaF18> visitas, TipoEquipoResponse tipo,
            List<TipoEquipoResponse.Componente> piezas) {
        EquipoResponse eq = e.equipo();
        // Los del tipo menos los que este equipo no tiene (V74) y los que solo se preguntan en la visita (V75); al final
        // las piezas solo de este equipo (V78), que mandan sobre una del tipo con el mismo nombre.
        java.util.Set<Long> quitados = eq.componentesQuitados() == null ? java.util.Set.of()
                : new java.util.HashSet<>(eq.componentesQuitados());
        java.util.Set<String> suyas = piezas.stream().map(c -> CatalogoElementos.claveSinRol(c.descripcion()))
                .collect(Collectors.toSet());
        List<String[]> componentes = java.util.stream.Stream.concat(
                        tipo == null ? java.util.stream.Stream.<TipoEquipoResponse.Componente>empty() : tipo.componentes().stream()
                                .filter(c -> !quitados.contains(c.id()) && !suyas.contains(CatalogoElementos.claveSinRol(c.descripcion()))),
                        piezas.stream())
                .filter(c -> !Boolean.FALSE.equals(c.saleEnF18()))
                .map(c -> new String[]{nn(c.codigo()), c.descripcion(), nn(c.cantidad())}).toList();
        List<String[]> preventivo = tipo == null ? List.of() : tipo.preventivo().stream()
                .map(p -> new String[]{p.actividad(), nn(p.periodicidad()), nn(p.materiales())}).toList();
        List<String[]> historial = visitas.stream().map(v -> new String[]{
                v.inicio().format(DD_MM_YYYY), v.termina().format(DD_MM_YYYY),
                nn(v.descripcion()), nn(v.averia()), nn(v.repuestos()), v.responsable()}).toList();
        List<String[]> observaciones = visitas.stream().filter(v -> v.estado() != null)
                .map(v -> new String[]{v.termina().format(DD_MM_YYYY), v.estado(), v.responsable()}).toList();
        String marca = String.join(" ", java.util.stream.Stream.of(eq.marca(), eq.potencia())
                .filter(x -> x != null && !x.isBlank()).toList());
        return new FormatoF18.Ficha(
                eq.nombre().toUpperCase(), eq.codigo(), eq.cargoResponsable(), eq.estacionNombre().toUpperCase(),
                marca.isEmpty() ? null : marca.toUpperCase(), eq.modelo(), eq.serie(),
                eq.anioAdquisicion() != null ? eq.anioAdquisicion().toString() : null, eq.tieneManual(),
                eq.ubicacionManual(), componentes, preventivo, historial, observaciones);
    }

    // ---------------------------------------------------------------------
    // Comunes
    // ---------------------------------------------------------------------

    private static List<HojaVidaEquipoFila> filasPedidas(HojaVidaEstacionResponse estacion, Pedido q) {
        if (q.equipoId() == null) {
            return estacion.equipos();
        }
        List<HojaVidaEquipoFila> una = estacion.equipos().stream().filter(f -> f.equipoId().equals(q.equipoId())).toList();
        if (una.isEmpty()) {
            throw new BadRequestException("El equipo " + q.equipoId() + " no es de esta estación y disciplina");
        }
        return una;
    }

    private static void portada(LibroExcel libro, HojaVidaEstacionResponse estacion, Pedido q, List<HojaVidaEquipoFila> filas) {
        libro.titulo("Hoja de vida · " + estacion.estacionNombre() + " · " + q.disciplinaNombre());
        libro.filtro("Estación", estacion.estacionNombre())
                .filtro("Disciplina", q.disciplinaNombre())
                .filtro("Año", q.anio())
                .filtro("Equipos", q.equipoId() == null ? "Todos (" + filas.size() + ")" : filas.get(0).nombre());
        var c = estacion.cifras();
        if (q.equipoId() == null) {
            libro.cifra("Equipos", filas.size())
                    .cifra("Visitas " + q.anio(), c.visitas())
                    .cifra("Hallazgos abiertos", c.hallazgosAbiertos())
                    .cifra("Repuestos por cambiar", c.repuestosVencidos() + c.repuestosEsteMes());
        } else {
            // Un solo equipo: sus cifras, no las de la estación (prueba de punta a punta 01/12/2026).
            HojaVidaEquipoFila f = filas.get(0);
            var p = f.proximoCambio();
            libro.cifra("Equipos", 1)
                    .cifra("Visitas " + q.anio(), f.visitasAnio())
                    .cifra("Hallazgos abiertos", HojaVidaEquipoFila.HALLAZGO_ABIERTO.equals(f.estado()) ? 1 : 0)
                    .cifra("Repuestos por cambiar", p != null && (Boolean.TRUE.equals(p.vencido()) || Boolean.TRUE.equals(p.esteMes())) ? 1 : 0);
        }
        libro.nota("Los datos salen de las visitas registradas desde el móvil. El próximo cambio de cada repuesto se calcula "
                + "con la vida útil configurada. No incluye los mantenimientos anteriores al sistema (los del Excel F18 viejo no se pasaron).");
    }

    /** «Eléctrico, Electromecánico»: el nombre visible de cada disciplina, nunca su código. */
    private String nombresDisciplinas(List<String> codigos) {
        return codigos.stream()
                .map(c -> disciplinaRepository.findByCodigo(c).map(d -> d.getNombre() != null ? d.getNombre() : c).orElse(c))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    /** El año pedido como periodo: la portada dice «1 ene 2026 – 31 dic 2026» y no «Todo el historial». */
    public Periodo periodo(PeticionReporte p) {
        int anio = pedido(p).anio();
        return new Periodo(java.time.LocalDate.of(anio, 1, 1), java.time.LocalDate.of(anio, 12, 31));
    }

    private static Map.Entry<String, Object> par(String etiqueta, Object valor) {
        return new AbstractMap.SimpleEntry<>(etiqueta, valor);
    }

    static String estadoTexto(String estado) {
        return switch (estado) {
            case HojaVidaEquipoFila.HALLAZGO_ABIERTO -> "Hallazgo abierto";
            case HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR -> "Repuesto por cambiar";
            case HojaVidaEquipoFila.ALINEACION_FUERA -> "Alineación fuera de tolerancia";
            case HojaVidaEquipoFila.SIN_VISITAS -> "Sin visitas";
            default -> "Sin novedad";
        };
    }

    private static ColumnaExcel.Estado estadoColor(String estado) {
        return switch (estado) {
            case HojaVidaEquipoFila.HALLAZGO_ABIERTO -> ColumnaExcel.Estado.MAL;
            case HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR, HojaVidaEquipoFila.ALINEACION_FUERA -> ColumnaExcel.Estado.ALERTA;
            case HojaVidaEquipoFila.SIN_NOVEDAD -> ColumnaExcel.Estado.OK;
            default -> null;
        };
    }

    static String proximoTexto(HojaVidaProximoCambio p) {
        if (p == null) {
            return null;
        }
        String cuando = p.fecha() != null ? p.fecha().format(DD_MM_YYYY) : SubstationHojaVidaService.miles(p.horas()) + " horas";
        return p.repuestoNombre() + " · " + cuando + (p.vencido() ? " (vencido)" : p.esteMes() ? " (este mes)" : "");
    }

    private static ColumnaExcel.Estado proximoColor(HojaVidaProximoCambio p) {
        return p == null ? null : p.vencido() ? ColumnaExcel.Estado.MAL : p.esteMes() ? ColumnaExcel.Estado.ALERTA : null;
    }

    private static String repuestoEstadoTexto(String estado) {
        return switch (estado) {
            case "VENCIDO" -> "Vencido";
            case "ESTE_MES" -> "Este mes";
            case "AL_DIA" -> "Al día";
            case "REEMPLAZADO" -> "Ya se volvió a cambiar";
            default -> "Sin fecha";
        };
    }

    private static ColumnaExcel.Estado repuestoEstadoColor(String estado) {
        return switch (estado) {
            case "VENCIDO" -> ColumnaExcel.Estado.MAL;
            case "ESTE_MES" -> ColumnaExcel.Estado.ALERTA;
            case "AL_DIA" -> ColumnaExcel.Estado.OK;
            default -> null;
        };
    }

    private static ColumnaExcel.Estado resultadoColor(String resultado) {
        return switch (resultado == null ? "" : resultado) {
            case "CONFORME" -> ColumnaExcel.Estado.OK;
            case "CON_HALLAZGOS" -> ColumnaExcel.Estado.ALERTA;
            case "REQUIERE_INTERVENCION" -> ColumnaExcel.Estado.MAL;
            default -> null;
        };
    }

    /** «MANTENIMIENTO» → «Mantenimiento», «CON_HALLAZGOS» → «Con hallazgos», «INSPECCION» → «Inspección». */
    static String tipoTexto(String codigo) {
        if (codigo == null) {
            return "";
        }
        return switch (codigo) {
            case "INSPECCION" -> "Inspección";
            case "REQUIERE_INTERVENCION" -> "Requiere intervención";
            default -> codigo.substring(0, 1) + codigo.substring(1).toLowerCase().replace('_', ' ');
        };
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }

    /** «hoja_vida_ayalas_electrico_2027» (o «…_f18»). */
    @Transactional(readOnly = true)
    public String nombreArchivo(PeticionReporte p, boolean f18) {
        Pedido q = pedido(p);
        String estacion = estacionRepository.findById(q.estacionId()).map(e -> e.getNombre()).orElse("estacion");
        String slug = slug(estacion);
        // El año va en el sufijo del periodo que agrega el motor ("_2026-01-01_a_2026-12-31").
        String equipo = q.equipoId() == null ? "" : equipoRepository.findById(q.equipoId())
                .map(e -> "_" + slug(e.getNombre())).orElse("");
        return "hoja_vida_" + slug + equipo + "_" + q.disciplina().toLowerCase() + (f18 ? "_f18" : "");
    }

    /** «San Rafael» → «san_rafael» (para el nombre del archivo). */
    private static String slug(String texto) {
        return java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private static String nEquipos(int n) {
        return n + (n == 1 ? " equipo" : " equipos");
    }
}
