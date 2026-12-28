package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoPreventivoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoComponenteMedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ListaRepuestosRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.TipoEquipoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Clases de máquina (V61): «Bomba de eje horizontal», «Motor eléctrico». Cada equipo dice su tipo y la ficha F18 toma
 * de ahí los componentes y el mantenimiento preventivo necesario. Una fila del preventivo enlazada a un repuesto
 * escribe su periodicidad con la vida útil del repuesto, así la ficha y el próximo cambio nunca se contradicen.
 */
@Service
@RequiredArgsConstructor
public class SubstationTiposEquipoService implements SubstationTiposEquipoUseCase {

    private static final int LARGO_NOMBRE = 120;
    /** Largo del nombre de un elemento (mant_elemento.nombre). */
    private static final int LARGO_ELEMENTO = 200;

    private final TipoEquipoRepository tipoEquipoRepository;
    private final RepuestoRepository repuestoRepository;
    private final EquipoRepository equipoRepository;
    private final SaveActionUseCase saveActionUseCase;
    private final CatalogoRepuestos catalogoRepuestos;
    private final DisciplinaRepository disciplinaRepository;
    private final ListaRepuestosRepository listaRepuestosRepository;
    private final PlantillaTipos plantillaTipos;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository conjuntoRepository;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoMedidas catalogoMedidas;
    private final jakarta.persistence.EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public List<TipoEquipoResponse> listar(boolean incluirInactivos) {
        return tipoEquipoRepository.findAllByOrderByNombreAsc().stream()
                .filter(t -> incluirInactivos || t.getStatus())
                .map(this::respuesta)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, TipoEquipoResponse> porIds(Collection<Long> ids) {
        return ids.isEmpty() ? Map.of() : tipoEquipoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(TipoEquipoEntity::getId, this::respuesta));
    }

    @Override
    @Transactional
    public TipoEquipoResponse crear(TipoEquipoRequest request, UserPrincipal usuario) {
        String nombre = nombre(request.nombre());
        validarLibre(nombre, null);
        TipoEquipoEntity tipo = tipoEquipoRepository.save(TipoEquipoEntity.builder().nombre(nombre)
                .rol(rol(request.rol(), null)).build());
        aplicarListas(tipo, request);
        int recalculados = proyectar(tipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el tipo de equipo «" + nombre + "»"
                + recalculadas(recalculados));
        return respuesta(tipo);
    }

    @Override
    @Transactional
    public TipoEquipoResponse actualizar(Long id, TipoEquipoRequest request, UserPrincipal usuario) {
        TipoEquipoEntity tipo = buscar(id);
        if (request.version() != null && !request.version().equals(tipo.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Otra persona guardó «" + tipo.getNombre()
                    + "» mientras lo tenías abierto. Vuelve a abrirlo para ver sus cambios.");
        }
        String nombre = nombre(request.nombre());
        if (tipo.getStatus()) {
            validarLibre(nombre, id);
        }
        tipo.setNombre(nombre);
        tipo.setRol(rol(request.rol(), tipo.getRol()));
        revisarRolPorDefecto(tipo);
        tipo.setVersion(tipo.getVersion() + 1);
        aplicarListas(tipo, request);
        int recalculados = proyectar(tipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el tipo de equipo «" + nombre + "»"
                + recalculadas(recalculados));
        return respuesta(tipo);
    }

    @Override
    @Transactional
    public TipoEquipoResponse cambiarEstado(Long id, boolean activo, UserPrincipal usuario) {
        TipoEquipoEntity tipo = buscar(id);
        if (!activo) {
            long equipos = equipoRepository.countByTipoEquipo_IdAndStatusTrue(id);
            if (equipos > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + tipo.getNombre() + "» lo tienen " + equipos
                        + (equipos == 1 ? " equipo" : " equipos") + ": primero cámbiales el tipo.");
            }
        } else if (!tipo.getStatus()) {
            validarLibre(tipo.getNombre(), id);
        }
        tipo.setStatus(activo);
        tipo.setVersion(tipo.getVersion() + 1);
        proyectar(tipo);
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha quitado")
                + " el tipo de equipo «" + tipo.getNombre() + "»");
        return respuesta(tipo);
    }

    /**
     * «Duplicar tipo» (prueba del tipo al límite 2026-12-23, E): un modelo parecido parte de una copia. Se copian los
     * componentes con sus casillas, repuestos confirmados, cambio total y medidas, el preventivo y el rol; las filas del
     * preventivo enlazadas a un repuesto quedan enlazadas a la copia de ese repuesto. Los equipos no.
     */
    @Override
    @Transactional
    public TipoEquipoResponse duplicar(Long id, UserPrincipal usuario) {
        TipoEquipoEntity original = buscar(id);
        TipoEquipoResponse o = respuesta(original);
        String nombre = nombreDeCopia(o.nombre());
        List<TipoEquipoRequest.Componente> componentes = o.componentes().stream()
                .map(c -> new TipoEquipoRequest.Componente(null, c.codigo(), c.descripcion(), c.cantidad(), c.disciplinas(),
                        c.pideDetalle(), c.pasoPropio(), c.vidaUtilMeses(), c.vidaUtilHoras(),
                        c.repuestos().stream().filter(r -> !Boolean.TRUE.equals(r.provisional()))
                                .map(r -> new ConjuntoElementosRequest.RepuestoItem(null, r.nombre(), r.unidad(),
                                        r.vidaUtilMeses(), r.vidaUtilHoras()))
                                .toList(),
                        c.medidas().stream().map(m -> new TipoEquipoRequest.Medida(m.disciplina(), m.nombre(), m.tipo(),
                                m.unidad(), m.minimo(), m.maximo(), m.entero(), m.opciones(), m.grupo())).toList(), c.saleEnF18()))
                .toList();
        TipoEquipoEntity copia = tipoEquipoRepository.save(TipoEquipoEntity.builder().nombre(nombre).rol(original.getRol()).build());
        aplicarListas(copia, new TipoEquipoRequest(nombre, componentes, null, original.getRol(), null));
        // El repuesto de cada fila del preventivo: el del mismo componente y nombre en la copia.
        Map<Long, String> claveOriginal = new java.util.HashMap<>();
        o.componentes().forEach(c -> c.repuestos().forEach(r -> claveOriginal.put(r.id(), ClaveNombre.de(c.descripcion())
                + "|" + ClaveNombre.de(r.nombre()))));
        Map<String, Long> enLaCopia = new java.util.HashMap<>();
        respuesta(copia).componentes().forEach(c -> c.repuestos().forEach(r -> enLaCopia.putIfAbsent(ClaveNombre.de(c.descripcion())
                + "|" + ClaveNombre.de(r.nombre()), r.id())));
        List<TipoEquipoRequest.Preventivo> preventivo = o.preventivo().stream()
                .map(p -> {
                    Long repuesto = p.repuestoId() == null ? null : enLaCopia.get(claveOriginal.get(p.repuestoId()));
                    // Un repuesto que no está en la copia (de otra lista): queda la periodicidad escrita.
                    return new TipoEquipoRequest.Preventivo(null, p.actividad(), p.periodicidad(), p.materiales(), repuesto);
                })
                .toList();
        aplicarListas(copia, new TipoEquipoRequest(nombre, null, preventivo, original.getRol(), null));
        int recalculados = proyectar(copia);
        saveActionUseCase.save("El usuario " + usuario.username() + " duplicó el tipo de equipo «" + o.nombre() + "» como «"
                + nombre + "»" + recalculadas(recalculados));
        return respuesta(copia);
    }

    /** «Motor WEG (copia)», o «(copia 2)», «(copia 3)»… si ya existe. */
    private String nombreDeCopia(String nombre) {
        Set<String> usados = tipoEquipoRepository.findAllByOrderByNombreAsc().stream().filter(TipoEquipoEntity::getStatus)
                .map(t -> ClaveNombre.de(t.getNombre())).collect(Collectors.toSet());
        for (int n = 1; ; n++) {
            String sufijo = n == 1 ? " (copia)" : " (copia " + n + ")";
            String base = nombre.length() + sufijo.length() > LARGO_NOMBRE ? nombre.substring(0, LARGO_NOMBRE - sufijo.length()) : nombre;
            String candidato = base + sufijo;
            if (!usados.contains(ClaveNombre.de(candidato))) {
                return candidato;
            }
        }
    }

    /** Deja exactamente esas filas, en ese orden; las que no vienen se quitan sin borrarlas. null = no se cambian. */
    private void aplicarListas(TipoEquipoEntity tipo, TipoEquipoRequest request) {
        List<Pendiente> pendientes = new java.util.ArrayList<>();
        if (request.componentes() != null) {
            Set<Long> quedan = new HashSet<>();
            int orden = 0;
            for (TipoEquipoRequest.Componente c : request.componentes()) {
                if (c == null) {
                    continue;
                }
                TipoEquipoComponenteEntity fila = c.id() == null ? null : tipo.getComponentes().stream()
                        .filter(x -> x.getId().equals(c.id())).findFirst()
                        .orElseThrow(() -> error("El componente " + c.id() + " no es de «" + tipo.getNombre() + "»"));
                if (fila == null) {
                    fila = TipoEquipoComponenteEntity.builder().tipoEquipo(tipo).build();
                    tipo.getComponentes().add(fila);
                }
                fila.setCodigo(texto(c.codigo()));
                fila.setDescripcion(obligatorio(c.descripcion(), "La descripción de cada componente"));
                fila.setCantidad(texto(c.cantidad()));
                fila.setOrden(++orden);
                fila.setStatus(true);
                aplicarPlantilla(fila, c);
                if (fila.getId() == null) {
                    // Se guarda ya: si no, el merge de saveAndFlush guarda una copia y la lista de repuestos quedaría
                    // apuntando a esta, sin guardar (prueba del tipo al límite 2026-12-23, A).
                    entityManager.persist(fila);
                }
                quedan.add(fila.getId());
                if (c.repuestos() != null) {
                    pendientes.add(new Pendiente(fila, c.repuestos()));
                }
            }
            tipo.getComponentes().stream()
                    .filter(x -> x.getId() != null && !quedan.contains(x.getId()))
                    .forEach(x -> x.setStatus(false));
        }
        if (request.preventivo() != null) {
            Map<Long, RepuestoEntity> repuestos = repuestoRepository.findAllById(request.preventivo().stream()
                            .filter(p -> p != null && p.repuestoId() != null).map(TipoEquipoRequest.Preventivo::repuestoId)
                            .distinct().toList()).stream()
                    .collect(Collectors.toMap(RepuestoEntity::getId, Function.identity()));
            Set<Long> quedan = new HashSet<>();
            int orden = 0;
            for (TipoEquipoRequest.Preventivo p : request.preventivo()) {
                if (p == null) {
                    continue;
                }
                TipoEquipoPreventivoEntity fila = p.id() == null ? null : tipo.getPreventivo().stream()
                        .filter(x -> x.getId().equals(p.id())).findFirst()
                        .orElseThrow(() -> error("La actividad " + p.id() + " no es del preventivo de «" + tipo.getNombre() + "»"));
                RepuestoEntity repuesto = null;
                if (p.repuestoId() != null) {
                    repuesto = repuestos.get(p.repuestoId());
                    if (repuesto == null) {
                        throw error("Repuesto no encontrado: " + p.repuestoId());
                    }
                    if (repuesto.getVidaUtilMeses() == null && repuesto.getVidaUtilHoras() == null) {
                        throw error("«" + repuesto.getNombre() + "» no tiene vida útil: no puede dar la periodicidad");
                    }
                }
                if (fila == null) {
                    fila = TipoEquipoPreventivoEntity.builder().tipoEquipo(tipo).build();
                    tipo.getPreventivo().add(fila);
                }
                fila.setActividad(obligatorio(p.actividad(), "La actividad de cada fila del preventivo"));
                fila.setRepuesto(repuesto);
                fila.setPeriodicidad(repuesto != null ? null : texto(p.periodicidad()));
                fila.setMateriales(texto(p.materiales()));
                fila.setOrden(++orden);
                fila.setStatus(true);
                if (fila.getId() != null) {
                    quedan.add(fila.getId());
                }
            }
            tipo.getPreventivo().stream()
                    .filter(x -> x.getId() != null && !quedan.contains(x.getId()))
                    .forEach(x -> x.setStatus(false));
        }
        // Los repuestos van en la lista del componente, que necesita su id: primero se guarda el tipo.
        tipoEquipoRepository.saveAndFlush(tipo);
        for (Pendiente p : pendientes) {
            catalogoRepuestos.guardarRepuestos(listaDe(p.fila()), p.repuestos());
        }
    }

    private record Pendiente(TipoEquipoComponenteEntity fila, List<ConjuntoElementosRequest.RepuestoItem> repuestos) {
    }

    /**
     * Lo que hace del componente una pieza de la plantilla (V74): casillas, detalle, paso propio, vida útil del cambio
     * total y medidas. Cada dato null se deja como estaba (clientes anteriores mandan solo la ficha del F18). Lo usan
     * también las piezas de un solo equipo ({@link SubstationPiezasEquipoService}).
     */
    public void aplicarPlantilla(TipoEquipoComponenteEntity fila, TipoEquipoRequest.Componente c) {
        if (c.disciplinas() != null) {
            Set<DisciplinaEntity> disciplinas = new HashSet<>();
            for (String codigo : c.disciplinas()) {
                if (codigo == null || codigo.isBlank()) {
                    continue;
                }
                DisciplinaEntity d = disciplinaRepository.findByCodigo(codigo.trim().toUpperCase(java.util.Locale.ROOT))
                        .orElseThrow(() -> error("Disciplina desconocida: " + codigo));
                if (!Boolean.TRUE.equals(d.getUsaEquipos())) {
                    throw error("«" + fila.getDescripcion() + "»: " + d.getNombre() + " no trabaja con equipos");
                }
                disciplinas.add(d);
            }
            fila.getDisciplinas().clear();
            fila.getDisciplinas().addAll(disciplinas);
        }
        if (!fila.getDisciplinas().isEmpty() && fila.getDescripcion().length() > LARGO_ELEMENTO) {
            throw error("«" + fila.getDescripcion().substring(0, 40) + "…»: el nombre de un componente que aparece en "
                    + "las visitas va con hasta " + LARGO_ELEMENTO + " letras");
        }
        if (c.saleEnF18() != null) {
            fila.setSaleEnF18(c.saleEnF18());
        }
        if (!Boolean.TRUE.equals(fila.getSaleEnF18()) && fila.getDisciplinas().isEmpty()) {
            throw error("«" + fila.getDescripcion() + "» no sale en el F18 ni en ninguna disciplina: márcale una de las dos cosas");
        }
        if (c.pideDetalle() != null) {
            fila.setPideDetalle(c.pideDetalle());
        }
        if (c.pasoPropio() != null) {
            fila.setPasoPropio(c.pasoPropio());
        }
        // Como en los conjuntos: la vida útil del cambio total viaja con los repuestos.
        if (c.repuestos() != null) {
            CatalogoRepuestos.validarVida(c.vidaUtilMeses(), c.vidaUtilHoras());
            fila.setVidaUtilMeses(c.vidaUtilMeses());
            fila.setVidaUtilHoras(c.vidaUtilHoras());
        }
        if (c.medidas() != null) {
            aplicarMedidas(fila, c.medidas());
        }
    }

    /** Deja exactamente esas medidas (por disciplina, grupo y nombre); las que no vienen se quitan sin borrarlas. */
    private void aplicarMedidas(TipoEquipoComponenteEntity fila, List<TipoEquipoRequest.Medida> medidas) {
        // Por identidad: la entidad es @Data y su hashCode cambia al editarla.
        Set<TipoComponenteMedidaEntity> quedan = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Set<String> vistas = new HashSet<>();
        int orden = 0;
        for (TipoEquipoRequest.Medida m : medidas) {
            if (m == null) {
                continue;
            }
            String nombre = texto(m.nombre());
            if (nombre == null) {
                throw error("Cada medida de «" + fila.getDescripcion() + "» necesita nombre");
            }
            DisciplinaEntity disciplina = fila.getDisciplinas().stream()
                    .filter(d -> d.getCodigo().equalsIgnoreCase(m.disciplina() == null ? "" : m.disciplina().trim()))
                    .findFirst()
                    .orElseThrow(() -> error("«" + nombre + "»: «" + fila.getDescripcion() + "» no aparece en " + m.disciplina()));
            String grupo = texto(m.grupo());
            String clave = disciplina.getId() + "|" + (grupo == null ? "" : ClaveNombre.de(grupo)) + "|" + ClaveNombre.de(nombre);
            if (!vistas.add(clave)) {
                continue; // repetida: cuenta una vez
            }
            String tipoMedida = m.tipo() == null ? null : m.tipo().trim().toUpperCase(java.util.Locale.ROOT);
            if (!MedidaEntity.TIPOS.contains(tipoMedida)) {
                throw error("«" + nombre + "»: el tipo debe ser NUMERO, SI_NO u OPCION");
            }
            List<String> opciones = m.opciones() == null ? List.of()
                    : m.opciones().stream().map(SubstationTiposEquipoService::texto).filter(java.util.Objects::nonNull).distinct().toList();
            if (MedidaEntity.OPCION.equals(tipoMedida) && opciones.size() < 2) {
                throw error("«" + nombre + "»: una medida de opciones necesita al menos dos");
            }
            boolean numero = MedidaEntity.NUMERO.equals(tipoMedida);
            if (numero && m.minimo() != null && m.maximo() != null && m.minimo().compareTo(m.maximo()) > 0) {
                throw error("«" + nombre + "»: el mínimo es mayor que el máximo");
            }
            TipoComponenteMedidaEntity medida = fila.getMedidas().stream()
                    .filter(x -> !quedan.contains(x) && (x.getDisciplina().getId() + "|"
                            + (x.getGrupo() == null ? "" : ClaveNombre.de(x.getGrupo())) + "|" + ClaveNombre.de(x.getNombre()))
                            .equals(clave))
                    .findFirst()
                    .orElseGet(() -> {
                        TipoComponenteMedidaEntity nueva = TipoComponenteMedidaEntity.builder().componente(fila).build();
                        fila.getMedidas().add(nueva);
                        return nueva;
                    });
            medida.setDisciplina(disciplina);
            medida.setNombre(nombre);
            medida.setGrupo(grupo);
            medida.setTipo(tipoMedida);
            medida.setUnidad(numero ? texto(m.unidad()) : null);
            medida.setMinimo(numero ? m.minimo() : null);
            medida.setMaximo(numero ? m.maximo() : null);
            medida.setEntero(numero && Boolean.TRUE.equals(m.entero()));
            medida.setOpciones(MedidaEntity.OPCION.equals(tipoMedida) ? String.join(MedidaEntity.SEPARADOR, opciones) : null);
            medida.setOrden(++orden);
            medida.setStatus(true);
            quedan.add(medida);
        }
        fila.getMedidas().stream().filter(x -> !quedan.contains(x)).forEach(x -> x.setStatus(false));
    }

    /** La lista de repuestos del componente; se crea la primera vez (no es de una disciplina: sirve en todas). */
    public ListaRepuestosEntity listaDe(TipoEquipoComponenteEntity fila) {
        if (fila.getListaRepuestos() == null) {
            String duenio = fila.getEquipo() == null ? fila.getTipoEquipo().getNombre()
                    : fila.getEquipo().getNombre() + " (" + fila.getEquipo().getEstacion().getNombre() + ")";
            String nombre = duenio + " › " + fila.getDescripcion();
            fila.setListaRepuestos(listaRepuestosRepository.save(ListaRepuestosEntity.builder()
                    .nombre(nombre.length() > LARGO_NOMBRE ? nombre.substring(0, LARGO_NOMBRE) : nombre)
                    .tipoComponente(fila)
                    .build()));
        }
        return fila.getListaRepuestos();
    }

    /** Guarda y pone sus componentes en los conjuntos donde va (V74). */
    private int proyectar(TipoEquipoEntity tipo) {
        tipoEquipoRepository.saveAndFlush(tipo);
        return plantillaTipos.sincronizar(tipo);
    }

    static String recalculadas(int recalculados) {
        return recalculados > 0 ? "; se recalculó el próximo cambio de " + recalculados + " «Cambio total»" : "";
    }

    private static String quien(EquipoEntity e) {
        return e.getNombre() + " (" + e.getEstacion().getNombre() + "): ";
    }

    private static String lugar(String rol) {
        return switch (rol) {
            case EquipoEntity.ROL_MOTOR -> "motor";
            case EquipoEntity.ROL_BOMBA -> "bomba";
            default -> "válvula";
        };
    }

    /** MOTOR, BOMBA, VALVULA; vacío = ninguno; null = el actual. */
    private static String rol(String pedido, String actual) {
        if (pedido == null) {
            return actual;
        }
        String rol = pedido.trim().toUpperCase(java.util.Locale.ROOT);
        if (rol.isEmpty()) {
            return null;
        }
        if (!EquipoEntity.ROLES_PAR.contains(rol)) {
            throw error("El rol debe ser MOTOR, BOMBA o VALVULA");
        }
        return rol;
    }

    private TipoEquipoResponse respuesta(TipoEquipoEntity t) {
        return new TipoEquipoResponse(t.getId(), t.getNombre(), t.getStatus(),
                t.getComponentes().stream().filter(TipoEquipoComponenteEntity::getStatus)
                        .map(this::componente)
                        .toList(),
                t.getPreventivo().stream().filter(TipoEquipoPreventivoEntity::getStatus)
                        .map(p -> new TipoEquipoResponse.Preventivo(p.getId(), p.getActividad(), periodicidad(p), p.getMateriales(),
                                p.getRepuesto() != null ? p.getRepuesto().getId() : null,
                                p.getRepuesto() != null ? p.getRepuesto().getNombre() : null))
                        .toList(),
                t.getId() == null ? 0 : equipoRepository.countByTipoEquipo_IdAndStatusTrue(t.getId()),
                t.getRol(), t.getVersion(), plantillaTipos.usadoEn(t));
    }

    public TipoEquipoResponse.Componente componente(TipoEquipoComponenteEntity c) {
        List<RepuestoResponse> repuestos = c.getListaRepuestos() == null ? List.of()
                : repuestoRepository.findByLista_IdOrderByOrdenAscIdAsc(c.getListaRepuestos().getId()).stream()
                        .filter(RepuestoEntity::getStatus).map(RepuestoResponse::fromEntity).toList();
        List<TipoEquipoResponse.Medida> medidas = c.getMedidas().stream().filter(TipoComponenteMedidaEntity::getStatus)
                .map(m -> new TipoEquipoResponse.Medida(m.getId(), m.getDisciplina().getCodigo(), m.getNombre(), m.getTipo(),
                        m.getUnidad(), m.getMinimo(), m.getMaximo(), m.getEntero(),
                        m.getOpciones() == null ? List.of() : List.of(m.getOpciones().split("\\|")), m.getGrupo()))
                .toList();
        return new TipoEquipoResponse.Componente(c.getId(), c.getCodigo(), c.getDescripcion(), c.getCantidad(),
                c.getDisciplinas().stream().map(DisciplinaEntity::getCodigo).sorted().toList(),
                c.getPideDetalle(), c.getPasoPropio(), c.getVidaUtilMeses(), c.getVidaUtilHoras(), repuestos, medidas,
                !repuestos.isEmpty() || c.getVidaUtilMeses() != null || c.getVidaUtilHoras() != null,
                c.getSaleEnF18());
    }

    /** «Cada 5000 horas» o «Cada 6 meses» con la vida útil del repuesto; si no tiene repuesto, la escrita. */
    static String periodicidad(TipoEquipoPreventivoEntity p) {
        RepuestoEntity r = p.getRepuesto();
        if (r == null) {
            return p.getPeriodicidad();
        }
        if (r.getVidaUtilHoras() != null) {
            return "Cada " + r.getVidaUtilHoras() + " horas";
        }
        if (r.getVidaUtilMeses() != null) {
            return r.getVidaUtilMeses() == 1 ? "Cada mes" : "Cada " + r.getVidaUtilMeses() + " meses";
        }
        return p.getPeriodicidad();
    }

    private void validarLibre(String nombre, Long propioId) {
        String clave = ClaveNombre.de(nombre);
        tipoEquipoRepository.findAllByOrderByNombreAsc().stream()
                .filter(t -> t.getStatus() && !t.getId().equals(propioId) && ClaveNombre.de(t.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(t -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un tipo de equipo «" + t.getNombre() + "»");
                });
    }

    private static String nombre(String texto) {
        String limpio = SubstationCatalogAdminService.normalizarNombre(texto == null ? "" : texto);
        if (limpio.isEmpty()) {
            throw error("El nombre es obligatorio");
        }
        return limpio.length() > LARGO_NOMBRE ? limpio.substring(0, LARGO_NOMBRE) : limpio;
    }

    static String obligatorio(String texto, String que) {
        String limpio = texto(texto);
        if (limpio == null) {
            throw error(que + " es obligatoria");
        }
        return limpio;
    }

    static String texto(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim().replaceAll("\\s+", " ");
    }

    private static ResponseStatusException error(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    // ---- Asistente «Pasar a tipo» (V74, D4) ----------------------------------------------------------------

    @Override
    @Transactional
    public com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse pasarATipo(
            com.app.usochicamochabackend.substation.application.dto.PasarATipoRequest request, UserPrincipal usuario) {
        String nombre = nombre(request.nombre());
        validarLibre(nombre, null);
        String rol = rol(request.rol(), null);
        List<com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity> conjuntos =
                request.conjuntoIds().stream().distinct()
                        .map(id -> conjuntoRepository.findById(id).filter(c -> Boolean.TRUE.equals(c.getStatus()))
                                .orElseThrow(() -> error("Conjunto no encontrado o quitado: " + id)))
                        .toList();
        for (var c : conjuntos) {
            if (!Boolean.TRUE.equals(c.getDisciplina().getUsaEquipos())) {
                throw error("«" + c.getNombre() + "»: " + c.getDisciplina().getNombre() + " no trabaja con equipos");
            }
        }
        // Componentes: los elementos propios elegidos; el mismo nombre en dos disciplinas es un solo componente.
        Map<String, TipoEquipoRequest.Componente> porNombre = new java.util.LinkedHashMap<>();
        Map<String, java.util.LinkedHashSet<String>> disciplinas = new java.util.LinkedHashMap<>();
        Map<String, List<ConjuntoElementosRequest.RepuestoItem>> repuestos = new java.util.LinkedHashMap<>();
        Map<String, List<TipoEquipoRequest.Medida>> medidas = new java.util.LinkedHashMap<>();
        Map<String, com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity> origen = new java.util.LinkedHashMap<>();
        List<String> quedan = new java.util.ArrayList<>();
        for (var c : conjuntos) {
            boolean par = Boolean.TRUE.equals(c.getEsPar());
            for (var ce : conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(c.getId())) {
                if (!ce.esPropio() || !Boolean.TRUE.equals(ce.getStatus()) || Boolean.TRUE.equals(ce.getProvisional())
                        || !Boolean.TRUE.equals(ce.getElemento().getStatus())) {
                    continue;
                }
                boolean pasa = request.elementoIds() != null
                        ? request.elementoIds().contains(ce.getElemento().getId())
                        : !Boolean.TRUE.equals(ce.getPasoPropio()) && !Boolean.TRUE.equals(ce.getPiezaUnica())
                                && (!par || rol == null || rol.equals(ce.getDestino()));
                if (!pasa) {
                    quedan.add(c.getNombre() + " › " + ce.getElemento().getNombre());
                    continue;
                }
                String clave = ClaveNombre.de(ce.getElemento().getNombre());
                origen.putIfAbsent(clave, ce);
                disciplinas.computeIfAbsent(clave, k -> new java.util.LinkedHashSet<>()).add(c.getDisciplina().getCodigo());
                repuestos.computeIfAbsent(clave, k -> new java.util.ArrayList<>());
                java.util.Set<String> yaEstan = new HashSet<>();
                repuestos.get(clave).forEach(r -> yaEstan.add(ClaveNombre.sinSeparadores(r.nombre())));
                catalogoRepuestos.todosDe(ce).stream()
                        .filter(r -> Boolean.TRUE.equals(r.getStatus()) && !Boolean.TRUE.equals(r.getProvisional()))
                        .filter(r -> yaEstan.add(ClaveNombre.sinSeparadores(r.getNombre())))
                        .forEach(r -> repuestos.get(clave).add(new ConjuntoElementosRequest.RepuestoItem(null, r.getNombre(),
                                r.getUnidad(), r.getVidaUtilMeses(), r.getVidaUtilHoras())));
                medidas.computeIfAbsent(clave, k -> new java.util.ArrayList<>());
                catalogoMedidas.delConjuntoElemento(ce.getId()).stream().filter(MedidaEntity::getStatus)
                        .forEach(m -> medidas.get(clave).add(new TipoEquipoRequest.Medida(c.getDisciplina().getCodigo(),
                                m.getNombre(), m.getTipo(), m.getUnidad(), m.getMinimo(), m.getMaximo(), m.getEntero(),
                                m.listaOpciones(), m.getGrupo())));
            }
        }
        origen.forEach((clave, ce) -> porNombre.put(clave, new TipoEquipoRequest.Componente(null, null,
                ce.getElemento().getNombre(), null, List.copyOf(disciplinas.get(clave)), ce.getPideDetalle(), false,
                ce.getVidaUtilMeses(), ce.getVidaUtilHoras(), repuestos.get(clave), medidas.get(clave))));
        if (porNombre.isEmpty()) {
            throw error("Ninguno de esos conjuntos tiene elementos que pasar al tipo");
        }
        // Equipos: los pedidos, o los activos de esos conjuntos sin tipo (en un par, los del papel del tipo).
        // Los que no lo toman se dicen con el porqué (prueba del tipo al límite 2026-12-23).
        Map<Long, String> saltados = new java.util.LinkedHashMap<>();
        List<EquipoEntity> equipos;
        if (request.equipoIds() != null) {
            equipos = equipoRepository.findAllById(request.equipoIds()).stream()
                    .filter(e -> Boolean.TRUE.equals(e.getStatus()))
                    .filter(e -> {
                        if (rol != null && e.getRolPar() != null && !rol.equals(e.getRolPar())) {
                            saltados.put(e.getId(), quien(e) + "es " + lugar(e.getRolPar()) + " y el tipo es de " + lugar(rol));
                            return false;
                        }
                        return true;
                    }).toList();
        } else {
            List<EquipoEntity> todos = equipoRepository.findAll();
            equipos = conjuntos.stream()
                    .flatMap(c -> todos.stream()
                            .filter(e -> Boolean.TRUE.equals(e.getStatus()) && e.estaEn(c.getId()))
                            .filter(e -> {
                                if (e.getTipoEquipo() != null) {
                                    saltados.putIfAbsent(e.getId(), quien(e) + "ya es «" + e.getTipoEquipo().getNombre() + "»");
                                    return false;
                                }
                                if (Boolean.TRUE.equals(c.getEsPar()) && rol != null && !rol.equals(e.getRolPar())) {
                                    saltados.putIfAbsent(e.getId(), quien(e) + (e.getRolPar() == null ? "no tiene lugar en su línea"
                                            : "es " + lugar(e.getRolPar()) + " y el tipo es de " + lugar(rol)));
                                    return false;
                                }
                                return true;
                            }))
                    .distinct().toList();
        }
        equipos.forEach(e -> saltados.remove(e.getId()));
        List<String> noLoToman = saltados.values().stream().sorted().toList();
        List<com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse.Componente> resumen =
                porNombre.values().stream()
                        .map(c -> new com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse.Componente(
                                c.descripcion(), c.disciplinas(), c.repuestos().size(), c.medidas().size()))
                        .toList();
        List<String> nombresEquipos = equipos.stream()
                .map(e -> e.getNombre() + " (" + e.getEstacion().getNombre() + ")").sorted().toList();
        if (Boolean.TRUE.equals(request.simular())) {
            return new com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse(true, nombre, resumen,
                    nombresEquipos, quedan, null, noLoToman);
        }

        TipoEquipoEntity tipo = tipoEquipoRepository.save(TipoEquipoEntity.builder().nombre(nombre).rol(rol).build());
        aplicarListas(tipo, new TipoEquipoRequest(nombre, List.copyOf(porNombre.values()), null, rol, null));
        for (EquipoEntity e : equipos) {
            e.setTipoEquipo(tipo);
            e.getComponentesQuitados().clear();
        }
        equipoRepository.saveAll(equipos);
        if (Boolean.TRUE.equals(request.porDefecto())) {
            // En un par, el tipo por defecto del papel del tipo (motor o bomba); sin ese papel, el par no lo toma.
            conjuntos.forEach(c -> {
                if (!Boolean.TRUE.equals(c.getEsPar())) {
                    c.setTipoEquipo(tipo);
                } else if (EquipoEntity.ROL_MOTOR.equals(rol)) {
                    c.setTipoEquipo(tipo);
                } else if (EquipoEntity.ROL_BOMBA.equals(rol)) {
                    c.setTipoEquipoBomba(tipo);
                } else {
                    return;
                }
                conjuntoRepository.save(c);
            });
        }
        equipoRepository.flush();
        proyectar(tipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " pasó a tipo de equipo «" + nombre + "» "
                + porNombre.size() + " elementos de " + conjuntos.stream()
                .map(c -> c.getNombre() + " (" + c.getDisciplina().getCodigo() + ")").collect(Collectors.joining(", "))
                + " y se lo puso a " + equipos.size() + " equipos");
        return new com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse(false, nombre, resumen,
                nombresEquipos, quedan, respuesta(tipo), noLoToman);
    }

    /**
     * Un tipo que es el tipo por defecto del motor o de la bomba de un conjunto por par no puede cambiar a otro rol: el
     * equipo que nazca en la primera visita tendría las piezas de la otra parte de la línea.
     */
    private void revisarRolPorDefecto(TipoEquipoEntity tipo) {
        for (var c : conjuntoRepository.findByTipoEquipo_IdAndStatusTrue(tipo.getId())) {
            if (Boolean.TRUE.equals(c.getEsPar()) && !EquipoEntity.ROL_MOTOR.equals(tipo.getRol())) {
                throw error("«" + tipo.getNombre() + "» es el tipo del motor que nace en «" + c.getNombre()
                        + "»: su rol debe seguir siendo Motor (cámbialo antes en el conjunto)");
            }
        }
        for (var c : conjuntoRepository.findByTipoEquipoBomba_IdAndStatusTrue(tipo.getId())) {
            if (!EquipoEntity.ROL_BOMBA.equals(tipo.getRol())) {
                throw error("«" + tipo.getNombre() + "» es el tipo de la bomba que nace en «" + c.getNombre()
                        + "»: su rol debe seguir siendo Bomba (cámbialo antes en el conjunto)");
            }
        }
    }

    private TipoEquipoEntity buscar(Long id) {
        return tipoEquipoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de equipo no encontrado: " + id));
    }
}
