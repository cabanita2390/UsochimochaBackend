package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoFila;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaProximoCambio;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaResumenEstacion;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaVisitaResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionMedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.HallazgoSeguimientoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.OrdenTrabajoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.HallazgoSeguimientoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.OrdenTrabajoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Hoja de vida (V55): se arma con lo que guardan las visitas del móvil (elementos marcados por equipo,
 * repuestos y horas) más los hallazgos y órdenes. Nada se guarda aparte: siempre cuadra con las visitas.
 */
@Service
@RequiredArgsConstructor
public class SubstationHojaVidaService implements SubstationHojaVidaUseCase {

    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int LARGO_FRASE = 140;
    /** Como empieza la opción de un resultado que no cumplió (clave sin mayúsculas ni tildes). */
    private static final String FUERA_DE_TOLERANCIA = ClaveNombre.de("Fuera de tolerancia");

    private final EquipoRepository equipoRepository;
    private final EstacionRepository estacionRepository;
    private final EjecucionElementoRepository ejecucionElementoRepository;
    private final EjecucionRepuestoRepository ejecucionRepuestoRepository;
    private final LecturaHorasRepository lecturaHorasRepository;
    private final HallazgoSeguimientoRepository hallazgoSeguimientoRepository;
    private final OrdenTrabajoRepository ordenTrabajoRepository;
    private final CatalogoEquipos catalogoEquipos;
    private final CatalogoElementos catalogoElementos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CalendarioMantenimiento calendario;

    // ---------------------------------------------------------------------
    // Estación
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public HojaVidaEstacionResponse hojaVidaEstacion(Long estacionId, String disciplina, Integer anio) {
        EstacionEntity estacion = estacionRepository.findById(estacionId)
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + estacionId));
        int año = anio != null ? anio : calendario.anioActual();
        List<EquipoEntity> equipos = equipoRepository.deEstacion(estacionId, false).stream()
                .filter(e -> deDisciplina(e, disciplina))
                .toList();
        Tabla t = tabla(equipos, cargar(equipos, disciplina, false), año, disciplina,
                hallazgosEnOtras(equipos, disciplina, año));
        return new HojaVidaEstacionResponse(estacion.getId(), estacion.getNombre(), disciplina, año, t.cifras(), t.filas());
    }

    @Override
    @Transactional(readOnly = true)
    public List<HojaVidaResumenEstacion> resumenEstaciones(String disciplina, Integer anio) {
        int año = anio != null ? anio : calendario.anioActual();
        List<EquipoEntity> equipos = equipoRepository.activosDeDisciplina(disciplina);
        // Una sola carga para todas las estaciones; después se reparte por estación.
        Datos datos = cargar(equipos, disciplina, false);
        Map<Long, Map<String, Integer>> enOtras = hallazgosEnOtras(equipos, disciplina, año);
        Map<Long, List<EquipoEntity>> porEstacion = equipos.stream()
                .collect(Collectors.groupingBy(e -> e.getEstacion().getId(), LinkedHashMap::new, Collectors.toList()));
        return porEstacion.values().stream()
                .map(grupo -> {
                    EstacionEntity estacion = grupo.get(0).getEstacion();
                    Tabla t = tabla(grupo, datos, año, disciplina, enOtras);
                    int atencion = (int) t.filas().stream().filter(f -> prioridad(f.estado()) <= 2).count();
                    int sinVisitas = (int) t.filas().stream().filter(f -> f.visitasAnio() == 0).count();
                    return new HojaVidaResumenEstacion(estacion.getId(), estacion.getNombre(), t.cifras(), atencion, sinVisitas);
                })
                .sorted(Comparator.comparing(HojaVidaResumenEstacion::estacionNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private record Tabla(List<HojaVidaEquipoFila> filas, HojaVidaEstacionResponse.Cifras cifras) {
    }

    /** Filas de equipos (lo que necesita atención primero) y cifras de un grupo de equipos de una estación. */
    private Tabla tabla(List<EquipoEntity> equipos, Datos datos, int año, String disciplina,
            Map<Long, Map<String, Integer>> enOtras) {
        List<HojaVidaEquipoFila> filas = new ArrayList<>();
        Set<Long> visitasAnio = new LinkedHashSet<>();
        LocalDate ultimaVisita = null;
        for (EquipoEntity e : equipos) {
            Resumen r = resumen(e, datos, año);
            // El conjunto con el que lo ve esta disciplina (D10): el Motor 1 sale en «Motor» en Electromecánico.
            ConjuntoEntity c = e.conjuntoDe(disciplina) != null ? e.conjuntoDe(disciplina) : e.getConjunto();
            filas.add(new HojaVidaEquipoFila(e.getId(), e.getNombre(), c.getId(), c.getNombre(),
                    e.getDisciplinas().size() > 1, r.estado(), r.ultimaVisita(), r.visitasAnio().size(), r.proximo(),
                    r.horas(), e.getSubsistema() != null ? e.getSubsistema().getId() : null,
                    e.getSubsistema() != null ? e.getSubsistema().getNombre() : null,
                    enOtras.getOrDefault(e.getId(), Map.of())));
            visitasAnio.addAll(r.visitasAnio());
            if (r.ultimaVisita() != null && (ultimaVisita == null || r.ultimaVisita().isAfter(ultimaVisita))) {
                ultimaVisita = r.ultimaVisita();
            }
        }
        // Lo que necesita atención primero; después por conjunto y nombre (como en Configuración).
        filas.sort(Comparator.comparingInt((HojaVidaEquipoFila f) -> prioridad(f.estado()))
                .thenComparing(HojaVidaEquipoFila::conjuntoNombre)
                .thenComparing(HojaVidaEquipoFila::nombre));
        var cifras = new HojaVidaEstacionResponse.Cifras(
                filas.size(),
                (int) filas.stream().filter(HojaVidaEquipoFila::compartido).count(),
                visitasAnio.size(),
                ultimaVisita,
                (int) filas.stream().filter(f -> HojaVidaEquipoFila.HALLAZGO_ABIERTO.equals(f.estado())).count(),
                (int) filas.stream().filter(f -> f.proximoCambio() != null && f.proximoCambio().vencido()).count(),
                (int) filas.stream().filter(f -> f.proximoCambio() != null && f.proximoCambio().esteMes()).count());
        return new Tabla(filas, cifras);
    }

    /**
     * Hallazgos abiertos de los equipos compartidos en las otras disciplinas (QA 2026-12-21: el Motor 1 salía «Sin
     * novedad» en Electromecánico con un hallazgo abierto en Eléctrico). Equipo → nombre de disciplina → cuántos.
     * Solo se cargan las visitas de los compartidos.
     */
    private Map<Long, Map<String, Integer>> hallazgosEnOtras(List<EquipoEntity> equipos, String disciplina, int año) {
        if (disciplina == null) {
            return Map.of();
        }
        List<EquipoEntity> compartidos = equipos.stream().filter(e -> e.getDisciplinas().size() > 1).toList();
        if (compartidos.isEmpty()) {
            return Map.of();
        }
        Datos todas = cargar(compartidos, disciplina, true);
        Map<Long, Map<String, Integer>> resultado = new HashMap<>();
        for (EquipoEntity e : compartidos) {
            Map<String, Integer> porDisciplina = new java.util.TreeMap<>();
            resumen(e, todas, año).hallazgosAbiertos().stream()
                    .filter(v -> !disciplina.equals(v.getDisciplina().getCodigo()))
                    .forEach(v -> porDisciplina.merge(v.getDisciplina().getNombre(), 1, Integer::sum));
            if (!porDisciplina.isEmpty()) {
                resultado.put(e.getId(), porDisciplina);
            }
        }
        return resultado;
    }

    // ---------------------------------------------------------------------
    // Equipo
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public HojaVidaEquipoResponse hojaVidaEquipo(Long equipoId, String disciplina, Integer anio) {
        EquipoEntity equipo = buscarEquipo(equipoId);
        int año = anio != null ? anio : calendario.anioActual();
        HojaVidaEquipoResponse hoja = hojaDe(equipo, cargar(List.of(equipo), disciplina, false), año, disciplina,
                catalogoEquipos.conUltimaLectura(List.of(equipo)).get(0), new HashMap<>());
        Map<String, Integer> enOtras = hallazgosEnOtras(List.of(equipo), disciplina, año).getOrDefault(equipo.getId(), Map.of());
        return new HojaVidaEquipoResponse(hoja.equipo(), hoja.estado(), hoja.atencion(), hoja.ultimaVisita(),
                hoja.visitasAnio(), hoja.hallazgosAbiertos(), hoja.proximoCambio(), hoja.elementos(), hoja.repuestos(), enOtras);
    }

    /**
     * La hoja de vida de un equipo con lo ya cargado. {@code elementosPorConjunto} guarda los elementos de cada
     * conjunto leídos de Configuración, para no volver a leerlos con cada equipo de la estación.
     */
    private HojaVidaEquipoResponse hojaDe(EquipoEntity equipo, Datos datos, int año, String disciplina, EquipoResponse ficha,
            Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto) {
        Resumen r = resumen(equipo, datos, año);

        List<String> atencion = new ArrayList<>();
        for (EjecucionEntity v : r.hallazgosAbiertos()) {
            OrdenTrabajoEntity orden = datos.ordenes().get(v.getId());
            atencion.add("Hallazgo abierto desde el " + v.getFecha().format(DD_MM_YYYY)
                    + dondeYQue(v, problemasDe(v, equipo, datos)) + " " + textoOrden(orden));
        }
        for (EjecucionRepuestoEntity rep : r.vigentes()) {
            String estado = estadoRepuesto(rep, r.horas());
            if ("VENCIDO".equals(estado)) {
                atencion.add(HojaVidaVisita.queSeCambio(rep) + " "
                        + (rep.getProximoCambioFecha() != null
                                ? "tocaba cambiarlo el " + rep.getProximoCambioFecha().format(DD_MM_YYYY)
                                : "tocaba cambiarlo al llegar a " + miles(rep.getProximoCambioHoras()) + " horas (lleva " + miles(r.horas()) + ")")
                        + vidaUtilEntreParentesis(rep) + ".");
            } else if ("ESTE_MES".equals(estado)) {
                atencion.add(HojaVidaVisita.queSeCambio(rep) + " toca cambiarlo el "
                        + rep.getProximoCambioFecha().format(DD_MM_YYYY) + ".");
            }
        }

        for (EjecucionMedidaEntity x : r.fueraDeTolerancia()) {
            atencion.add("«" + x.getEjecucionElemento().getElemento().getNombre() + "» quedó fuera de tolerancia el "
                    + x.getEjecucionElemento().getEjecucion().getFecha().format(DD_MM_YYYY) + ".");
        }

        // Elementos de sus conjuntos de esta disciplina (los vigentes en Configuración) más los que se marcaron y
        // ya no están. Un motor compartido (D10) muestra en cada disciplina los elementos de esa especialidad.
        List<EjecucionElementoEntity> marcas = datos.marcas().getOrDefault(equipo.getId(), List.of());
        List<EjecucionRepuestoEntity> repuestos = datos.repuestos().getOrDefault(equipo.getId(), List.of());
        Map<Long, String> nombres = new LinkedHashMap<>();
        // Con los componentes de su tipo (V74): el caché guarda todo el conjunto y aquí se toma lo de este equipo.
        conjuntosDeLaDisciplina(equipo, disciplina).forEach(c -> CatalogoElementos.paraEquipo(elementosPorConjunto
                        .computeIfAbsent(c.getId(), id -> catalogoElementos.elementosPorConjunto(List.of(id), true)
                                .getOrDefault(id, List.of())), Boolean.TRUE.equals(c.getEsPar()), equipo)
                .forEach((ElementoDeConjuntoResponse el) -> nombres.putIfAbsent(el.id(), el.nombre())));
        Stream.concat(marcas.stream().map(EjecucionElementoEntity::getElemento),
                        repuestos.stream().map(EjecucionRepuestoEntity::getElemento))
                .forEach(el -> nombres.putIfAbsent(el.getId(), el.getNombre()));

        List<HojaVidaEquipoResponse.Elemento> elementos = nombres.entrySet().stream()
                .map(en -> elemento(en.getKey(), en.getValue(), marcas, repuestos, año,
                        r.hallazgosAbiertos().stream().map(EjecucionEntity::getId).collect(Collectors.toSet())))
                .toList();

        Set<Long> vigentesIds = r.vigentes().stream().map(EjecucionRepuestoEntity::getId).collect(Collectors.toSet());
        List<HojaVidaEquipoResponse.Repuesto> listaRepuestos = repuestos.stream()
                .map(rep -> new HojaVidaEquipoResponse.Repuesto(rep.getEjecucion().getFecha(), rep.getEjecucion().getId(),
                        origen(rep.getEjecucion()), HojaVidaVisita.nombreRepuesto(rep), rep.getElemento().getNombre(),
                        HojaVidaVisita.cantidadTexto(rep.getCantidad(), rep.getUnidad()), vidaUtil(rep),
                        rep.getProximoCambioFecha(), rep.getProximoCambioHoras(),
                        vigentesIds.contains(rep.getId()) ? estadoRepuesto(rep, r.horas()) : "REEMPLAZADO",
                        rep.getRepuesto() != null && Boolean.TRUE.equals(rep.getRepuesto().getProvisional())))
                .toList();

        // QA 2026-12-17: la ficha dice el conjunto de esta disciplina, no el de origen (en Electromecánico el
        // Motor 1 compartido salía en «Motores», su conjunto de Eléctrico).
        EquipoResponse fichaDeLaDisciplina = disciplina != null ? ficha.enConjunto(equipo.conjuntoDe(disciplina)) : ficha;
        return new HojaVidaEquipoResponse(fichaDeLaDisciplina, r.estado(), atencion, r.ultimaVisita(), r.visitasAnio().size(),
                r.hallazgosAbiertos().size(), r.proximo(), elementos, listaRepuestos);
    }

    private HojaVidaEquipoResponse.Elemento elemento(Long elementoId, String nombre, List<EjecucionElementoEntity> marcas,
            List<EjecucionRepuestoEntity> repuestos, int año, Set<Long> visitasConHallazgoAbierto) {
        List<EjecucionElementoEntity> suyas = marcas.stream().filter(m -> m.getElemento().getId().equals(elementoId)).toList();
        List<EjecucionRepuestoEntity> susRepuestos = repuestos.stream()
                .filter(r -> r.getElemento().getId().equals(elementoId)).toList();
        // Una línea por visita: lo anotado y los repuestos de ese elemento en esa visita.
        Map<Long, EjecucionEntity> visitas = new LinkedHashMap<>();
        Stream.concat(suyas.stream().map(EjecucionElementoEntity::getEjecucion),
                        susRepuestos.stream().map(EjecucionRepuestoEntity::getEjecucion))
                .sorted(POR_FECHA_DESC)
                .forEach(v -> visitas.putIfAbsent(v.getId(), v));
        List<HojaVidaEquipoResponse.Historia> historia = visitas.values().stream()
                .map(v -> new HojaVidaEquipoResponse.Historia(v.getFecha(), v.getId(), origen(v),
                        // La nota del elemento: lo que se escribió y lo que se midió (D13).
                        suyas.stream().filter(m -> m.getEjecucion().getId().equals(v.getId()))
                                .map(m -> unir(Stream.of(m.getDetalle(), HojaVidaVisita.medidasTexto(m))
                                        .filter(Objects::nonNull)))
                                .filter(Objects::nonNull).findFirst().orElse(null),
                        unir(susRepuestos.stream().filter(r -> r.getEjecucion().getId().equals(v.getId()))
                                .map(r -> HojaVidaVisita.etiquetaRepuesto(r) + " · " + HojaVidaVisita.cantidadTexto(r.getCantidad(), r.getUnidad()))),
                        responsable(v),
                        suyas.stream().anyMatch(m -> m.getEjecucion().getId().equals(v.getId()) && Boolean.TRUE.equals(m.getConHallazgo())),
                        suyas.stream().filter(m -> m.getEjecucion().getId().equals(v.getId()))
                                .map(EjecucionElementoEntity::getHallazgoDetalle).filter(Objects::nonNull).findFirst().orElse(null),
                        suyas.stream().filter(m -> m.getEjecucion().getId().equals(v.getId()))
                                .map(EjecucionElementoEntity::getEstado).filter(Objects::nonNull).findFirst().orElse(null),
                        // Un repuesto cambiado también es trabajo hecho en el elemento.
                        suyas.stream().anyMatch(m -> m.getEjecucion().getId().equals(v.getId()) && intervenido(m))
                                || susRepuestos.stream().anyMatch(r -> r.getEjecucion().getId().equals(v.getId()))))
                .toList();
        boolean hallazgoAbierto = suyas.stream().anyMatch(m -> Boolean.TRUE.equals(m.getConHallazgo())
                && visitasConHallazgoAbierto.contains(m.getEjecucion().getId()));
        // Lo que se trabajó; uno que solo se calificó (V68) cuenta para el estado, no para las veces.
        List<EjecucionElementoEntity> trabajadas = suyas.stream().filter(SubstationHojaVidaService::intervenido).toList();
        int veces = (int) trabajadas.stream().map(EjecucionElementoEntity::getEjecucion)
                .filter(v -> v.getFecha().getYear() == año).map(EjecucionEntity::getId).distinct().count();
        LocalDate ultima = trabajadas.stream().map(m -> m.getEjecucion().getFecha()).max(Comparator.naturalOrder()).orElse(null);
        String nota = suyas.stream().sorted(Comparator.comparing(EjecucionElementoEntity::getEjecucion, POR_FECHA_DESC))
                .map(EjecucionElementoEntity::getDetalle).filter(Objects::nonNull).findFirst().orElse(null);
        String nombresRepuestos = unir(susRepuestos.stream().map(EjecucionRepuestoEntity::getRepuestoNombre).distinct());
        // Cómo quedó (V61): el de la visita más reciente que lo dijo; las que no lo preguntaron no lo borran.
        String estado = suyas.stream().sorted(Comparator.comparing(EjecucionElementoEntity::getEjecucion, POR_FECHA_DESC))
                .map(EjecucionElementoEntity::getEstado).filter(Objects::nonNull).findFirst().orElse(null);
        return new HojaVidaEquipoResponse.Elemento(elementoId, nombre, veces, ultima, nota, nombresRepuestos, historia,
                hallazgoAbierto, estado);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<HojaVidaVisitaResponse> visitasDeEquipo(Long equipoId, String disciplina, Integer anio, boolean soloHallazgo,
            boolean incluirOtras, Pageable pageable) {
        EquipoEntity equipo = buscarEquipo(equipoId);
        Datos datos = cargar(List.of(equipo), disciplina, incluirOtras);
        List<EjecucionEntity> visitas = visitasFiltradas(equipo, datos, anio, soloHallazgo);
        int desde = (int) Math.min(pageable.getOffset(), visitas.size());
        int hasta = Math.min(desde + pageable.getPageSize(), visitas.size());
        List<HojaVidaVisitaResponse> pagina = visitas.subList(desde, hasta).stream()
                .map(v -> visitaDe(v, equipo, datos))
                .toList();
        return new PageImpl<>(pagina, pageable, visitas.size());
    }

    /** Las visitas de un equipo en lo ya cargado, de la más reciente a la más vieja. */
    private List<EjecucionEntity> visitasFiltradas(EquipoEntity equipo, Datos datos, Integer anio, boolean soloHallazgo) {
        // Con las que solo lo calificaron (V68): salen en su historial como «solo revisado», pero no son visitas suyas
        // en las cifras (visitas del año, última visita).
        Map<Long, EjecucionEntity> todas = new LinkedHashMap<>();
        datos.visitas().getOrDefault(equipo.getId(), List.of()).forEach(v -> todas.putIfAbsent(v.getId(), v));
        datos.marcas().getOrDefault(equipo.getId(), List.of()).forEach(m -> todas.putIfAbsent(m.getEjecucion().getId(), m.getEjecucion()));
        return todas.values().stream()
                .filter(v -> anio == null || v.getFecha().getYear() == anio)
                // «Solo con hallazgo»: los de este equipo (si el problema se señaló en otro, no cuenta aquí).
                .filter(v -> !soloHallazgo || (!"CONFORME".equals(v.getResultado()) && problemaEn(v, equipo, datos)))
                .sorted(POR_FECHA_DESC)
                .toList();
    }

    /** Una visita del historial de un equipo, con lo ya cargado. */
    private HojaVidaVisitaResponse visitaDe(EjecucionEntity v, EquipoEntity equipo, Datos datos) {
        List<EjecucionElementoEntity> marcas = datos.marcas().getOrDefault(equipo.getId(), List.of());
        List<EjecucionRepuestoEntity> repuestos = datos.repuestos().getOrDefault(equipo.getId(), List.of());
        List<LecturaHorasEntity> lecturas = datos.lecturas().getOrDefault(equipo.getId(), List.of());
        return new HojaVidaVisitaResponse(
                v.getId(), v.getFecha(),
                v.getOrden() != null && v.getOrden().getCreadoEn() != null
                        && v.getOrden().getCreadoEn().toLocalDate().isBefore(v.getFecha())
                        ? v.getOrden().getCreadoEn().toLocalDate() : v.getFecha(),
                origen(v), v.getDisciplina().getCodigo(),
                v.getActividad() != null ? v.getActividad().getNombre() : v.getDescripcionLibre(),
                v.getTipoActividad(), v.getTipoMantenimiento(),
                unir(marcas.stream().filter(m -> m.getEjecucion().getId().equals(v.getId()))
                        // Primero lo que se trabajó; después lo que solo se calificó (V68).
                        .sorted(Comparator.comparing((EjecucionElementoEntity m) -> !intervenido(m)))
                        .map(m -> m.getElemento().getNombre() + (m.getDetalle() != null ? " (" + m.getDetalle() + ")" : "")
                                // Cómo quedó (V61), lo medido (D13) y si es componente crítico (pregunta 21).
                                + (m.getEstado() != null ? " · " + MarcasDeVisita.estadoLegible(m.getEstado()) : "")
                                + (intervenido(m) ? "" : " (solo revisado)")
                                + (HojaVidaVisita.medidasTexto(m) != null ? " [" + HojaVidaVisita.medidasTexto(m) + "]" : "")
                                + (Boolean.TRUE.equals(m.getCritico()) ? " · crítico" : "")
                                + (Boolean.TRUE.equals(m.getConHallazgo())
                                        ? " · hallazgo" + (m.getHallazgoDetalle() != null ? ": " + m.getHallazgoDetalle() : "") : ""))),
                v.getResultado(), v.getObservaciones(),
                problemaEn(v, equipo, datos)
                        ? textoSeguimiento(datos.seguimientos().get(v.getId()), datos.ordenes().get(v.getId()))
                        : enOtroEquipo(v),
                !problemaEn(v, equipo, datos),
                unir(repuestos.stream().filter(r -> r.getEjecucion().getId().equals(v.getId()))
                        // Cada repuesto con su próximo cambio entre paréntesis: «Rodamiento · 2 unidades (próximo a las 22.500 h)».
                        .map(r -> HojaVidaVisita.etiquetaRepuesto(r) + " · " + HojaVidaVisita.cantidadTexto(r.getCantidad(), r.getUnidad())
                                + (r.getProximoCambioFecha() != null ? " (próximo " + r.getProximoCambioFecha().format(DD_MM_YYYY) + ")"
                                        : r.getProximoCambioHoras() != null ? " (próximo a las " + miles(r.getProximoCambioHoras()) + " h)" : ""))),
                lecturas.stream().filter(l -> l.getEjecucion().getId().equals(v.getId()))
                        .map(LecturaHorasEntity::getHoras).findFirst().orElse(null),
                lecturas.stream().anyMatch(l -> l.getEjecucion().getId().equals(v.getId()) && Boolean.TRUE.equals(l.getSospechosa())),
                responsable(v), v.getCriticoOtro());
    }

    /** Se trabajó en él; false = solo se calificó cómo está (V68). */
    private static boolean intervenido(EjecucionElementoEntity m) {
        return !Boolean.FALSE.equals(m.getIntervenido());
    }

    /** La marca hace que la visita sea del equipo: se trabajó en él o ahí se señaló el problema. */
    private static boolean cuentaComoVisita(EjecucionElementoEntity m) {
        return intervenido(m) || Boolean.TRUE.equals(m.getConHallazgo());
    }

    // ---------------------------------------------------------------------
    // Cálculos
    // ---------------------------------------------------------------------

    /** Todo lo de esos equipos, cargado una vez por tipo (no una consulta por equipo). */
    private record Datos(
            Map<Long, List<EjecucionElementoEntity>> marcas,
            Map<Long, List<EjecucionRepuestoEntity>> repuestos,
            Map<Long, List<LecturaHorasEntity>> lecturas,
            Map<Long, List<EjecucionEntity>> visitas,
            Map<Long, HallazgoSeguimientoEntity> seguimientos,
            Map<Long, OrdenTrabajoEntity> ordenes,
            Map<Long, List<EjecucionMedidaEntity>> resultados) {
    }

    private Datos cargar(List<EquipoEntity> equipos, String disciplina, boolean incluirOtras) {
        List<Long> ids = equipos.stream().map(EquipoEntity::getId).toList();
        if (ids.isEmpty()) {
            return new Datos(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        }
        java.util.function.Predicate<EjecucionEntity> deLaDisciplina =
                v -> incluirOtras || disciplina == null || disciplina.equals(v.getDisciplina().getCodigo());
        Map<Long, List<EjecucionElementoEntity>> marcas = ejecucionElementoRepository.deEquipos(ids).stream()
                .filter(m -> deLaDisciplina.test(m.getEjecucion()))
                .collect(Collectors.groupingBy(m -> m.getEquipo().getId()));
        Map<Long, List<EjecucionRepuestoEntity>> repuestos = ejecucionRepuestoRepository.deEquipos(ids).stream()
                .filter(r -> deLaDisciplina.test(r.getEjecucion()))
                .collect(Collectors.groupingBy(r -> r.getEquipo().getId()));
        // Con las del motor de cada bomba de un par: la bomba lleva sus horas (D25).
        Set<Long> conHorometro = new LinkedHashSet<>(ids);
        equipos.forEach(e -> conHorometro.add(catalogoEquipos.equipoDeHoras(e).getId()));
        Map<Long, List<LecturaHorasEntity>> lecturas = lecturaHorasRepository.deEquipos(List.copyOf(conHorometro)).stream()
                .collect(Collectors.groupingBy(l -> l.getEquipo().getId()));

        // Visitas de cada equipo: las que le trabajaron algo, le cambiaron un repuesto o le leyeron horas. Un elemento
        // que solo se calificó (V68: en una visita de solo la bomba se califica también el motor) no es una visita
        // del equipo, salvo que ahí se haya señalado el problema.
        Map<Long, Map<Long, EjecucionEntity>> porEquipo = new HashMap<>();
        marcas.forEach((eq, lista) -> lista.stream().filter(SubstationHojaVidaService::cuentaComoVisita)
                .forEach(m -> agregar(porEquipo, eq, m.getEjecucion())));
        repuestos.forEach((eq, lista) -> lista.forEach(r -> agregar(porEquipo, eq, r.getEjecucion())));
        // Menos las del motor leídas en una visita que solo trabajó en su bomba: son sus horas, no una visita suya.
        Map<Long, Set<Long>> soloDeLaBomba = visitasSoloDeLaBomba(equipos, lecturas, porEquipo);
        lecturas.forEach((eq, lista) -> lista.stream().filter(l -> deLaDisciplina.test(l.getEjecucion()))
                .filter(l -> !soloDeLaBomba.getOrDefault(eq, Set.of()).contains(l.getEjecucion().getId()))
                .forEach(l -> agregar(porEquipo, eq, l.getEjecucion())));
        Map<Long, List<EjecucionEntity>> visitas = porEquipo.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, en -> new ArrayList<>(en.getValue().values())));

        List<Long> ejecucionIds = visitas.values().stream().flatMap(List::stream).map(EjecucionEntity::getId).distinct().toList();
        Map<Long, HallazgoSeguimientoEntity> seguimientos = ejecucionIds.isEmpty() ? Map.of()
                : hallazgoSeguimientoRepository.findByEjecucion_IdIn(ejecucionIds).stream()
                        .filter(HallazgoSeguimientoEntity::getStatus)
                        .collect(Collectors.toMap(s -> s.getEjecucion().getId(), Function.identity(), (a, b) -> a));
        Map<Long, OrdenTrabajoEntity> ordenes = seguimientos.isEmpty() ? Map.of()
                : ordenTrabajoRepository.vigentesDeHallazgos(List.copyOf(seguimientos.keySet())).stream()
                        .collect(Collectors.toMap(o -> o.getEjecucionOrigen().getId(), Function.identity(), (a, b) -> a));
        Map<Long, List<EjecucionMedidaEntity>> resultados = ejecucionElementoRepository.resultadosDeEquipos(ids).stream()
                .filter(x -> deLaDisciplina.test(x.getEjecucionElemento().getEjecucion()))
                .collect(Collectors.groupingBy(x -> x.getEjecucionElemento().getEquipo().getId()));
        return new Datos(marcas, repuestos, lecturas, visitas, seguimientos, ordenes, resultados);
    }

    /** Motor → visitas donde solo se le leyeron las horas porque se trabajó en la bomba de su línea. */
    private Map<Long, Set<Long>> visitasSoloDeLaBomba(List<EquipoEntity> equipos, Map<Long, List<LecturaHorasEntity>> lecturas,
            Map<Long, Map<Long, EjecucionEntity>> porEquipo) {
        Map<Long, Long> motorDeLaBomba = new HashMap<>();
        Map<Long, Set<Long>> sinNadaSuyo = new HashMap<>();
        for (EquipoEntity motor : equipos) {
            if (!EquipoEntity.ROL_MOTOR.equals(motor.getRolPar())) {
                continue;
            }
            Set<Long> suyas = porEquipo.getOrDefault(motor.getId(), Map.of()).keySet();
            Set<Long> solas = lecturas.getOrDefault(motor.getId(), List.of()).stream().map(l -> l.getEjecucion().getId())
                    .filter(id -> !suyas.contains(id)).collect(Collectors.toSet());
            if (!solas.isEmpty()) {
                catalogoEquipos.parejaDe(motor).ifPresent(bomba -> {
                    motorDeLaBomba.put(bomba.getId(), motor.getId());
                    sinNadaSuyo.put(motor.getId(), solas);
                });
            }
        }
        if (motorDeLaBomba.isEmpty()) {
            return Map.of();
        }
        Map<Long, Set<Long>> resultado = new HashMap<>();
        java.util.function.BiConsumer<Long, Long> anotar = (bombaId, visitaId) -> {
            Long motorId = motorDeLaBomba.get(bombaId);
            if (sinNadaSuyo.get(motorId).contains(visitaId)) {
                resultado.computeIfAbsent(motorId, k -> new LinkedHashSet<>()).add(visitaId);
            }
        };
        ejecucionElementoRepository.deEquipos(motorDeLaBomba.keySet())
                .forEach(m -> anotar.accept(m.getEquipo().getId(), m.getEjecucion().getId()));
        ejecucionRepuestoRepository.deEquipos(motorDeLaBomba.keySet())
                .forEach(r -> anotar.accept(r.getEquipo().getId(), r.getEjecucion().getId()));
        return resultado;
    }

    /** Lo cargado con todas las disciplinas, dejando solo las visitas de [disciplina] (las horas son del equipo). */
    private static Datos soloDe(Datos todas, String disciplina) {
        if (disciplina == null) {
            return todas;
        }
        java.util.function.Predicate<EjecucionEntity> deEsta = v -> disciplina.equals(v.getDisciplina().getCodigo());
        Map<Long, List<EjecucionElementoEntity>> marcas = filtrar(todas.marcas(), m -> deEsta.test(m.getEjecucion()));
        Map<Long, List<EjecucionRepuestoEntity>> repuestos = filtrar(todas.repuestos(), r -> deEsta.test(r.getEjecucion()));
        Map<Long, List<EjecucionEntity>> visitas = filtrar(todas.visitas(), deEsta);
        return new Datos(marcas, repuestos, todas.lecturas(), visitas, todas.seguimientos(), todas.ordenes(),
                filtrar(todas.resultados(), x -> deEsta.test(x.getEjecucionElemento().getEjecucion())));
    }

    private static <T> Map<Long, List<T>> filtrar(Map<Long, List<T>> porEquipo, java.util.function.Predicate<T> deja) {
        Map<Long, List<T>> r = new HashMap<>();
        porEquipo.forEach((k, lista) -> {
            List<T> quedan = lista.stream().filter(deja).toList();
            if (!quedan.isEmpty()) {
                r.put(k, quedan);
            }
        });
        return r;
    }

    /** Una visita para el historial del F18 de [equipo] (ver [VisitaF18]). */
    private VisitaF18 visitaF18(EjecucionEntity v, EquipoEntity equipo, Datos datos, String disciplina) {
        List<EjecucionElementoEntity> marcas = datos.marcas().getOrDefault(equipo.getId(), List.of()).stream()
                .filter(m -> m.getEjecucion().getId().equals(v.getId())).toList();
        String actividad = (v.getOrden() != null ? v.getOrden().getConsecutivo() + ": " : "")
                + nn(v.getActividad() != null ? v.getActividad().getNombre() : v.getDescripcionLibre())
                // De otra disciplina (el motor en Eléctrico): se dice cuál.
                + (disciplina != null && !disciplina.equals(v.getDisciplina().getCodigo())
                        ? " (" + nombreDisciplina(v.getDisciplina()) + ")" : "");
        String elementos = unirCon(", ", marcas.stream().filter(SubstationHojaVidaService::intervenido).map(m -> m.getElemento().getNombre()
                + (m.getDetalle() != null ? " (" + m.getDetalle() + ")" : "")
                + (HojaVidaVisita.medidasTexto(m) != null ? " [" + HojaVidaVisita.medidasTexto(m) + "]" : "")
                + (Boolean.TRUE.equals(m.getCritico()) ? " · crítico" : "")).toList());
        String descripcion = unirCon(". ", java.util.stream.Stream.of(actividad, elementos, v.getObservaciones())
                .filter(x -> x != null && !x.isBlank()).map(String::trim).toList());
        String averia = unirCon("; ", marcas.stream().filter(m -> Boolean.TRUE.equals(m.getConHallazgo()))
                .map(m -> m.getElemento().getNombre() + (m.getHallazgoDetalle() != null ? ": " + m.getHallazgoDetalle() : "")).toList());
        String repuestos = unirCon("; ", datos.repuestos().getOrDefault(equipo.getId(), List.of()).stream()
                .filter(r -> r.getEjecucion().getId().equals(v.getId()))
                .map(r -> HojaVidaVisita.etiquetaRepuesto(r) + " · " + HojaVidaVisita.cantidadTexto(r.getCantidad(), r.getUnidad())).toList());
        List<String> estado = new ArrayList<>(marcas.stream().filter(m -> m.getEstado() != null)
                .map(m -> m.getElemento().getNombre() + ": " + MarcasDeVisita.estadoLegible(m.getEstado())).toList());
        datos.lecturas().getOrDefault(equipo.getId(), List.of()).stream()
                .filter(l -> l.getEjecucion().getId().equals(v.getId())).findFirst()
                .ifPresent(l -> estado.add("Horas: " + miles(l.getHoras())
                        + (Boolean.TRUE.equals(l.getSospechosa()) ? " (no cuadra con la lectura anterior: revisar)" : "")));
        LocalDate inicio = v.getOrden() != null && v.getOrden().getCreadoEn() != null
                && v.getOrden().getCreadoEn().toLocalDate().isBefore(v.getFecha())
                ? v.getOrden().getCreadoEn().toLocalDate() : v.getFecha();
        return new VisitaF18(inicio, v.getFecha(), descripcion, averia, repuestos, unirCon(" · ", estado), responsable(v));
    }

    private static String nombreDisciplina(com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity d) {
        return d.getNombre() != null ? d.getNombre() : d.getCodigo();
    }

    /** De la más vieja a la más nueva, como el papel (Java 17: sin List.reversed()). */
    private static <T> List<T> alReves(List<T> lista) {
        List<T> copia = new ArrayList<>(lista);
        java.util.Collections.reverse(copia);
        return copia;
    }

    /** Los textos unidos con [separador]; null si no hay ninguno. */
    private static String unirCon(String separador, List<String> textos) {
        return textos.isEmpty() ? null : String.join(separador, textos);
    }

    private static String nn(String texto) {
        return texto == null ? "" : texto;
    }

    private static void agregar(Map<Long, Map<Long, EjecucionEntity>> porEquipo, Long equipoId, EjecucionEntity v) {
        porEquipo.computeIfAbsent(equipoId, k -> new LinkedHashMap<>()).putIfAbsent(v.getId(), v);
    }

    /** Lo que se calcula de un equipo para la tabla, el modal y el Excel. */
    private record Resumen(String estado, LocalDate ultimaVisita, Set<Long> visitasAnio, List<EjecucionEntity> hallazgosAbiertos,
            List<EjecucionRepuestoEntity> vigentes, HojaVidaProximoCambio proximo, Integer horas,
            List<EjecucionMedidaEntity> fueraDeTolerancia) {
    }

    private Resumen resumen(EquipoEntity e, Datos datos, int año) {
        List<EjecucionEntity> visitas = datos.visitas().getOrDefault(e.getId(), List.of());
        LocalDate ultimaVisita = visitas.stream().map(EjecucionEntity::getFecha).max(Comparator.naturalOrder()).orElse(null);
        Set<Long> delAnio = visitas.stream().filter(v -> v.getFecha().getYear() == año).map(EjecucionEntity::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<EjecucionEntity> abiertos = visitas.stream()
                .filter(v -> {
                    HallazgoSeguimientoEntity s = datos.seguimientos().get(v.getId());
                    return s != null && !"RESUELTO".equals(s.getEstado()) && problemaEn(v, e, datos);
                })
                .sorted(POR_FECHA_DESC)
                .toList();
        Integer horas = CatalogoEquipos.horasActuales(datos.lecturas().get(catalogoEquipos.equipoDeHoras(e).getId()));

        // El último cambio de cada repuesto es el que manda; los anteriores ya se reemplazaron.
        Map<String, EjecucionRepuestoEntity> vigentes = new LinkedHashMap<>();
        for (EjecucionRepuestoEntity r : datos.repuestos().getOrDefault(e.getId(), List.of())) {
            vigentes.putIfAbsent(claveRepuesto(r), r);
        }
        sinLasPiezasDeUnCambioTotal(vigentes.values());
        HojaVidaProximoCambio proximo = vigentes.values().stream()
                .filter(r -> r.getProximoCambioFecha() != null || r.getProximoCambioHoras() != null)
                .sorted(Comparator.comparingInt((EjecucionRepuestoEntity r) -> prioridadRepuesto(estadoRepuesto(r, horas)))
                        .thenComparing(EjecucionRepuestoEntity::getProximoCambioFecha, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(EjecucionRepuestoEntity::getProximoCambioHoras, Comparator.nullsLast(Comparator.naturalOrder())))
                .findFirst()
                .map(r -> {
                    String estado = estadoRepuesto(r, horas);
                    // «Cambio total» solo no dice de qué: «Sello mecánico · cambio total» (revisión 2026-12-21).
                    String nombre = Boolean.TRUE.equals(r.getElementoCompleto())
                            ? r.getElemento().getNombre() + " · cambio total" : HojaVidaVisita.nombreRepuesto(r);
                    return new HojaVidaProximoCambio(nombre, r.getElemento().getNombre(),
                            r.getProximoCambioFecha(), r.getProximoCambioHoras(), "VENCIDO".equals(estado), "ESTE_MES".equals(estado));
                })
                .orElse(null);

        List<EjecucionMedidaEntity> fuera = fueraDeTolerancia(datos.resultados().getOrDefault(e.getId(), List.of()));
        String estado = !abiertos.isEmpty() ? HojaVidaEquipoFila.HALLAZGO_ABIERTO
                : proximo != null && (proximo.vencido() || proximo.esteMes()) ? HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR
                : !fuera.isEmpty() ? HojaVidaEquipoFila.ALINEACION_FUERA
                : delAnio.isEmpty() ? HojaVidaEquipoFila.SIN_VISITAS
                : HojaVidaEquipoFila.SIN_NOVEDAD;
        return new Resumen(estado, ultimaVisita, delAnio, abiertos, new ArrayList<>(vigentes.values()), proximo, horas, fuera);
    }

    /**
     * Los resultados que hoy siguen «Fuera de tolerancia»: de cada medida manda el más reciente, así que volver a
     * alinear lo quita. Sale de lo medido (D13): vale para cualquier elemento con un resultado que tenga esa opción.
     */
    static List<EjecucionMedidaEntity> fueraDeTolerancia(List<EjecucionMedidaEntity> delMasReciente) {
        Map<Long, EjecucionMedidaEntity> ultimos = new LinkedHashMap<>();
        delMasReciente.forEach(x -> ultimos.putIfAbsent(x.getMedida().getId(), x));
        return ultimos.values().stream().filter(x -> ClaveNombre.de(x.getValor()).startsWith(FUERA_DE_TOLERANCIA)).toList();
    }

    /**
     * ¿El hallazgo de esta visita es de este equipo? Si el operario señaló dónde está el problema (V57),
     * solo de los equipos señalados; si no lo señaló (visitas anteriores), de todos los que tocó.
     */
    private static boolean problemaEn(EjecucionEntity v, EquipoEntity e, Datos datos) {
        boolean señalado = v.getElementos().stream().anyMatch(m -> Boolean.TRUE.equals(m.getConHallazgo()));
        if (señalado) {
            return !problemasDe(v, e, datos).isEmpty();
        }
        // Sin señalar cuenta para lo que se trabajó, no para un equipo que solo se calificó (V68).
        List<EjecucionElementoEntity> suyas = datos.marcas().getOrDefault(e.getId(), List.of()).stream()
                .filter(m -> m.getEjecucion().getId().equals(v.getId())).toList();
        return suyas.isEmpty() || suyas.stream().anyMatch(SubstationHojaVidaService::intervenido);
    }

    /** «Hallazgo en otro equipo: Motor eléctrico 4»: la visita tuvo hallazgo, pero no en este equipo. */
    private static String enOtroEquipo(EjecucionEntity v) {
        String donde = unir(v.getElementos().stream()
                .filter(m -> Boolean.TRUE.equals(m.getConHallazgo()))
                .map(m -> m.getEquipo() != null ? m.getEquipo().getNombre() : m.getConjunto().getNombre())
                .distinct());
        return "Hallazgo en otro equipo" + (donde != null ? ": " + donde : "");
    }

    /** Los elementos de este equipo donde se señaló el problema de la visita. */
    private static List<EjecucionElementoEntity> problemasDe(EjecucionEntity v, EquipoEntity e, Datos datos) {
        return datos.marcas().getOrDefault(e.getId(), List.of()).stream()
                .filter(m -> m.getEjecucion().getId().equals(v.getId()) && Boolean.TRUE.equals(m.getConHallazgo()))
                .toList();
    }

    /** «en «Borneras de potencia»: borne T2 recalentado» o «: <observaciones>» si no se señaló el elemento. */
    private static String dondeYQue(EjecucionEntity v, List<EjecucionElementoEntity> problemas) {
        if (problemas.isEmpty()) {
            return ": " + frase(v.getObservaciones());
        }
        String donde = problemas.stream().map(m -> "«" + m.getElemento().getNombre() + "»").distinct()
                .collect(Collectors.joining(" y "));
        String que = problemas.stream().map(EjecucionElementoEntity::getHallazgoDetalle).filter(Objects::nonNull)
                .collect(Collectors.joining("; "));
        return " en " + donde + ": " + (que.isBlank() ? frase(v.getObservaciones()) : frase(que));
    }

    /**
     * Un cambio total del elemento (el elemento entero nuevo) también reemplaza las piezas sueltas que se le
     * habían cambiado antes: su próximo cambio ya no cuenta. Las que se pusieron en la misma visita o después
     * sí siguen. Recibe los vigentes del más reciente al más viejo.
     */
    static void sinLasPiezasDeUnCambioTotal(Collection<EjecucionRepuestoEntity> vigentes) {
        Map<String, EjecucionRepuestoEntity> ultimoTotal = new HashMap<>();
        for (EjecucionRepuestoEntity r : vigentes) {
            if (Boolean.TRUE.equals(r.getElementoCompleto())) {
                ultimoTotal.putIfAbsent(claveElemento(r), r);
            }
        }
        vigentes.removeIf(r -> {
            EjecucionRepuestoEntity total = ultimoTotal.get(claveElemento(r));
            return total != null && !Boolean.TRUE.equals(r.getElementoCompleto()) && antesQue(r, total);
        });
    }

    private static String claveElemento(EjecucionRepuestoEntity r) {
        return (r.getConjunto() != null ? r.getConjunto().getId() : "-") + ":" + r.getElemento().getId();
    }

    private static boolean antesQue(EjecucionRepuestoEntity r, EjecucionRepuestoEntity otro) {
        int porFecha = r.getEjecucion().getFecha().compareTo(otro.getEjecucion().getFecha());
        return porFecha < 0 || (porFecha == 0 && r.getEjecucion().getId() < otro.getEjecucion().getId());
    }

    /** El mismo repuesto del mismo elemento: por catálogo, o por nombre si fue «Cambio total». */
    private static String claveRepuesto(EjecucionRepuestoEntity r) {
        return r.getElemento().getId() + ":" + (r.getRepuesto() != null ? "r" + r.getRepuesto().getId()
                : "n" + ClaveNombre.de(r.getRepuestoNombre()));
    }

    /** VENCIDO, ESTE_MES, AL_DIA o SIN_FECHA según el próximo cambio guardado y las horas actuales. */
    private String estadoRepuesto(EjecucionRepuestoEntity r, Integer horasActuales) {
        LocalDate hoy = calendario.hoy();
        if (r.getProximoCambioFecha() != null) {
            if (!r.getProximoCambioFecha().isAfter(hoy)) {
                return "VENCIDO";
            }
            return r.getProximoCambioFecha().getYear() == hoy.getYear()
                    && r.getProximoCambioFecha().getMonth() == hoy.getMonth() ? "ESTE_MES" : "AL_DIA";
        }
        if (r.getProximoCambioHoras() != null) {
            return horasActuales != null && horasActuales >= r.getProximoCambioHoras() ? "VENCIDO" : "AL_DIA";
        }
        return "SIN_FECHA";
    }

    private static int prioridadRepuesto(String estado) {
        return switch (estado) {
            case "VENCIDO" -> 0;
            case "ESTE_MES" -> 1;
            case "AL_DIA" -> 2;
            default -> 3;
        };
    }

    private static int prioridad(String estado) {
        return switch (estado) {
            case HojaVidaEquipoFila.HALLAZGO_ABIERTO -> 0;
            case HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR -> 1;
            case HojaVidaEquipoFila.ALINEACION_FUERA -> 2;
            case HojaVidaEquipoFila.SIN_VISITAS -> 3;
            default -> 4;
        };
    }

    private static final Comparator<EjecucionEntity> POR_FECHA_DESC =
            Comparator.comparing(EjecucionEntity::getFecha).thenComparing(EjecucionEntity::getId).reversed();

    // ---------------------------------------------------------------------
    // Textos (los mismos en la web y en el Excel)
    // ---------------------------------------------------------------------

    /** «Cronograma», «Imprevisto» u «Orden OT-EB-00231». */
    static String origen(EjecucionEntity v) {
        if (v.getOrden() != null) {
            return "Orden " + v.getOrden().getConsecutivo();
        }
        return v.getProgramacion() != null ? "Cronograma" : "Imprevisto";
    }

    static String responsable(EjecucionEntity v) {
        var u = v.getUsuario();
        return u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getUsername();
    }

    private static String textoOrden(OrdenTrabajoEntity orden) {
        if (orden == null) {
            return "Sin orden de trabajo.";
        }
        String estado = switch (orden.getEstado()) {
            case OrdenTrabajoEntity.ASIGNADA -> orden.getAsignadoA() != null
                    ? "asignada a " + nombre(orden.getAsignadoA().getFullName(), orden.getAsignadoA().getUsername())
                    : "asignada a cualquier operario";
            case OrdenTrabajoEntity.POR_VERIFICAR -> "por verificar";
            case OrdenTrabajoEntity.CERRADA -> "cerrada";
            default -> orden.getEstado().toLowerCase().replace('_', ' ');
        };
        return "Orden " + orden.getConsecutivo() + " " + estado + ".";
    }

    private static String textoSeguimiento(HallazgoSeguimientoEntity s, OrdenTrabajoEntity orden) {
        if (s == null) {
            return null;
        }
        String base = "RESUELTO".equals(s.getEstado()) ? "Hallazgo cerrado" : "Hallazgo abierto";
        return orden == null ? base : base + " · " + textoOrden(orden).replace(".", "");
    }

    /** «6 meses», «2 años», «2.000 horas»: la del repuesto, o la del elemento si fue «Cambio total» (V58). */
    private String vidaUtil(EjecucionRepuestoEntity r) {
        CatalogoRepuestos.Vida vida = catalogoRepuestos.vidaDe(r);
        if (vida.meses() != null) {
            int m = vida.meses();
            return m % 12 == 0 ? (m / 12) + (m == 12 ? " año" : " años") : m + (m == 1 ? " mes" : " meses");
        }
        return vida.horas() != null ? miles(vida.horas()) + " horas" : null;
    }

    /** «22.500» (separador de miles, como la web y el móvil). */
    static String miles(Integer n) {
        return n == null ? "—" : String.format(java.util.Locale.forLanguageTag("es-CO"), "%,d", n);
    }

    private String vidaUtilEntreParentesis(EjecucionRepuestoEntity r) {
        String vida = vidaUtil(r);
        return vida == null ? "" : " (se cambia cada " + vida + ")";
    }

    private static String frase(String texto) {
        if (texto == null || texto.isBlank()) {
            return "sin observaciones.";
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        if (limpio.length() > LARGO_FRASE) {
            limpio = limpio.substring(0, LARGO_FRASE).trim() + "…";
        }
        return limpio.endsWith(".") || limpio.endsWith("…") ? limpio : limpio + ".";
    }

    private static String nombre(String completo, String usuario) {
        return completo != null && !completo.isBlank() ? completo : usuario;
    }

    private static String unir(Stream<String> textos) {
        String unido = textos.filter(Objects::nonNull).distinct().collect(Collectors.joining(", "));
        return unido.isEmpty() ? null : unido;
    }

    /** Sus conjuntos de la disciplina, en orden; sin disciplina, el de origen (como antes de V59). */
    private static List<ConjuntoEntity> conjuntosDeLaDisciplina(EquipoEntity e, String disciplina) {
        if (disciplina == null) {
            return List.of(e.getConjunto());
        }
        return e.conjuntosVigentes().stream()
                .filter(c -> disciplina.equals(c.getDisciplina().getCodigo()))
                .sorted(Comparator.comparing((ConjuntoEntity c) -> !c.getId().equals(e.getConjunto().getId()))
                        .thenComparing(ConjuntoEntity::getId))
                .toList();
    }

    private static boolean deDisciplina(EquipoEntity e, String disciplina) {
        return disciplina == null || e.getDisciplinas().stream().map(DisciplinaEntity::getCodigo).anyMatch(disciplina::equals);
    }

    private EquipoEntity buscarEquipo(Long id) {
        return equipoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Equipo no encontrado: " + id));
    }

    /** Un equipo de la estación con todo lo que muestran el Excel y el F18. */
    public record FichaEquipo(HojaVidaEquipoFila fila, HojaVidaEquipoResponse hoja, List<HojaVidaVisitaResponse> visitas,
                              List<VisitaF18> f18) {
    }

    /**
     * Una visita en el historial del F18 (plan Electromecánico 5.5), de la más vieja a la más nueva y de cualquier
     * disciplina: la ficha es de la máquina. Textos listos para la celda; null = celda vacía.
     *
     * @param descripcion «OT-…: actividad», lo marcado en este equipo (con medidas por grupo y «crítico») y las
     *                    observaciones, con cualquier resultado
     * @param averia      solo «¿Dónde está el problema?» y «¿Qué le encontraste?» de este equipo
     * @param repuestos   lo cambiado en este equipo, sin el próximo cambio (ese va en el preventivo)
     * @param estado      cómo quedó cada elemento (Bueno, Regular o Malo) y las horas: «Observaciones sobre el estado»
     */
    public record VisitaF18(LocalDate inicio, LocalDate termina, String descripcion, String averia, String repuestos,
                            String estado, String responsable) {
    }

    /** La hoja de vida de una estación con la ficha de cada equipo. */
    public record FichasEstacion(HojaVidaEstacionResponse estacion, List<FichaEquipo> fichas) {
    }

    /**
     * Para el Excel y el F18: la tabla de la estación y, por cada equipo y en el orden de la tabla, su hoja de vida
     * y sus visitas del año (de la más reciente a la más vieja). Una sola carga para todos los equipos: antes eran
     * dos cargas completas por equipo (unas 250 consultas en una estación de 25 equipos).
     */
    @Transactional(readOnly = true)
    public FichasEstacion fichasDeEstacion(Long estacionId, String disciplina, Integer anio) {
        EstacionEntity estacion = estacionRepository.findById(estacionId)
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + estacionId));
        int año = anio != null ? anio : calendario.anioActual();
        List<EquipoEntity> equipos = equipoRepository.deEstacion(estacionId, false).stream()
                .filter(e -> deDisciplina(e, disciplina))
                .toList();
        // Una sola carga con las visitas de todas las disciplinas: el F18 es de la máquina (un motor lleva las de
        // Eléctrico y Electromecánico); la tabla, las cifras y la hoja de vida siguen siendo de la disciplina pedida.
        Datos todas = cargar(equipos, disciplina, true);
        Datos datos = soloDe(todas, disciplina);
        Tabla t = tabla(equipos, datos, año, disciplina, Map.of());
        Map<Long, EquipoEntity> porId = equipos.stream().collect(Collectors.toMap(EquipoEntity::getId, Function.identity()));
        Map<Long, EquipoResponse> ficha = catalogoEquipos.conUltimaLectura(equipos).stream()
                .collect(Collectors.toMap(EquipoResponse::id, Function.identity()));
        Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto = new HashMap<>();
        List<FichaEquipo> fichas = t.filas().stream().map(f -> {
            EquipoEntity e = porId.get(f.equipoId());
            return new FichaEquipo(f, hojaDe(e, datos, año, disciplina, ficha.get(e.getId()), elementosPorConjunto),
                    visitasFiltradas(e, datos, año, false).stream().map(v -> visitaDe(v, e, datos)).toList(),
                    alReves(visitasFiltradas(e, todas, año, false)).stream().map(v -> visitaF18(v, e, todas, disciplina)).toList());
        }).toList();
        return new FichasEstacion(new HojaVidaEstacionResponse(estacion.getId(), estacion.getNombre(), disciplina, año,
                t.cifras(), t.filas()), fichas);
    }
}
