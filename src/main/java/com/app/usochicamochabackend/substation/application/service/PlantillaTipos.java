package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoComponenteMedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.TipoEquipoComponenteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * El tipo de equipo como plantilla (V74). Los componentes de un tipo se proyectan como elementos de cada conjunto
 * donde hay equipos de ese tipo (o que lo tiene por defecto), solo en las disciplinas marcadas en cada componente:
 * filas de mant_conjunto_elemento con tipo_equipo_id. Así la visita, los repuestos (la lista del componente), las
 * medidas (copiadas por nombre), el «Cambio total», el «Por revisar», la hoja de vida y el celular siguen funcionando
 * sobre mant_conjunto_elemento sin saber de dónde vino cada fila.
 * <p>
 * Se llama después de guardar un tipo, un equipo (su tipo o sus conjuntos) o el tipo por defecto de un conjunto. Es
 * idempotente: deja exactamente lo que dice el tipo y quita (status = false, nunca borra) lo que sobra.
 */
@Component
@RequiredArgsConstructor
public class PlantillaTipos {

    /** Las filas de los tipos van después de los elementos propios del conjunto. */
    static final int ORDEN_BASE = 1000;
    /** Y las piezas solo de un equipo (V78), después de las de su tipo. */
    static final int ORDEN_PIEZAS = 5000;
    private static final int LARGO_ELEMENTO = 200;

    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final TipoEquipoComponenteRepository componenteRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final EquipoRepository equipoRepository;
    private final ElementoRepository elementoRepository;
    private final CatalogoElementos catalogoElementos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CatalogoMedidas catalogoMedidas;

    /** Proyecta cada uno de esos tipos (sin repetir; null se ignora). Devuelve las visitas recalculadas. */
    public int sincronizar(Collection<TipoEquipoEntity> tipos) {
        Map<Long, TipoEquipoEntity> unicos = new LinkedHashMap<>();
        tipos.stream().filter(Objects::nonNull).forEach(t -> unicos.putIfAbsent(t.getId(), t));
        return unicos.values().stream().mapToInt(this::sincronizar).sum();
    }

    /**
     * Deja las filas del tipo como dice el tipo: una por componente vigente y por conjunto donde va, en la disciplina
     * del conjunto si el componente está marcado para ella. Devuelve cuántas visitas con «Cambio total» se
     * recalcularon porque cambió la vida útil de un componente.
     */
    public int sincronizar(TipoEquipoEntity tipo) {
        if (tipo == null || tipo.getId() == null) {
            return 0;
        }
        return proyectar(new Duenio(tipo, null, tipo.getRol()), conjuntoElementoRepository.findByTipoEquipo_Id(tipo.getId()),
                Boolean.TRUE.equals(tipo.getStatus()) ? conjuntosDe(tipo) : Set.of(), tipo.getComponentes());
    }

    /**
     * Las piezas solo de ese equipo (V78) en sus conjuntos vigentes, con las mismas reglas que las de un tipo. Se llama
     * al guardar una pieza y al cambiar los conjuntos, el papel en la línea o el estado del equipo.
     */
    public int sincronizarPiezas(EquipoEntity equipo) {
        if (equipo == null || equipo.getId() == null) {
            return 0;
        }
        List<TipoEquipoComponenteEntity> piezas = componenteRepository.findByEquipo_IdOrderByOrdenAscIdAsc(equipo.getId());
        if (piezas.isEmpty()) {
            return 0;
        }
        Set<ConjuntoEntity> conjuntos = new java.util.TreeSet<>(Comparator.comparing(ConjuntoEntity::getId));
        if (Boolean.TRUE.equals(equipo.getStatus())) {
            equipo.conjuntosVigentes().stream().filter(c -> Boolean.TRUE.equals(c.getStatus())).forEach(conjuntos::add);
        }
        return proyectar(new Duenio(null, equipo, equipo.getRolPar()), conjuntoElementoRepository.findByEquipo_Id(equipo.getId()),
                conjuntos, piezas);
    }

    /** De quién son las filas: un tipo (V74) o un solo equipo (V78); {@code rol} = su papel en un par. */
    private record Duenio(TipoEquipoEntity tipo, EquipoEntity equipo, String rol) {
    }

    private int proyectar(Duenio duenio, List<ConjuntoElementoEntity> actuales, Set<ConjuntoEntity> conjuntos,
            List<TipoEquipoComponenteEntity> todos) {
        Map<String, ConjuntoElementoEntity> porClave = new LinkedHashMap<>();
        actuales.forEach(x -> porClave.put(clave(x.getConjunto(), x.getElemento()), x));
        Set<String> hechas = new HashSet<>();
        int recalculados = 0;
        for (ConjuntoEntity conjunto : conjuntos) {
            DisciplinaEntity disciplina = conjunto.getDisciplina();
            List<TipoEquipoComponenteEntity> componentes = todos.stream()
                    .filter(c -> Boolean.TRUE.equals(c.getStatus()) && c.apareceEn(disciplina.getId()))
                    .sorted(Comparator.comparing(TipoEquipoComponenteEntity::getOrden)
                            .thenComparing(TipoEquipoComponenteEntity::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            for (TipoEquipoComponenteEntity componente : componentes) {
                ElementoEntity elemento = elementoVigente(disciplina, nombreEnConjunto(componente, conjunto, duenio.rol()));
                String clave = clave(conjunto, elemento);
                if (!hechas.add(clave)) {
                    continue; // dos componentes con el mismo nombre en el tipo: cuenta el primero
                }
                ConjuntoElementoEntity ce = porClave.getOrDefault(clave, ConjuntoElementoEntity.builder()
                        .conjunto(conjunto).elemento(elemento).tipoEquipo(duenio.tipo()).equipo(duenio.equipo()).build());
                ce.setTipoComponente(componente);
                ce.setOrden((duenio.equipo() != null ? ORDEN_PIEZAS : ORDEN_BASE) + componente.getOrden());
                ce.setPideDetalle(Boolean.TRUE.equals(componente.getPideDetalle()));
                ce.setPasoPropio(Boolean.TRUE.equals(componente.getPasoPropio()));
                ce.setDestino(destinoEn(conjunto, duenio.rol()));
                ce.setPiezaUnica(false);
                ce.setListaRepuestos(componente.getListaRepuestos());
                ce.setProvisional(false);
                ce.setStatus(true);
                ConjuntoElementoEntity guardado = conjuntoElementoRepository.save(ce);
                porClave.put(clave, guardado);
                recalculados += catalogoRepuestos.guardarVidaCompleto(guardado, componente.getVidaUtilMeses(),
                        componente.getVidaUtilHoras());
                catalogoMedidas.guardarMedidas(guardado, medidasEn(componente, disciplina));
            }
        }
        porClave.forEach((clave, x) -> {
            if (Boolean.TRUE.equals(x.getStatus()) && !hechas.contains(clave)) {
                x.setStatus(false);
                conjuntoElementoRepository.save(x);
            }
        });
        return recalculados;
    }

    private static String clave(ConjuntoEntity conjunto, ElementoEntity elemento) {
        return conjunto.getId() + "|" + elemento.getId();
    }

    /** Dónde se ven ahora los componentes del tipo, para avisar en la web «lo usan 12 motores en 5 estaciones». */
    public List<com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse.UsadoEn> usadoEn(TipoEquipoEntity tipo) {
        if (tipo.getId() == null) {
            return List.of();
        }
        List<EquipoEntity> equipos = equipoRepository.findByTipoEquipo_IdAndStatusTrue(tipo.getId());
        Set<Long> porDefecto = new HashSet<>();
        conjuntoRepository.conTipoPorDefecto(tipo.getId()).forEach(c -> porDefecto.add(c.getId()));
        return conjuntosDe(tipo).stream()
                .map(c -> new com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse.UsadoEn(
                        c.getId(), c.getNombre(), c.getDisciplina().getCodigo(),
                        equipos.stream().filter(e -> e.estaEn(c.getId())).count(), porDefecto.contains(c.getId())))
                .toList();
    }

    /** Donde va el tipo: los conjuntos vigentes de sus equipos activos y los que lo tienen por defecto. */
    Set<ConjuntoEntity> conjuntosDe(TipoEquipoEntity tipo) {
        Set<ConjuntoEntity> conjuntos = new java.util.TreeSet<>(Comparator.comparing(ConjuntoEntity::getId));
        equipoRepository.findByTipoEquipo_IdAndStatusTrue(tipo.getId())
                .forEach((EquipoEntity e) -> conjuntos.addAll(e.conjuntosVigentes()));
        conjuntos.addAll(conjuntoRepository.conTipoPorDefecto(tipo.getId()));
        conjuntos.removeIf(c -> !Boolean.TRUE.equals(c.getStatus()));
        return conjuntos;
    }

    /**
     * El nombre del elemento en ese conjunto. En un conjunto por par se le agrega «del motor» o «de la bomba» según el
     * rol del tipo o el papel del equipo («Rodamientos» del motor y de la bomba son elementos distintos de la línea, como ya se llamaban);
     * si ya lo dice, se deja.
     */
    static String nombreEnConjunto(TipoEquipoComponenteEntity componente, ConjuntoEntity conjunto, String rol) {
        String nombre = SubstationCatalogAdminService.normalizarNombre(componente.getDescripcion());
        String sufijo = Boolean.TRUE.equals(conjunto.getEsPar()) ? sufijoDelRol(rol) : null;
        if (sufijo != null && !ClaveNombre.de(nombre).endsWith(ClaveNombre.de(sufijo))) {
            nombre = nombre + " " + sufijo;
        }
        return nombre.length() > LARGO_ELEMENTO ? nombre.substring(0, LARGO_ELEMENTO).trim() : nombre;
    }

    private static String sufijoDelRol(String rol) {
        if (EquipoEntity.ROL_MOTOR.equals(rol)) {
            return "del motor";
        }
        if (EquipoEntity.ROL_BOMBA.equals(rol)) {
            return "de la bomba";
        }
        return null;
    }

    /** En un par, lo del tipo va al equipo de su rol (motor o bomba); fuera del par no hay destino. */
    private static String destinoEn(ConjuntoEntity conjunto, String rol) {
        if (!Boolean.TRUE.equals(conjunto.getEsPar())) {
            return null;
        }
        if (EquipoEntity.ROL_MOTOR.equals(rol)) {
            return ConjuntoElementoEntity.DESTINO_MOTOR;
        }
        if (EquipoEntity.ROL_BOMBA.equals(rol)) {
            return ConjuntoElementoEntity.DESTINO_BOMBA;
        }
        return null;
    }

    /** El elemento con ese nombre en la disciplina, activo y revisado (lo pone un administrador desde el tipo). */
    private ElementoEntity elementoVigente(DisciplinaEntity disciplina, String nombre) {
        ElementoEntity elemento = catalogoElementos.elementoPorNombre(disciplina, nombre, false);
        if (!Boolean.TRUE.equals(elemento.getStatus()) || Boolean.TRUE.equals(elemento.getProvisional())) {
            elemento.setStatus(true);
            elemento.setProvisional(false);
            elemento = elementoRepository.save(elemento);
        }
        return elemento;
    }

    /** Lo que se mide del componente en esa disciplina, como lo recibe {@link CatalogoMedidas#guardarMedidas}. */
    private static List<ConjuntoElementosRequest.MedidaItem> medidasEn(TipoEquipoComponenteEntity componente,
            DisciplinaEntity disciplina) {
        return componente.getMedidas().stream()
                .filter(m -> Boolean.TRUE.equals(m.getStatus()) && m.getDisciplina().getId().equals(disciplina.getId()))
                .sorted(Comparator.comparing(TipoComponenteMedidaEntity::getOrden).thenComparing(TipoComponenteMedidaEntity::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(m -> new ConjuntoElementosRequest.MedidaItem(null, m.getNombre(), m.getTipo(), m.getUnidad(),
                        m.getMinimo(), m.getMaximo(), m.getEntero(),
                        m.getOpciones() == null ? null : List.of(m.getOpciones().split("\\|")), m.getGrupo()))
                .toList();
    }
}
