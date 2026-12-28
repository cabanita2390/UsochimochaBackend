package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.ActividadRequest;
import com.app.usochicamochabackend.substation.application.dto.ActividadResponse;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.DisciplinaRequest;
import com.app.usochicamochabackend.substation.application.dto.DisciplinaResponse;
import com.app.usochicamochabackend.substation.application.dto.EstacionRequest;
import com.app.usochicamochabackend.substation.application.dto.EstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ProgramacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SubstationCatalogAdminService implements SubstationCatalogAdminUseCase {

    private static final Locale ES = Locale.forLanguageTag("es-CO");

    private final EstacionRepository estacionRepository;
    private final ActividadRepository actividadRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final ProgramacionRepository programacionRepository;
    private final SaveActionUseCase saveActionUseCase;
    private final CalendarioMantenimiento calendario;
    private final EjecucionRepository ejecucionRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final ElementoRepository elementoRepository;
    private final PlantillaTipos plantillaTipos;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.TipoEquipoRepository tipoEquipoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoElementos catalogoElementos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CatalogoMedidas catalogoMedidas;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository equipoRepository;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.ListaRepuestosRepository listaRepuestosRepository;

    // ---------------------------------------------------------------------
    // Disciplinas
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<DisciplinaResponse> listarDisciplinas() {
        return disciplinaRepository.findAllByOrderByOrdenAscCodigoAsc().stream()
                .map(DisciplinaResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional
    public DisciplinaResponse actualizarDisciplina(String codigo,
            DisciplinaRequest request, UserPrincipal usuario) {
        DisciplinaEntity d = disciplinaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Disciplina inexistente: " + codigo));
        String nombre = d.getNombre() != null ? d.getNombre() : codigo;

        boolean capturaMovil = valorNuevo(request.capturaMovil(), d.getCapturaMovil());
        String conjuntos = request.conjuntos() != null ? request.conjuntos().trim().toUpperCase(Locale.ROOT) : d.getConjuntos();
        if (!Set.of(DisciplinaEntity.CONJUNTOS_NO, DisciplinaEntity.CONJUNTOS_OPCIONAL, DisciplinaEntity.CONJUNTOS_OBLIGATORIO)
                .contains(conjuntos)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Conjuntos debe ser NO, OPCIONAL u OBLIGATORIO");
        }
        boolean usaEquipos = valorNuevo(request.usaEquipos(), d.getUsaEquipos());
        boolean usaRepuestos = valorNuevo(request.usaRepuestos(), d.getUsaRepuestos());
        boolean usaCriticos = valorNuevo(request.usaCriticos(), d.getUsaCriticos());
        boolean usaEstado = valorNuevo(request.usaEstado(), d.getUsaEstado());
        boolean conConjuntos = !DisciplinaEntity.CONJUNTOS_NO.equals(conjuntos);
        boolean usaElementos = Boolean.TRUE.equals(d.getUsaElementos());

        // Lo que depende de otra cosa: los equipos viven en conjuntos, los repuestos en la hoja de vida
        // de un equipo, y el crítico y el estado se guardan en cada elemento marcado.
        if (usaEquipos && !conConjuntos) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para que sus equipos tengan hoja de vida, la visita tiene que elegir conjunto");
        }
        if (usaRepuestos && !usaEquipos) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Los repuestos se anotan en la hoja de vida de un equipo: primero «¿Sus equipos tienen hoja de vida?»");
        }
        if ((usaCriticos || usaEstado) && !usaElementos) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El componente crítico y el estado se preguntan por elemento, y " + nombre + " no marca elementos");
        }
        // No dejar huérfano lo que ya está cargado.
        if (!conConjuntos && !DisciplinaEntity.CONJUNTOS_NO.equals(d.getConjuntos())) {
            int activos = conjuntoRepository.findByDisciplina_CodigoAndStatusTrueOrderByNombreAsc(codigo).size();
            if (activos > 0) {
                throw conflicto(nombre + " tiene " + activos + (activos == 1 ? " conjunto activo" : " conjuntos activos")
                        + ": desactívalos antes de dejar de pedir conjunto");
            }
        }
        if (!usaEquipos && Boolean.TRUE.equals(d.getUsaEquipos())) {
            int activos = equipoRepository.activosDeDisciplina(codigo).size();
            if (activos > 0) {
                throw conflicto(nombre + " tiene " + activos + (activos == 1 ? " equipo activo" : " equipos activos")
                        + ": dalos de baja antes de quitarle la hoja de vida");
            }
        }

        List<String> cambios = new java.util.ArrayList<>();
        if (capturaMovil != Boolean.TRUE.equals(d.getCapturaMovil())) cambios.add("celular " + siNo(capturaMovil));
        if (!conjuntos.equals(d.getConjuntos())) cambios.add("conjuntos " + conjuntos);
        if (usaEquipos != Boolean.TRUE.equals(d.getUsaEquipos())) cambios.add("hoja de vida " + siNo(usaEquipos));
        if (usaRepuestos != Boolean.TRUE.equals(d.getUsaRepuestos())) cambios.add("repuestos " + siNo(usaRepuestos));
        if (usaCriticos != Boolean.TRUE.equals(d.getUsaCriticos())) cambios.add("críticos " + siNo(usaCriticos));
        if (usaEstado != Boolean.TRUE.equals(d.getUsaEstado())) cambios.add("estado " + siNo(usaEstado));
        if (cambios.isEmpty()) {
            return DisciplinaResponse.fromEntity(d);
        }
        d.setCapturaMovil(capturaMovil);
        d.setConjuntos(conjuntos);
        d.setUsaEquipos(usaEquipos);
        d.setUsaRepuestos(usaRepuestos);
        d.setUsaCriticos(usaCriticos);
        d.setUsaEstado(usaEstado);
        DisciplinaEntity guardada = disciplinaRepository.save(d);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha cambiado cómo se registra " + nombre + ": "
                + String.join(", ", cambios));
        return DisciplinaResponse.fromEntity(guardada);
    }

    private static boolean valorNuevo(Boolean pedido, Boolean actual) {
        return pedido != null ? pedido : Boolean.TRUE.equals(actual);
    }

    private static String siNo(boolean v) {
        return v ? "sí" : "no";
    }

    // ---------------------------------------------------------------------
    // Estaciones
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<EstacionResponse> listarEstaciones(boolean incluirInactivas) {
        List<EstacionEntity> estaciones = incluirInactivas
                ? estacionRepository.findAllByOrderByNombreAsc()
                : estacionRepository.findByStatusTrueOrderByNombreAsc();
        return estaciones.stream()
                .map(EstacionResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional
    public EstacionResponse crearEstacion(EstacionRequest request, UserPrincipal usuario) {
        String nombre = normalizarNombre(request.nombre());
        validarEstacionUnica(nombre, null);

        EstacionEntity guardada = estacionRepository.save(EstacionEntity.builder()
                .nombre(nombre)
                .tipo(request.tipo())
                .frecuenciaBase(request.frecuenciaBase())
                .build());

        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado la estación " + nombre);
        return EstacionResponse.fromEntity(guardada);
    }

    @Override
    @Transactional
    public EstacionResponse actualizarEstacion(Long id, EstacionRequest request, UserPrincipal usuario) {
        EstacionEntity estacion = buscarEstacion(id);
        String nombre = normalizarNombre(request.nombre());
        validarEstacionUnica(nombre, id);

        estacion.setNombre(nombre);
        estacion.setTipo(request.tipo());
        estacion.setFrecuenciaBase(request.frecuenciaBase());
        EstacionEntity guardada = estacionRepository.save(estacion);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado la estación " + nombre);
        return EstacionResponse.fromEntity(guardada);
    }

    @Override
    @Transactional
    public EstacionResponse cambiarEstadoEstacion(Long id, boolean activa, UserPrincipal usuario) {
        EstacionEntity estacion = buscarEstacion(id);
        boolean reactivada = activa && !estacion.getStatus();
        estacion.setStatus(activa);
        EstacionEntity guardada = estacionRepository.save(estacion);
        List<ProgramacionEntity> citas = programacionRepository.findByEstacion_IdAndStatusTrueAndEstadoNot(id, ProgramacionEntity.RETIRADA);
        Integer retiradas = activa ? null : retirarCitasFuturas(citas);
        int restauradas = reactivada ? restaurarCitasFuturas(citas) : 0;

        saveActionUseCase.save("El usuario " + usuario.username() + " ha "
                + (activa ? "reactivado" : "desactivado") + " la estación " + estacion.getNombre()
                + (retiradas != null && retiradas > 0 ? " (" + retiradas + " citas futuras quedan para quitar al publicar)" : "")
                + (restauradas > 0 ? " (" + restauradas + " citas vuelven al cronograma)" : ""));
        return EstacionResponse.fromEntity(guardada, retiradas);
    }

    // ---------------------------------------------------------------------
    // Actividades
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ActividadResponse> listarActividades(String disciplina, boolean incluirInactivas) {
        List<ActividadEntity> actividades;
        if (incluirInactivas) {
            actividades = disciplina == null
                    ? actividadRepository.findAllByOrderByNombreAsc()
                    : actividadRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina);
        } else {
            actividades = disciplina == null
                    ? actividadRepository.findByCapturaMovilHabilitadaTrueAndStatusTrueOrderByNombreAsc()
                    : actividadRepository.findByDisciplina_CodigoAndCapturaMovilHabilitadaTrueAndStatusTrueOrderByNombreAsc(disciplina);
        }

        Map<Long, Integer> citasPorActividad = programacionRepository
                .contarCitasPorActividad(calendario.anioActual()).stream()
                .collect(Collectors.toMap(fila -> (Long) fila[0], fila -> ((Long) fila[1]).intValue()));

        java.util.Set<Long> usadas = new java.util.HashSet<>(programacionRepository.actividadesProgramadas());
        usadas.addAll(ejecucionRepository.actividadesEjecutadas());
        return actividades.stream()
                .map(a -> ActividadResponse.fromEntity(a, citasPorActividad.getOrDefault(a.getId(), 0),
                        usadas.contains(a.getId()), null))
                .toList();
    }

    @Override
    @Transactional
    public ActividadResponse crearActividad(ActividadRequest request, UserPrincipal usuario) {
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        String nombre = normalizarNombre(request.nombre());
        validarActividadUnica(nombre, disciplina, null);

        ActividadEntity guardada = actividadRepository.save(ActividadEntity.builder()
                .nombre(nombre)
                .disciplina(disciplina)
                .capturaMovilHabilitada(request.capturaMovilHabilitada())
                .nombreCorto(normalizarNombreCorto(request.nombreCorto()))
                .build());

        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado la actividad " + nombre
                + " (" + disciplina.getCodigo() + ")");
        // Recién creada: todavía no tiene citas.
        return ActividadResponse.fromEntity(guardada, 0);
    }

    @Override
    @Transactional
    public ActividadResponse actualizarActividad(Long id, ActividadRequest request, UserPrincipal usuario) {
        ActividadEntity actividad = buscarActividad(id);
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        String nombre = normalizarNombre(request.nombre());
        validarActividadUnica(nombre, disciplina, id);

        // Una actividad ya usada no cambia de disciplina: sus citas desaparecerían del móvil
        // (que filtra por disciplina) y sus ejecuciones quedarían en otra.
        if (!actividad.getDisciplina().getId().equals(disciplina.getId()) && enUso(id)) {
            throw conflicto("No se puede cambiar la disciplina: la actividad ya tiene citas o ejecuciones registradas");
        }

        actividad.setNombre(nombre);
        actividad.setDisciplina(disciplina);
        actividad.setCapturaMovilHabilitada(request.capturaMovilHabilitada());
        actividad.setNombreCorto(normalizarNombreCorto(request.nombreCorto()));
        ActividadEntity guardada = actividadRepository.save(actividad);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado la actividad " + nombre
                + " (" + disciplina.getCodigo() + ")");
        return ActividadResponse.fromEntity(guardada, citasDelAnio(id), enUso(id), null);
    }

    @Override
    @Transactional
    public ActividadResponse cambiarEstadoActividad(Long id, boolean activa, UserPrincipal usuario) {
        ActividadEntity actividad = buscarActividad(id);
        boolean reactivada = activa && !actividad.getStatus();
        actividad.setStatus(activa);
        ActividadEntity guardada = actividadRepository.save(actividad);
        List<ProgramacionEntity> citas = programacionRepository.findByActividad_IdAndStatusTrueAndEstadoNot(id, ProgramacionEntity.RETIRADA);
        Integer retiradas = activa ? null : retirarCitasFuturas(citas);
        int restauradas = reactivada ? restaurarCitasFuturas(citas) : 0;

        saveActionUseCase.save("El usuario " + usuario.username() + " ha "
                + (activa ? "reactivado" : "desactivado") + " la actividad " + actividad.getNombre()
                + (retiradas != null && retiradas > 0 ? " (" + retiradas + " citas futuras quedan para quitar al publicar)" : "")
                + (restauradas > 0 ? " (" + restauradas + " citas vuelven al cronograma)" : ""));
        return ActividadResponse.fromEntity(guardada, citasDelAnio(id), enUso(id), retiradas);
    }

    // ---------------------------------------------------------------------
    // Conjuntos (Eléctrico: "Tipo de conjunto intervenido")
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ItemCatalogoResponse> listarConjuntos(String disciplina, boolean incluirInactivas) {
        return listarConjuntos(disciplina, incluirInactivas, false, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItemCatalogoResponse> listarConjuntos(String disciplina, boolean incluirInactivas, boolean conTipos,
            boolean conPiezas) {
        List<ConjuntoEntity> conjuntos;
        if (incluirInactivas) {
            conjuntos = disciplina == null
                    ? conjuntoRepository.findAllByOrderByNombreAsc()
                    : conjuntoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina);
        } else {
            conjuntos = disciplina == null
                    ? conjuntoRepository.findByStatusTrueOrderByNombreAsc()
                    : conjuntoRepository.findByDisciplina_CodigoAndStatusTrueOrderByNombreAsc(disciplina);
        }
        Map<Long, List<ElementoDeConjuntoResponse>> elementos =
                catalogoElementos.elementosPorConjunto(conjuntos.stream().map(ConjuntoEntity::getId).toList(), conTipos, conPiezas);
        return conjuntos.stream()
                .map(c -> ItemCatalogoResponse.fromEntity(c, conjuntoRepository.enUso(c.getId()),
                        elementos.getOrDefault(c.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional
    public ItemCatalogoResponse crearConjunto(ItemCatalogoRequest request, UserPrincipal usuario) {
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        validarUsaConjuntos(disciplina);
        String nombre = normalizarNombre(request.nombre());
        validarUnico(conjuntoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()),
                ConjuntoEntity::getId, ConjuntoEntity::getNombre, nombre, null, "el conjunto", disciplina);

        ConjuntoEntity conjunto = ConjuntoEntity.builder()
                .nombre(nombre)
                .disciplina(disciplina)
                .icono(validarIcono(request.icono()))
                // Un par tiene motor y bomba por línea: siempre varios por instalación.
                .variosEquipos(Boolean.TRUE.equals(request.variosEquipos()) || Boolean.TRUE.equals(request.esPar()))
                .llevaHoras(Boolean.TRUE.equals(request.llevaHoras()))
                .esPar(Boolean.TRUE.equals(request.esPar()))
                .build();
        // El tipo de los equipos que nacen con la primera visita (en un par, el del motor y el de la bomba) se elige
        // también al crearlo, no solo al editarlo (prueba conjunta 2026-12-23: se perdía).
        var tipoMotor = request.tipoEquipoId() != null ? tipoPorDefecto(request.tipoEquipoId()) : null;
        var tipoBomba = Boolean.TRUE.equals(conjunto.getEsPar()) && request.tipoEquipoBombaId() != null
                ? tipoPorDefecto(request.tipoEquipoBombaId()) : null;
        revisarTiposPorDefecto(conjunto, tipoMotor, tipoBomba);
        conjunto.setTipoEquipo(tipoMotor);
        conjunto.setTipoEquipoBomba(tipoBomba);
        ConjuntoEntity guardado = conjuntoRepository.saveAndFlush(conjunto);
        if (tipoMotor != null || tipoBomba != null) {
            java.util.List<com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity> tipos =
                    new java.util.ArrayList<>();
            tipos.add(tipoMotor);
            tipos.add(tipoBomba);
            plantillaTipos.sincronizar(tipos);
        }

        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el conjunto " + nombre
                + " (" + disciplina.getCodigo() + ")");
        return ItemCatalogoResponse.fromEntity(guardado, false, List.of());
    }

    @Override
    @Transactional
    public ItemCatalogoResponse actualizarConjunto(Long id, ItemCatalogoRequest request, UserPrincipal usuario) {
        ConjuntoEntity conjunto = conjuntoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado: " + id));
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        String nombre = normalizarNombre(request.nombre());
        validarUnico(conjuntoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()),
                ConjuntoEntity::getId, ConjuntoEntity::getNombre, nombre, id, "el conjunto", disciplina);
        verificarVersion(conjunto, request.version());
        if (!conjunto.getDisciplina().getId().equals(disciplina.getId())) {
            validarUsaConjuntos(disciplina);
        }
        boolean enUso = conjuntoRepository.enUso(id);
        // Ya marcado en visitas: cambiarlo de disciplina dejaría esas visitas con un conjunto ajeno.
        if (!conjunto.getDisciplina().getId().equals(disciplina.getId()) && enUso) {
            throw conflicto("No se puede cambiar la disciplina: el conjunto ya está registrado en visitas");
        }
        // Con varios equipos en una estación, pasar a «uno por estación» haría que el móvil deje de preguntar
        // «¿Cuál?» y que todas las visitas caigan en el primer equipo sin que nadie lo note.
        boolean seraPar = request.esPar() != null ? request.esPar() : Boolean.TRUE.equals(conjunto.getEsPar());
        if (seraPar && Boolean.FALSE.equals(request.variosEquipos())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Un conjunto por par motor-bomba tiene varios equipos por estación");
        }
        if (Boolean.TRUE.equals(conjunto.getVariosEquipos()) && Boolean.FALSE.equals(request.variosEquipos())) {
            List<Object[]> conVarios = equipoRepository.estacionesConVarios(id);
            if (!conVarios.isEmpty()) {
                Object[] primera = conVarios.get(0);
                int mas = conVarios.size() - 1;
                String otras = mas > 0 ? " (y " + mas + (mas == 1 ? " estación más)" : " estaciones más)") : "";
                throw conflicto("No se puede desmarcar «Hay varios por estación»: " + primera[0] + " tiene " + primera[1]
                        + " equipos activos de «" + conjunto.getNombre() + "»" + otras
                        + ". Si se desmarcara, todas las visitas irían al primer equipo. Primero da de baja los que sobran.");
            }
        }

        conjunto.setNombre(nombre);
        conjunto.setDisciplina(disciplina);
        conjunto.setIcono(validarIcono(request.icono()));
        // null = el cliente no los envía (web anterior a la hoja de vida): se dejan como estaban.
        if (request.variosEquipos() != null) {
            conjunto.setVariosEquipos(request.variosEquipos());
        }
        if (request.llevaHoras() != null) {
            conjunto.setLlevaHoras(request.llevaHoras());
        }
        if (request.esPar() != null) {
            conjunto.setEsPar(request.esPar());
            if (request.esPar()) {
                conjunto.setVariosEquipos(true);
            }
        }
        // V74: los tipos que ya se ven aquí (el par cambia nombres y destinos) y el tipo por defecto, antes y después.
        List<ConjuntoElementoEntity> filas = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(id);
        java.util.List<com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity> tipos =
                new java.util.ArrayList<>(filas.stream()
                        .map(ConjuntoElementoEntity::getTipoEquipo).filter(java.util.Objects::nonNull).toList());
        tipos.add(conjunto.getTipoEquipo());
        tipos.add(conjunto.getTipoEquipoBomba());
        var tipoMotor = request.tipoEquipoId() != null ? tipoPorDefecto(request.tipoEquipoId()) : conjunto.getTipoEquipo();
        var tipoBomba = request.tipoEquipoBombaId() != null ? tipoPorDefecto(request.tipoEquipoBombaId())
                : conjunto.getTipoEquipoBomba();
        if (!Boolean.TRUE.equals(conjunto.getEsPar())) {
            tipoBomba = null; // fuera del par no hay tipo de la bomba
        }
        revisarTiposPorDefecto(conjunto, tipoMotor, tipoBomba);
        conjunto.setTipoEquipo(tipoMotor);
        conjunto.setTipoEquipoBomba(tipoBomba);
        tipos.add(conjunto.getTipoEquipo());
        tipos.add(conjunto.getTipoEquipoBomba());
        subirVersion(conjunto);
        ConjuntoEntity guardado = conjuntoRepository.saveAndFlush(conjunto);
        plantillaTipos.sincronizar(tipos);
        // Y las piezas de un solo equipo (V78) que se ven aquí.
        filas.stream().map(ConjuntoElementoEntity::getEquipo).filter(java.util.Objects::nonNull).distinct()
                .forEach(plantillaTipos::sincronizarPiezas);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el conjunto " + nombre
                + " (" + disciplina.getCodigo() + ")");
        return ItemCatalogoResponse.fromEntity(guardado, enUso, catalogoElementos.elementosDe(id));
    }

    @Override
    @Transactional
    public ItemCatalogoResponse cambiarEstadoConjunto(Long id, boolean activa, UserPrincipal usuario) {
        ConjuntoEntity conjunto = conjuntoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado: " + id));
        conjunto.setStatus(activa);
        subirVersion(conjunto);
        ConjuntoEntity guardado = conjuntoRepository.save(conjunto);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha "
                + (activa ? "reactivado" : "desactivado") + " el conjunto " + conjunto.getNombre());
        return ItemCatalogoResponse.fromEntity(guardado, conjuntoRepository.enUso(id), catalogoElementos.elementosDe(id));
    }

    @Override
    @Transactional
    public ItemCatalogoResponse guardarElementosConjunto(Long id, ConjuntoElementosRequest request, UserPrincipal usuario) {
        ConjuntoEntity conjunto = conjuntoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado: " + id));
        verificarVersion(conjunto, request.version());
        DisciplinaEntity disciplina = conjunto.getDisciplina();
        // Solo los propios: los que vienen de un tipo de equipo (V74) se editan en el tipo y no se tocan aquí.
        List<ConjuntoElementoEntity> actuales = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(id)
                .stream().filter(ConjuntoElementoEntity::esPropio).toList();
        subirVersion(conjunto);
        conjuntoRepository.save(conjunto);

        Set<Long> quedan = new HashSet<>();
        int orden = 0;
        int recalculados = 0;
        for (ConjuntoElementosRequest.Item item : request.elementos()) {
            ElementoEntity elemento;
            if (item.elementoId() != null) {
                elemento = elementoRepository.findById(item.elementoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Elemento no encontrado: " + item.elementoId()));
                if (!elemento.getDisciplina().getId().equals(disciplina.getId())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El elemento \"" + elemento.getNombre()
                            + "\" es de " + elemento.getDisciplina().getCodigo() + ", no de " + disciplina.getCodigo());
                }
            } else if (item.nombre() != null && !item.nombre().isBlank()) {
                // Reutiliza el nombre si ya existe escrito igual (sin mayúsculas ni tildes); si no, lo crea.
                elemento = catalogoElementos.elementoPorNombre(disciplina, item.nombre(), false);
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada elemento necesita elementoId o nombre");
            }
            if (!quedan.add(elemento.getId())) {
                continue; // repetido en la lista: cuenta una vez
            }
            ConjuntoElementoEntity ce = actuales.stream()
                    .filter(x -> x.getElemento().getId().equals(elemento.getId()))
                    .findFirst()
                    .orElseGet(() -> ConjuntoElementoEntity.builder().conjunto(conjunto).elemento(elemento).build());
            // Guardar no confirma (revisión 2026-12-22): un «Por revisar» que vuelve en la lista sigue por revisar
            // hasta que el administrador lo confirme (PATCH /conjunto-elementos/{id}/confirmar).
            boolean siguePorRevisar = ce.getId() != null && Boolean.TRUE.equals(ce.getStatus())
                    && Boolean.TRUE.equals(ce.getProvisional());
            // Elegido por el administrador: el nombre y su lugar en el conjunto quedan revisados.
            if (!siguePorRevisar && (!elemento.getStatus() || elemento.getProvisional())) {
                elemento.setStatus(true);
                elemento.setProvisional(false);
                elementoRepository.save(elemento);
            }
            ce.setOrden(++orden);
            ce.setPideDetalle(Boolean.TRUE.equals(item.pideDetalle()));
            // null = el cliente no los envía (web anterior a V61): se dejan como estaban.
            if (item.destino() != null) {
                String destino = item.destino().isBlank() ? null : item.destino().trim().toUpperCase(java.util.Locale.ROOT);
                if (destino != null && !ConjuntoElementoEntity.DESTINOS.contains(destino)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + elemento.getNombre()
                            + "»: el destino debe ser MOTOR, BOMBA o AMBOS");
                }
                ce.setDestino(destino);
            }
            if (item.pasoPropio() != null) {
                ce.setPasoPropio(item.pasoPropio());
            }
            if (item.piezaUnica() != null) {
                ce.setPiezaUnica(item.piezaUnica());
            }
            // Una sola pieza del par solo tiene sentido en lo compartido de un conjunto por par.
            if (!Boolean.TRUE.equals(conjunto.getEsPar())
                    || (ce.getDestino() != null && !ConjuntoElementoEntity.DESTINO_AMBOS.equals(ce.getDestino()))) {
                ce.setPiezaUnica(false);
            }
            if (item.listaRepuestosId() != null) {
                ce.setListaRepuestos(item.listaRepuestosId() == 0 ? null : listaRepuestosRepository.findById(item.listaRepuestosId())
                        .filter(l -> l.getDisciplina() != null && l.getDisciplina().getId().equals(disciplina.getId()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + elemento.getNombre()
                                + "»: la lista de repuestos " + item.listaRepuestosId() + " no es de " + disciplina.getCodigo())));
            }
            ce.setProvisional(siguePorRevisar);
            ce.setStatus(true);
            ConjuntoElementoEntity guardadoCe = conjuntoElementoRepository.save(ce);
            // null = el cliente no los envía (web anterior a la hoja de vida): los repuestos no se tocan.
            if (item.repuestos() != null) {
                // Con lista, lo que llega en repuestos es la lista (así la devuelve la API y la reenvía la web): sus
                // piezas se editan en la pestaña Repuestos y las propias del elemento se conservan sin tocarlas.
                if (guardadoCe.getListaRepuestos() == null) {
                    catalogoRepuestos.guardarRepuestos(guardadoCe, item.repuestos());
                }
                // La vida útil de «Cambio total» viaja con los repuestos (V58); si cambia, se recalcula lo ya registrado.
                recalculados += catalogoRepuestos.guardarVidaCompleto(guardadoCe, item.vidaUtilMeses(), item.vidaUtilHoras());
            }
            // null = el cliente no las envía (web anterior a V59): las medidas no se tocan.
            if (item.medidas() != null) {
                catalogoMedidas.guardarMedidas(guardadoCe, item.medidas());
            }
        }
        // Lo que no vino se quita del conjunto; no se borra: las visitas viejas lo siguen mostrando.
        actuales.stream()
                .filter(x -> x.getStatus() && !quedan.contains(x.getElemento().getId()))
                .forEach(x -> {
                    x.setStatus(false);
                    conjuntoElementoRepository.save(x);
                });

        saveActionUseCase.save("El usuario " + usuario.username() + " ha actualizado los elementos del conjunto "
                + conjunto.getNombre() + " (" + quedan.size() + " elementos)"
                + (recalculados > 0 ? "; se recalculó el próximo cambio de " + recalculados + " «Cambio total»" : ""));
        return ItemCatalogoResponse.fromEntity(conjunto, conjuntoRepository.enUso(id), catalogoElementos.elementosDe(id));
    }

    // ---------------------------------------------------------------------
    // Elementos (Eléctrico: "Elementos inspeccionados o intervenidos")
    // ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ItemCatalogoResponse> listarElementos(String disciplina, boolean incluirInactivas) {
        List<ElementoEntity> elementos;
        if (incluirInactivas) {
            elementos = disciplina == null
                    ? elementoRepository.findAllByOrderByNombreAsc()
                    : elementoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina);
        } else {
            elementos = disciplina == null
                    ? elementoRepository.findByStatusTrueOrderByNombreAsc()
                    : elementoRepository.findByDisciplina_CodigoAndStatusTrueOrderByNombreAsc(disciplina);
        }
        return elementos.stream()
                .map(e -> ItemCatalogoResponse.fromEntity(e, elementoRepository.enUso(e.getId())))
                .toList();
    }

    @Override
    @Transactional
    public ItemCatalogoResponse crearElemento(ItemCatalogoRequest request, UserPrincipal usuario) {
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        String nombre = normalizarNombre(request.nombre());
        validarUnico(elementoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()),
                ElementoEntity::getId, ElementoEntity::getNombre, nombre, null, "el elemento", disciplina);

        ElementoEntity guardado = elementoRepository.save(ElementoEntity.builder()
                .nombre(nombre)
                .disciplina(disciplina)
                .build());

        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el elemento " + nombre
                + " (" + disciplina.getCodigo() + ")");
        return ItemCatalogoResponse.fromEntity(guardado, false);
    }

    @Override
    @Transactional
    public ItemCatalogoResponse actualizarElemento(Long id, ItemCatalogoRequest request, UserPrincipal usuario) {
        ElementoEntity elemento = elementoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Elemento no encontrado: " + id));
        DisciplinaEntity disciplina = buscarDisciplina(request.disciplina());
        String nombre = normalizarNombre(request.nombre());
        validarUnico(elementoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()),
                ElementoEntity::getId, ElementoEntity::getNombre, nombre, id, "el elemento", disciplina);
        boolean enUso = elementoRepository.enUso(id);
        if (!elemento.getDisciplina().getId().equals(disciplina.getId()) && enUso) {
            throw conflicto("No se puede cambiar la disciplina: el elemento ya está registrado en visitas");
        }

        elemento.setNombre(nombre);
        elemento.setDisciplina(disciplina);
        // Revisado por el administrador: deja de ser provisional.
        elemento.setProvisional(false);
        ElementoEntity guardado = elementoRepository.save(elemento);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el elemento " + nombre
                + " (" + disciplina.getCodigo() + ")");
        return ItemCatalogoResponse.fromEntity(guardado, enUso);
    }

    @Override
    @Transactional
    public ItemCatalogoResponse cambiarEstadoElemento(Long id, boolean activa, UserPrincipal usuario) {
        ElementoEntity elemento = elementoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Elemento no encontrado: " + id));
        elemento.setStatus(activa);
        ElementoEntity guardado = elementoRepository.save(elemento);

        saveActionUseCase.save("El usuario " + usuario.username() + " ha "
                + (activa ? "reactivado" : "desactivado") + " el elemento " + elemento.getNombre());
        return ItemCatalogoResponse.fromEntity(guardado, elementoRepository.enUso(id));
    }

    // ---------------------------------------------------------------------
    // Auxiliares
    // ---------------------------------------------------------------------

    private EstacionEntity buscarEstacion(Long id) {
        return estacionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + id));
    }

    private ActividadEntity buscarActividad(Long id) {
        return actividadRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Actividad no encontrada: " + id));
    }

    /** Un conjunto en una disciplina sin «¿Qué se intervino?» (Civil) nunca lo vería el operario. */
    private static void validarUsaConjuntos(DisciplinaEntity disciplina) {
        if (DisciplinaEntity.CONJUNTOS_NO.equals(disciplina.getConjuntos())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    disciplina.getNombre() + " no usa conjuntos: el operario no los vería en la visita.");
        }
    }

    private DisciplinaEntity buscarDisciplina(String codigo) {
        return disciplinaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Disciplina inexistente: " + codigo));
    }

    /**
     * Al desactivar una estación o actividad: sus citas futuras (mes no cerrado) dejan de estar
     * en el cronograma. Las publicadas sin ejecución quedan "se quitará al publicar" (el móvil las
     * deja de ver al publicar); los borradores se descartan. No se tocan citas con ejecución ni
     * de meses cerrados. Devuelve cuántas citas se retiraron.
     */
    private int retirarCitasFuturas(List<ProgramacionEntity> citas) {
        int retiradas = 0;
        for (ProgramacionEntity c : citas) {
            if (calendario.mesCerrado(c.getAnio(), c.getMes()) || c.getPendienteRetiro()
                    || ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                continue;
            }
            if (ProgramacionEntity.BORRADOR.equals(c.getEstado())) {
                c.setStatus(false);
            } else {
                c.setPendienteRetiro(true);
            }
            programacionRepository.save(c);
            retiradas++;
        }
        return retiradas;
    }

    /**
     * Al reactivar una estación o actividad: sus citas futuras que quedaron "se quitará al
     * publicar" vuelven al cronograma, salvo las de una estación o actividad que siga inactiva.
     * Sin esto, desactivar por error y reactivar antes de publicar dejaba las citas marcadas
     * y la siguiente publicación las quitaba del móvil sin aviso.
     */
    private int restaurarCitasFuturas(List<ProgramacionEntity> citas) {
        int restauradas = 0;
        for (ProgramacionEntity c : citas) {
            if (!c.getPendienteRetiro() || calendario.mesCerrado(c.getAnio(), c.getMes())
                    || !c.getEstacion().getStatus() || !c.getActividad().getStatus()) {
                continue;
            }
            c.setPendienteRetiro(false);
            programacionRepository.save(c);
            restauradas++;
        }
        return restauradas;
    }

    private boolean enUso(Long actividadId) {
        return programacionRepository.existsByActividad_Id(actividadId) || ejecucionRepository.existsByActividad_Id(actividadId);
    }

    private int citasDelAnio(Long actividadId) {
        return programacionRepository
                .countByActividad_IdAndAnioAndStatusTrueAndEstado(actividadId,
                        calendario.anioActual(), ProgramacionEntity.PUBLICADA);
    }

    /** Vacío o solo espacios → null (la web recorta el nombre completo). */
    private String normalizarNombreCorto(String nombreCorto) {
        if (nombreCorto == null || nombreCorto.isBlank()) {
            return null;
        }
        return normalizarNombre(nombreCorto);
    }

    /**
     * Quita espacios al inicio/final, deja uno solo entre palabras y pone la primera letra en
     * mayúscula ("  dren   Cuche " → "Dren Cuche"): así el mismo nombre escrito de dos formas no
     * queda guardado distinto. El resto se respeta tal cual (siglas, tildes).
     */
    static String normalizarNombre(String nombre) {
        String limpio = nombre.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? limpio : limpio.substring(0, 1).toUpperCase(ES) + limpio.substring(1);
    }

    /** 409 si otra estación (activa o no) ya tiene ese nombre, ignorando mayúsculas y tildes. */
    private void validarEstacionUnica(String nombre, Long idPropio) {
        String clave = ClaveNombre.de(nombre);
        estacionRepository.findAll().stream()
                .filter(e -> !e.getId().equals(idPropio) && ClaveNombre.de(e.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(e -> {
                    throw conflicto("Ya existe una estación con el nombre \"" + e.getNombre() + "\"");
                });
    }

    /** 409 si otra actividad de la misma disciplina ya tiene ese nombre, ignorando mayúsculas y tildes. */
    private void validarActividadUnica(String nombre, DisciplinaEntity disciplina, Long idPropio) {
        String clave = ClaveNombre.de(nombre);
        actividadRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()).stream()
                .filter(a -> !a.getId().equals(idPropio) && ClaveNombre.de(a.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(a -> {
                    throw conflicto("Ya existe la actividad \"" + a.getNombre() + "\" en " + disciplina.getCodigo());
                });
    }

    /**
     * 409 si otro conjunto o elemento de la misma disciplina ya tiene ese nombre, ignorando
     * mayúsculas y tildes. {@code articulo} va en el mensaje: "el conjunto", "el elemento".
     */
    private <T> void validarUnico(List<T> mismaDisciplina, Function<T, Long> id, Function<T, String> nombreDe,
            String nombre, Long idPropio, String articulo, DisciplinaEntity disciplina) {
        String clave = ClaveNombre.de(nombre);
        mismaDisciplina.stream()
                .filter(x -> !id.apply(x).equals(idPropio) && ClaveNombre.de(nombreDe.apply(x)).equals(clave))
                .findFirst()
                .ifPresent(x -> {
                    throw conflicto("Ya existe " + articulo + " \"" + nombreDe.apply(x) + "\" en " + disciplina.getCodigo());
                });
    }

    /** Vacío → null (genérico); un código que la web y el móvil no conocen → 400. */
    private String validarIcono(String icono) {
        if (icono == null || icono.isBlank()) {
            return null;
        }
        if (!ItemCatalogoRequest.ICONOS.contains(icono)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ícono desconocido: " + icono);
        }
        return icono;
    }

    private ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }

    /** La web manda la versión que vio: si otra persona guardó después, se avisa en vez de borrar lo suyo. */
    private void verificarVersion(ConjuntoEntity conjunto, Integer vista) {
        if (vista != null && !vista.equals(conjunto.getVersion())) {
            throw conflicto("Otra persona guardó cambios en «" + conjunto.getNombre() + "» mientras lo editabas. "
                    + "Recarga para ver la versión nueva y vuelve a aplicar tus cambios.");
        }
    }

    private static void subirVersion(ConjuntoEntity conjunto) {
        conjunto.setVersion((conjunto.getVersion() == null ? 0 : conjunto.getVersion()) + 1);
    }

    /** El tipo pedido como tipo por defecto de un conjunto; 0 = ninguno. */
    private com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity tipoPorDefecto(Long id) {
        if (id == 0) {
            return null;
        }
        return tipoEquipoRepository.findById(id).filter(t -> Boolean.TRUE.equals(t.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El tipo de equipo " + id + " no existe o está quitado"));
    }

    /**
     * V74: en un conjunto por par el tipo por defecto es el del motor (rol MOTOR) y el de la bomba va aparte (rol BOMBA),
     * porque cada uno pone sus componentes en su parte de la línea. Fuera del par no hay tipo de la bomba.
     */
    private static void revisarTiposPorDefecto(ConjuntoEntity conjunto,
            com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity motor,
            com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity bomba) {
        if (!Boolean.TRUE.equals(conjunto.getEsPar())) {
            return;
        }
        if (motor != null && !EquipoEntity.ROL_MOTOR.equals(motor.getRol())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "En un conjunto por par, el tipo del motor que nace "
                    + "con la primera visita debe tener el rol Motor («" + motor.getNombre() + "» no lo tiene)");
        }
        if (bomba != null && !EquipoEntity.ROL_BOMBA.equals(bomba.getRol())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "En un conjunto por par, el tipo de la bomba que nace "
                    + "con la primera visita debe tener el rol Bomba («" + bomba.getNombre() + "» no lo tiene)");
        }
    }
}
