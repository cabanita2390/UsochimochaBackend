package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.SubsistemaEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SubstationEquiposService implements SubstationEquiposUseCase {

    private final EquipoRepository equipoRepository;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.SubsistemaRepository subsistemaRepository;
    private final PlantillaTipos plantillaTipos;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.TipoEquipoRepository tipoEquipoRepository;
    private final EstacionRepository estacionRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final CatalogoEquipos catalogoEquipos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final SaveActionUseCase saveActionUseCase;
    private final CalendarioMantenimiento calendario;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionElementoRepository ejecucionElementoRepository;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository ejecucionRepuestoRepository;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository lecturaHorasRepository;

    @Override
    @Transactional(readOnly = true)
    public List<EquipoResponse> equiposDeDisciplina(String disciplina) {
        return catalogoEquipos.conUltimaLectura(equipoRepository.activosDeDisciplina(disciplina));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EquipoResponse> equiposParaConfiguracion(Long estacionId) {
        return catalogoEquipos.conUltimaLectura(equipoRepository.paraConfiguracion(estacionId));
    }

    @Override
    @Transactional
    public EquipoResponse crearEquipo(EquipoRequest request, UserPrincipal usuario) {
        EquipoEntity equipo = EquipoEntity.builder().origen(EquipoEntity.ORIGEN_ADMIN).build();
        aplicar(equipo, request);
        EquipoEntity guardado = equipoRepository.saveAndFlush(equipo);
        plantillaTipos.sincronizar(java.util.Arrays.asList(guardado.getTipoEquipo()));
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el equipo " + guardado.getNombre()
                + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public EquipoResponse actualizarEquipo(Long id, EquipoRequest request, UserPrincipal usuario) {
        EquipoEntity equipo = buscar(id);
        TipoEquipoEntity tipoAntes = equipo.getTipoEquipo();
        aplicar(equipo, request);
        equipo.setActualizadoEn(calendario.ahora());
        EquipoEntity guardado = equipoRepository.saveAndFlush(equipo);
        // V74: sus componentes van a sus conjuntos de ahora; el tipo anterior se recoge de donde ya no tiene equipos.
        plantillaTipos.sincronizar(java.util.Arrays.asList(tipoAntes, guardado.getTipoEquipo()));
        plantillaTipos.sincronizarPiezas(guardado);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el equipo " + guardado.getNombre()
                + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public EquipoResponse cambiarEstadoEquipo(Long id, boolean activo, UserPrincipal usuario) {
        EquipoEntity equipo = buscar(id);
        if (activo && !equipo.getStatus()) {
            validarNombreLibre(equipo.getEstacion().getId(), equipo.getNombre(), equipo.getId());
            for (ConjuntoEntity c : equipo.conjuntosVigentes()) {
                validarUnoPorEstacion(equipo.getEstacion(), c, equipo.getId());
            }
            if (equipo.esDelPar() && equipo.getSubsistema() != null) {
                equipoRepository.conRolEnLinea(equipo.getEstacion().getId(), equipo.getSubsistema().getId(), equipo.getRolPar())
                        .stream().filter(otro -> !otro.getId().equals(equipo.getId())).findFirst()
                        .ifPresent(otro -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + equipo.getSubsistema().getNombre()
                                    + "» ya tiene otro equipo con ese papel en el par: «" + otro.getNombre() + "»");
                        });
            }
        }
        equipo.setStatus(activo);
        equipo.setActualizadoEn(calendario.ahora());
        EquipoEntity guardado = equipoRepository.saveAndFlush(equipo);
        plantillaTipos.sincronizar(java.util.Arrays.asList(guardado.getTipoEquipo()));
        plantillaTipos.sincronizarPiezas(guardado);
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha dado de baja")
                + " el equipo " + guardado.getNombre() + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public RepuestoResponse unirRepuesto(Long origenId, Long destinoId, UserPrincipal usuario) {
        var destino = catalogoRepuestos.unir(origenId, destinoId);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha unido el repuesto " + origenId
                + " con «" + destino.getNombre() + "»");
        return RepuestoResponse.fromEntity(destino);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubsistemaResponse> subsistemas(Long estacionId) {
        return subsistemaRepository.findByEstacion_IdOrderByOrdenAscNombreAsc(estacionId).stream()
                .map(s -> SubsistemaResponse.fromEntity(s, equipoRepository.countBySubsistema_IdAndStatusTrue(s.getId())))
                .toList();
    }

    @Override
    @Transactional
    public SubsistemaResponse crearSubsistema(SubsistemaRequest request, UserPrincipal usuario) {
        EstacionEntity estacion = estacionRepository.findById(request.estacionId())
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + request.estacionId()));
        String nombre = nombreSubsistema(request.nombre());
        validarSubsistemaLibre(estacion.getId(), nombre, null);
        int orden = request.orden() != null ? request.orden()
                : subsistemaRepository.findByEstacion_IdOrderByOrdenAscNombreAsc(estacion.getId()).stream()
                        .mapToInt(SubsistemaEntity::getOrden).max().orElse(0) + 1;
        SubsistemaEntity guardado = subsistemaRepository.save(SubsistemaEntity.builder()
                .estacion(estacion).nombre(nombre).orden(orden).build());
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el subsistema " + nombre
                + " en la estación " + estacion.getNombre());
        return SubsistemaResponse.fromEntity(guardado, 0);
    }

    @Override
    @Transactional
    public SubsistemaResponse actualizarSubsistema(Long id, SubsistemaRequest request, UserPrincipal usuario) {
        SubsistemaEntity s = buscarSubsistema(id);
        if (!s.getEstacion().getId().equals(request.estacionId())) {
            // Sus equipos son de esa estación: cambiarlo de estación los dejaría en una línea ajena.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Un subsistema no se cambia de estación");
        }
        String nombre = nombreSubsistema(request.nombre());
        if (Boolean.TRUE.equals(s.getStatus())) {
            validarSubsistemaLibre(s.getEstacion().getId(), nombre, s.getId());
        }
        s.setNombre(nombre);
        if (request.orden() != null) {
            s.setOrden(request.orden());
        }
        SubsistemaEntity guardado = subsistemaRepository.save(s);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el subsistema " + nombre
                + " de la estación " + s.getEstacion().getNombre());
        return SubsistemaResponse.fromEntity(guardado, equipoRepository.countBySubsistema_IdAndStatusTrue(id));
    }

    @Override
    @Transactional
    public SubsistemaResponse cambiarEstadoSubsistema(Long id, boolean activo, UserPrincipal usuario) {
        SubsistemaEntity s = buscarSubsistema(id);
        long equipos = equipoRepository.countBySubsistema_IdAndStatusTrue(id);
        if (!activo && equipos > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + s.getNombre() + "» tiene " + equipos
                    + (equipos == 1 ? " equipo activo" : " equipos activos") + ": pásalos a otro subsistema o a ninguno antes de quitarlo.");
        }
        if (activo && !Boolean.TRUE.equals(s.getStatus())) {
            validarSubsistemaLibre(s.getEstacion().getId(), s.getNombre(), s.getId());
        }
        s.setStatus(activo);
        SubsistemaEntity guardado = subsistemaRepository.save(s);
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha quitado")
                + " el subsistema " + s.getNombre() + " de la estación " + s.getEstacion().getNombre());
        return SubsistemaResponse.fromEntity(guardado, equipos);
    }

    private static String nombreSubsistema(String texto) {
        String nombre = SubstationCatalogAdminService.normalizarNombre(texto == null ? "" : texto);
        if (nombre.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return nombre;
    }

    /** Único por estación entre los activos, sin mayúsculas ni tildes. */
    private void validarSubsistemaLibre(Long estacionId, String nombre, Long propioId) {
        String clave = ClaveNombre.de(nombre);
        subsistemaRepository.findByEstacion_IdOrderByOrdenAscNombreAsc(estacionId).stream()
                .filter(o -> Boolean.TRUE.equals(o.getStatus()) && !o.getId().equals(propioId)
                        && ClaveNombre.de(o.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(o -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un subsistema «" + o.getNombre() + "» en esta estación");
                });
    }

    private SubsistemaEntity buscarSubsistema(Long id) {
        return subsistemaRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Subsistema no encontrado: " + id));
    }

    /**
     * Un tipo con rol (Motor, Bomba, Válvula) solo va en un equipo de ese lugar: un motor con el tipo de una bomba
     * tendría en su F18 el impulsor y el celular no le mostraría sus piezas (prueba del tipo al límite 2026-12-23, B).
     * Solo se revisa cuando cambia el tipo o el lugar, para no trabar la edición de lo que ya estaba así.
     */
    private static void validarRolDelTipo(EquipoEntity equipo, String rolAntes, Long tipoAntesId, String nombre) {
        TipoEquipoEntity tipo = equipo.getTipoEquipo();
        if (tipo == null || tipo.getRol() == null || equipo.getRolPar() == null || tipo.getRol().equals(equipo.getRolPar())) {
            return;
        }
        boolean cambio = !java.util.Objects.equals(tipoAntesId, tipo.getId()) || !java.util.Objects.equals(rolAntes, equipo.getRolPar());
        if (cambio) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + tipo.getNombre() + "» es un tipo de "
                    + lugar(tipo.getRol()) + " y «" + nombre + "» es " + lugar(equipo.getRolPar())
                    + " en su línea: elige un tipo de " + lugar(equipo.getRolPar()) + " o uno sin rol.");
        }
    }

    private static String lugar(String rol) {
        return switch (rol) {
            case EquipoEntity.ROL_MOTOR -> "motor";
            case EquipoEntity.ROL_BOMBA -> "bomba";
            default -> "válvula";
        };
    }

    private void aplicar(EquipoEntity equipo, EquipoRequest request) {
        EstacionEntity estacion = estacionRepository.findById(request.estacionId())
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + request.estacionId()));
        ConjuntoEntity conjunto = conjuntoRepository.findById(request.conjuntoId())
                .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado: " + request.conjuntoId()));
        String nombre = SubstationCatalogAdminService.normalizarNombre(request.nombre());
        if (nombre.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        boolean cambiaEstacion = equipo.getEstacion() != null && !equipo.getEstacion().getId().equals(estacion.getId());
        boolean cambiaConjunto = equipo.getConjunto() != null && !equipo.getConjunto().getId().equals(conjunto.getId());
        // Un equipo nuevo (o que se lleva) a una estación inactiva no lo vería nadie en el móvil.
        if ((equipo.getId() == null || cambiaEstacion) && !Boolean.TRUE.equals(estacion.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La estación «" + estacion.getNombre()
                    + "» está inactiva: reactívala antes de agregarle equipos.");
        }
        // Con visitas, su historia es de esa estación y ese conjunto: moverlo la dejaría en el lugar equivocado.
        if ((cambiaEstacion || cambiaConjunto) && tieneHistoria(equipo.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + equipo.getNombre() + "» ya tiene visitas en "
                    + equipo.getEstacion().getNombre() + " (" + equipo.getConjunto().getNombre() + "): no se puede pasar a otra "
                    + (cambiaEstacion ? "estación" : "conjunto") + " porque su historia quedaría en el lugar equivocado. "
                    + "Si lo trasladaron, dalo de baja aquí y créalo donde está ahora.");
        }
        Set<ConjuntoEntity> conjuntos = conjuntosPedidos(equipo, conjunto, request.otrosConjuntoIds());
        if (equipo.getStatus() == null || equipo.getStatus()) {
            validarNombreLibre(estacion.getId(), nombre, equipo.getId());
            for (ConjuntoEntity c : conjuntos) {
                validarUnoPorEstacion(estacion, c, equipo.getId());
            }
        }
        // Clientes anteriores a V59 no mandan otrosConjuntoIds: tampoco saben del subsistema y no se toca.
        SubsistemaEntity subsistema = request.otrosConjuntoIds() == null ? equipo.getSubsistema()
                : subsistemaPedido(request.subsistemaId(), estacion);
        if (subsistema != null && !subsistema.getEstacion().getId().equals(estacion.getId())) {
            subsistema = null; // se llevó a otra estación: el subsistema era de la anterior
        }
        String rolPar = request.rolPar() == null ? equipo.getRolPar() : rolPedido(request.rolPar());
        if (rolPar != null) {
            if (subsistema == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, EquipoEntity.ROL_VALVULA.equals(rolPar)
                        ? "Para ser válvula de una línea, «" + nombre + "» necesita su línea (subsistema)"
                        : "Para ser " + rolPar.toLowerCase() + " de un par, «" + nombre + "» necesita su línea (subsistema)");
            }
            // En un conjunto por par solo van el motor y la bomba de la línea: el celular no muestra ahí una válvula
            // (decisión 2026-12-23). Las válvulas de una línea van en un conjunto de válvulas.
            if (EquipoEntity.ROL_VALVULA.equals(rolPar)) {
                conjuntos.stream().filter(c -> Boolean.TRUE.equals(c.getEsPar())).findFirst().ifPresent(c -> {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + c.getNombre() + "» es por par (motor y "
                            + "bomba): una válvula no va ahí. Ponla en un conjunto de válvulas, con su línea.");
                });
            }
            // Un motor y una bomba por línea; válvulas, las que haya (V68).
            if (!EquipoEntity.ROL_VALVULA.equals(rolPar) && (equipo.getStatus() == null || equipo.getStatus())) {
                SubsistemaEntity linea = subsistema;
                equipoRepository.conRolEnLinea(estacion.getId(), linea.getId(), rolPar).stream()
                        .filter(otro -> !otro.getId().equals(equipo.getId()))
                        .findFirst()
                        .ifPresent(otro -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + linea.getNombre() + "» ya tiene "
                                    + (EquipoEntity.ROL_MOTOR.equals(rolPar) ? "motor" : "bomba") + ": «" + otro.getNombre() + "»");
                        });
            }
        }
        if (request.anioAdquisicion() != null && (request.anioAdquisicion() < 1900 || request.anioAdquisicion() > 2100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El año de adquisición no es válido");
        }
        // La disciplina de cada conjunto donde aparece siempre lo ve; las demás son las que se compartan sin
        // conjunto propio todavía (un motor en Electromecánico antes de cargar sus conjuntos).
        Set<DisciplinaEntity> disciplinas = new HashSet<>();
        conjuntos.forEach(c -> disciplinas.add(c.getDisciplina()));
        for (String codigo : request.disciplinas() == null ? List.<String>of() : request.disciplinas()) {
            disciplinas.add(disciplinaRepository.findByCodigo(codigo)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Disciplina desconocida: " + codigo)));
        }
        equipo.setEstacion(estacion);
        equipo.setConjunto(conjunto);
        equipo.getConjuntos().clear();
        equipo.getConjuntos().addAll(conjuntos);
        equipo.setSubsistema(subsistema);
        String rolAntes = equipo.getRolPar();
        Long tipoAntesId = equipo.getTipoEquipo() == null ? null : equipo.getTipoEquipo().getId();
        equipo.setRolPar(rolPar);
        if (request.tipoEquipoId() != null) {
            equipo.setTipoEquipo(request.tipoEquipoId() == 0 ? null : tipoEquipoRepository.findById(request.tipoEquipoId())
                    .filter(t -> t.getStatus() || equipo.getTipoEquipo() != null
                            && t.getId().equals(equipo.getTipoEquipo().getId()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "El tipo de equipo " + request.tipoEquipoId() + " no existe o está quitado")));
        }
        validarRolDelTipo(equipo, rolAntes, tipoAntesId, nombre);
        if (request.ubicacionManual() != null) {
            equipo.setUbicacionManual(SubstationService.textoCorto(request.ubicacionManual(), 200));
        }
        // V74: excepciones de la plantilla. Solo valen componentes de su tipo; al cambiar de tipo se olvidan.
        TipoEquipoEntity tipoFinal = equipo.getTipoEquipo();
        Set<Long> delTipo = tipoFinal == null ? Set.of() : tipoFinal.getComponentes().stream()
                .map(com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity::getId)
                .collect(java.util.stream.Collectors.toSet());
        if (request.componentesQuitados() != null) {
            for (Long id : request.componentesQuitados()) {
                if (id != null && !delTipo.contains(id)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "El componente " + id + " no es del tipo de «" + nombre + "»");
                }
            }
            equipo.getComponentesQuitados().clear();
            request.componentesQuitados().stream().filter(java.util.Objects::nonNull).forEach(equipo.getComponentesQuitados()::add);
        } else {
            equipo.getComponentesQuitados().retainAll(delTipo);
        }
        equipo.setNombre(nombre);
        equipo.getDisciplinas().clear();
        equipo.getDisciplinas().addAll(disciplinas);
        equipo.setCodigo(texto(request.codigo()));
        equipo.setMarca(texto(request.marca()));
        equipo.setModelo(texto(request.modelo()));
        equipo.setPotencia(texto(request.potencia()));
        equipo.setSerie(texto(request.serie()));
        equipo.setAnioAdquisicion(request.anioAdquisicion());
        equipo.setTieneManual(request.tieneManual());
        equipo.setCargoResponsable(texto(request.cargoResponsable()));
        equipo.setObservaciones(texto(request.observaciones()));
        if (request.orden() != null) {
            equipo.setOrden(request.orden());
        }
    }

    /** MOTOR o BOMBA; vacío = ninguno. */
    private static String rolPedido(String rol) {
        if (rol.isBlank()) {
            return null;
        }
        String r = rol.trim().toUpperCase(java.util.Locale.ROOT);
        if (!EquipoEntity.ROLES_PAR.contains(r)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El lugar en la línea debe ser MOTOR, BOMBA o VALVULA");
        }
        return r;
    }

    /**
     * Conjuntos donde aparece (D10): el de origen más los otros pedidos. Con {@code otros} null (clientes
     * anteriores a V59) conserva los compartidos que ya tenía.
     */
    private Set<ConjuntoEntity> conjuntosPedidos(EquipoEntity equipo, ConjuntoEntity origen, List<Long> otros) {
        Set<ConjuntoEntity> conjuntos = new LinkedHashSet<>();
        conjuntos.add(origen);
        if (otros == null) {
            Long origenAnterior = equipo.getConjunto() != null ? equipo.getConjunto().getId() : null;
            equipo.getConjuntos().stream()
                    .filter(c -> !c.getId().equals(origenAnterior))
                    .forEach(conjuntos::add);
            return conjuntos;
        }
        Set<Long> yaTenia = new HashSet<>();
        equipo.getConjuntos().forEach(c -> yaTenia.add(c.getId()));
        for (Long id : otros) {
            if (id == null) {
                continue;
            }
            ConjuntoEntity c = conjuntoRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Conjunto no encontrado: " + id));
            // Uno inactivo solo se conserva si ya estaba: agregarlo no serviría (nadie lo marca).
            if (!Boolean.TRUE.equals(c.getStatus()) && !yaTenia.contains(id)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El conjunto «" + c.getNombre() + "» está inactivo");
            }
            conjuntos.add(c);
        }
        return conjuntos;
    }

    /** El subsistema pedido (D12), que debe ser de la estación y estar activo; null = ninguno. */
    private SubsistemaEntity subsistemaPedido(Long subsistemaId, EstacionEntity estacion) {
        if (subsistemaId == null) {
            return null;
        }
        SubsistemaEntity s = subsistemaRepository.findById(subsistemaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Subsistema no encontrado: " + subsistemaId));
        if (!s.getEstacion().getId().equals(estacion.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + s.getNombre() + "» no es de " + estacion.getNombre());
        }
        if (!Boolean.TRUE.equals(s.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + s.getNombre() + "» está quitado");
        }
        return s;
    }

    /** Único por estación entre los activos (decisión 1: se llame igual en otra estación no importa). */
    private void validarNombreLibre(Long estacionId, String nombre, Long propioId) {
        equipoRepository.activoPorNombre(estacionId, nombre)
                .filter(otro -> !otro.getId().equals(propioId))
                .ifPresent(otro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ya hay un equipo «" + otro.getNombre() + "» en esta estación");
                });
    }

    /**
     * En un conjunto de uno por estación (Transformador), un segundo equipo activo en la misma estación haría
     * que las visitas caigan siempre en el primero sin que nadie lo note: hay que marcar «varios» antes.
     */
    private void validarUnoPorEstacion(EstacionEntity estacion, ConjuntoEntity conjunto, Long propioId) {
        if (Boolean.TRUE.equals(conjunto.getVariosEquipos())) {
            return;
        }
        equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId())
                .stream()
                .filter(otro -> !otro.getId().equals(propioId))
                .findFirst()
                .ifPresent(otro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + conjunto.getNombre()
                            + "» es de uno por estación y " + estacion.getNombre() + " ya tiene «" + otro.getNombre()
                            + "». Si de verdad hay más de uno, marca «Hay varios por estación» en los datos del conjunto.");
                });
    }

    private boolean tieneHistoria(Long equipoId) {
        return equipoId != null && (ejecucionElementoRepository.existsByEquipo_Id(equipoId)
                || ejecucionRepuestoRepository.existsByEquipo_Id(equipoId) || lecturaHorasRepository.existsByEquipo_Id(equipoId));
    }

    private EquipoEntity buscar(Long id) {
        return equipoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Equipo no encontrado: " + id));
    }

    private EquipoResponse respuesta(EquipoEntity e) {
        return catalogoEquipos.conUltimaLectura(List.of(e)).get(0);
    }

    private static String texto(String valor) {
        return SubstationService.textoCorto(valor, 500);
    }
}
