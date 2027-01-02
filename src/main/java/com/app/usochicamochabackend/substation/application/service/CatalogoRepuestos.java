package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Los repuestos de cada elemento dentro de su conjunto (V55): los botones del paso «Repuestos» del
 * móvil y su vida útil. El catálogo arranca vacío y crece con «Otro» (queda «Por revisar»).
 */
@Component
@RequiredArgsConstructor
public class CatalogoRepuestos {

    /** Largo de las columnas de nombre y unidad. */
    static final int LARGO_NOMBRE = 200;
    static final int LARGO_UNIDAD = 30;

    private final RepuestoRepository repuestoRepository;
    private final EjecucionRepuestoRepository ejecucionRepuestoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoEquipos catalogoEquipos;
    private final com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository conjuntoRepository;

    /** Cada cuánto se cambia: en meses o en horas (nunca las dos); las dos null = sin fecha. */
    public record Vida(Integer meses, Integer horas) {
        public static final Vida NINGUNA = new Vida(null, null);
    }

    /**
     * Vida útil de lo que se cambió en una visita: la del repuesto del catálogo, o la del elemento en su
     * conjunto si fue «Cambio total» (V58).
     */
    public Vida vidaDe(EjecucionRepuestoEntity r) {
        if (r.getRepuesto() != null) {
            return new Vida(r.getRepuesto().getVidaUtilMeses(), r.getRepuesto().getVidaUtilHoras());
        }
        if (Boolean.TRUE.equals(r.getElementoCompleto()) && r.getConjunto() != null && r.getElemento() != null) {
            return conjuntoElementoRepository.paraEquipo(r.getConjunto().getId(), r.getElemento().getId(), r.getEquipo())
                    .map(ce -> new Vida(ce.getVidaUtilMeses(), ce.getVidaUtilHoras()))
                    .orElse(Vida.NINGUNA);
        }
        return Vida.NINGUNA;
    }

    /**
     * Guarda la vida útil de «Cambio total» de un elemento en su conjunto. Si cambió, recalcula el
     * próximo cambio de todo lo ya registrado como completo en ese elemento (decisión 01/12/2026) y
     * devuelve cuántos registros se recalcularon.
     */
    public int guardarVidaCompleto(ConjuntoElementoEntity ce, Integer meses, Integer horas) {
        validarVida(meses, horas);
        if (Objects.equals(ce.getVidaUtilMeses(), meses) && Objects.equals(ce.getVidaUtilHoras(), horas)) {
            return 0;
        }
        ce.setVidaUtilMeses(meses);
        ce.setVidaUtilHoras(horas);
        conjuntoElementoRepository.save(ce);
        Vida vida = new Vida(meses, horas);
        // Solo los de los equipos que leen esta fila (V74): «Rodamientos» del Motor 50 HP no mueve los del de 150 HP.
        List<EjecucionRepuestoEntity> completos = ejecucionRepuestoRepository
                .completosDe(ce.getConjunto().getId(), ce.getElemento().getId()).stream()
                .filter(r -> conjuntoElementoRepository.paraEquipo(ce.getConjunto().getId(), ce.getElemento().getId(), r.getEquipo())
                        .map(x -> x.getId().equals(ce.getId())).orElse(false))
                .toList();
        for (EjecucionRepuestoEntity r : completos) {
            r.setProximoCambioFecha(proximoCambioFecha(vida, r.getEjecucion().getFecha()));
            r.setProximoCambioHoras(proximoCambioHoras(vida, catalogoEquipos.horasEnLaVisita(r.getEjecucion(), r.getEquipo())));
        }
        ejecucionRepuestoRepository.saveAll(completos);
        return completos.size();
    }

    /** Próximo cambio de todas las visitas que usaron ese repuesto, con su vida útil actual. */
    private void recalcularProximos(RepuestoEntity repuesto) {
        Vida vida = new Vida(repuesto.getVidaUtilMeses(), repuesto.getVidaUtilHoras());
        List<EjecucionRepuestoEntity> usos = ejecucionRepuestoRepository.deRepuesto(repuesto.getId());
        for (EjecucionRepuestoEntity r : usos) {
            r.setProximoCambioFecha(proximoCambioFecha(vida, r.getEjecucion().getFecha()));
            r.setProximoCambioHoras(proximoCambioHoras(vida, catalogoEquipos.horasEnLaVisita(r.getEjecucion(), r.getEquipo())));
        }
        ejecucionRepuestoRepository.saveAll(usos);
    }

    /**
     * Repuestos vigentes de cada elemento-en-conjunto, en su orden: los de su lista si tiene una (V61, D19), si no
     * los suyos.
     */
    public Map<Long, List<RepuestoResponse>> vigentesPorConjuntoElemento(Collection<ConjuntoElementoEntity> ces) {
        if (ces.isEmpty()) {
            return Map.of();
        }
        List<Long> propios = ces.stream().filter(ce -> ce.getListaRepuestos() == null).map(ConjuntoElementoEntity::getId).toList();
        List<Long> listas = ces.stream().filter(ce -> ce.getListaRepuestos() != null)
                .map(ce -> ce.getListaRepuestos().getId()).distinct().toList();
        Map<Long, List<RepuestoResponse>> porElemento = propios.isEmpty() ? Map.of()
                : repuestoRepository.findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(propios).stream()
                        .filter(RepuestoEntity::getStatus)
                        .collect(Collectors.groupingBy(r -> r.getConjuntoElemento().getId(),
                                Collectors.mapping(RepuestoResponse::fromEntity, Collectors.toList())));
        Map<Long, List<RepuestoResponse>> porLista = listas.isEmpty() ? Map.of()
                : repuestoRepository.findByLista_IdInOrderByOrdenAscIdAsc(listas).stream()
                        .filter(RepuestoEntity::getStatus)
                        .collect(Collectors.groupingBy(r -> r.getLista().getId(),
                                Collectors.mapping(RepuestoResponse::fromEntity, Collectors.toList())));
        Map<Long, List<RepuestoResponse>> resultado = new java.util.HashMap<>();
        for (ConjuntoElementoEntity ce : ces) {
            List<RepuestoResponse> suyos = ce.getListaRepuestos() != null
                    ? porLista.get(ce.getListaRepuestos().getId()) : porElemento.get(ce.getId());
            if (suyos != null) {
                resultado.put(ce.getId(), suyos);
            }
        }
        return resultado;
    }

    /** Todos los repuestos que sirven en el elemento (también los quitados): los de su lista, o los suyos. */
    public List<RepuestoEntity> todosDe(ConjuntoElementoEntity ce) {
        return ce.getListaRepuestos() != null
                ? repuestoRepository.findByLista_IdOrderByOrdenAscIdAsc(ce.getListaRepuestos().getId())
                : repuestoRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(ce.getId());
    }

    /**
     * ¿El repuesto sirve en ese elemento? Uno suyo o uno de su lista. Uno suyo sigue valiendo después de pasarlo a
     * una lista: una visita sin señal pudo usarlo.
     */
    public static boolean sirveEn(RepuestoEntity r, ConjuntoElementoEntity ce) {
        return r.getConjuntoElemento() != null && r.getConjuntoElemento().getId().equals(ce.getId())
                || r.getLista() != null && ce.getListaRepuestos() != null
                        && r.getLista().getId().equals(ce.getListaRepuestos().getId());
    }

    /**
     * Deja en el elemento exactamente esos repuestos, en ese orden (Configuración). Lo que no venga se
     * quita sin borrarlo (las visitas lo siguen mostrando). Elegidos por el administrador: quedan revisados.
     */
    public void guardarRepuestos(ConjuntoElementoEntity ce, List<ConjuntoElementosRequest.RepuestoItem> items) {
        // Al dejar de usar la lista, la web reenvía las piezas de la lista que veía: pasan a ser propias, por nombre.
        Set<Long> deListas = repuestoRepository.findAllById(items.stream().filter(java.util.Objects::nonNull)
                        .map(ConjuntoElementosRequest.RepuestoItem::id).filter(java.util.Objects::nonNull).toList()).stream()
                .filter(r -> r.getLista() != null).map(RepuestoEntity::getId).collect(Collectors.toSet());
        if (!deListas.isEmpty()) {
            items = items.stream().map(i -> i != null && deListas.contains(i.id())
                    ? new ConjuntoElementosRequest.RepuestoItem(null, i.nombre(), i.unidad(), i.vidaUtilMeses(), i.vidaUtilHoras())
                    : i).toList();
        }
        guardar(repuestoRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(ce.getId()), items,
                () -> RepuestoEntity.builder().conjuntoElemento(ce).build(), "«" + ce.getElemento().getNombre() + "»");
    }

    /**
     * Agrega UN repuesto al elemento (o a su lista compartida, si usa una) sin tocar los demás: desde un componente
     * del tipo de equipo. Por referencia ({@link ClaveNombre#sinSeparadores}): si ya hay uno activo y revisado, 409;
     * uno quitado o «Por revisar» con esa referencia se reutiliza y queda revisado, con la vida útil nueva (las visitas
     * que ya lo usaron la toman, como al guardarlo en Configuración).
     */
    public RepuestoEntity agregarUno(ConjuntoElementoEntity ce, String nombreRepuesto, String unidadRepuesto,
            Integer vidaUtilMeses, Integer vidaUtilHoras) {
        if (nombreRepuesto == null || nombreRepuesto.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El repuesto necesita un nombre");
        }
        validarVida(vidaUtilMeses, vidaUtilHoras);
        String limpio = nombre(nombreRepuesto);
        String clave = ClaveNombre.sinSeparadores(limpio);
        List<RepuestoEntity> actuales = todosDe(ce);
        String dondeEsta = ce.getListaRepuestos() != null ? "la lista «" + ce.getListaRepuestos().getNombre() + "»"
                : "«" + ce.getElemento().getNombre() + "»";
        RepuestoEntity r = actuales.stream()
                .filter(x -> ClaveNombre.sinSeparadores(x.getNombre()).equals(clave))
                .findFirst()
                .orElse(null);
        if (r != null && r.getStatus() && !Boolean.TRUE.equals(r.getProvisional())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + r.getNombre() + "» ya es repuesto de " + dondeEsta);
        }
        int orden = actuales.stream().filter(RepuestoEntity::getStatus).mapToInt(x -> x.getOrden() == null ? 0 : x.getOrden())
                .max().orElse(0) + 1;
        boolean existia = r != null;
        if (r == null) {
            r = RepuestoEntity.builder()
                    .conjuntoElemento(ce.getListaRepuestos() == null ? ce : null)
                    .lista(ce.getListaRepuestos())
                    .build();
        }
        if (!existia || !r.getStatus()) {
            r.setOrden(orden);
        }
        r.setNombre(limpio);
        r.setUnidad(unidad(unidadRepuesto));
        r.setVidaUtilMeses(vidaUtilMeses);
        r.setVidaUtilHoras(vidaUtilHoras);
        r.setProvisional(false);
        r.setStatus(true);
        RepuestoEntity guardado = repuestoRepository.save(r);
        if (existia) {
            recalcularProximos(guardado);
        }
        return guardado;
    }

    /** Igual que {@link #guardarRepuestos}, para una lista compartida (V61). */
    public void guardarRepuestos(ListaRepuestosEntity lista, List<ConjuntoElementosRequest.RepuestoItem> items) {
        guardar(repuestoRepository.findByLista_IdOrderByOrdenAscIdAsc(lista.getId()), items,
                () -> RepuestoEntity.builder().lista(lista).build(), "la lista «" + lista.getNombre() + "»");
    }

    /**
     * Los repuestos se comparan por su referencia ({@link ClaveNombre#sinSeparadores}): «6311-ZZ» y «6311 zz» son
     * el mismo, como en el índice único de la base.
     */
    private void guardar(List<RepuestoEntity> actuales, List<ConjuntoElementosRequest.RepuestoItem> items,
            java.util.function.Supplier<RepuestoEntity> nuevo, String dondeEsta) {
        Set<Long> quedan = new HashSet<>();
        Set<String> vistos = new HashSet<>();
        int orden = 0;
        for (ConjuntoElementosRequest.RepuestoItem item : items) {
            if (item == null) {
                continue;
            }
            validarVida(item.vidaUtilMeses(), item.vidaUtilHoras());
            RepuestoEntity r;
            if (item.id() != null) {
                r = actuales.stream().filter(x -> x.getId().equals(item.id())).findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "El repuesto " + item.id() + " no es de " + dondeEsta));
            } else if (item.nombre() != null && !item.nombre().isBlank()) {
                String clave = ClaveNombre.sinSeparadores(nombre(item.nombre()));
                r = actuales.stream()
                        .filter(x -> ClaveNombre.sinSeparadores(x.getNombre()).equals(clave))
                        .findFirst()
                        .orElseGet(nuevo);
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada repuesto necesita id o nombre");
            }
            // El nombre se decide antes de tocar la entidad: si es un repetido de la lista, la entidad ya
            // cargada no debe cambiar (se guardaría al confirmar aunque se salte).
            String nuevoNombre = item.nombre() != null && !item.nombre().isBlank() ? nombre(item.nombre()) : null;
            // Renombrar uno existente con el nombre de otro del mismo dueño: se avisa. Si no, el renombrado
            // se saltaría como repetido y quedaría quitado sin que nadie lo note.
            if (item.id() != null && nuevoNombre != null) {
                String claveNueva = ClaveNombre.sinSeparadores(nuevoNombre);
                RepuestoEntity propio = r;
                actuales.stream()
                        .filter(x -> !x.getId().equals(propio.getId()) && x.getStatus()
                                && ClaveNombre.sinSeparadores(x.getNombre()).equals(claveNueva))
                        .findFirst()
                        .ifPresent(x -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un repuesto «" + x.getNombre()
                                    + "» en " + dondeEsta + ". Si son el mismo, únelos.");
                        });
            }
            String nombreFinal = nuevoNombre != null ? nuevoNombre : r.getNombre();
            if (nombreFinal == null || !vistos.add(ClaveNombre.sinSeparadores(nombreFinal))) {
                continue; // repetido en la lista (por id o por nombre): cuenta una vez
            }
            boolean cambiaVida = r.getId() != null && (!Objects.equals(r.getVidaUtilMeses(), item.vidaUtilMeses())
                    || !Objects.equals(r.getVidaUtilHoras(), item.vidaUtilHoras()));
            r.setNombre(nombreFinal);
            r.setUnidad(unidad(item.unidad()));
            r.setVidaUtilMeses(item.vidaUtilMeses());
            r.setVidaUtilHoras(item.vidaUtilHoras());
            r.setOrden(++orden);
            // Guardar no confirma (revisión 2026-12-22): un «Por revisar» que vuelve en la lista sigue por revisar
            // hasta que el administrador lo confirme (PATCH /repuestos/{id}/confirmar). Uno nuevo de la web no lo es.
            if (r.getId() == null || !r.getStatus()) {
                r.setProvisional(false);
            }
            r.setStatus(true);
            RepuestoEntity guardado = repuestoRepository.save(r);
            if (cambiaVida) {
                // Las visitas que ya lo usaron toman la vida útil nueva (QA 2026-12-17: un «Por revisar» aceptado
                // con su periodicidad, o una pieza propia a la que se le cambió, dejaba las visitas sin fecha o con
                // la vieja). En una lista la comparten todos sus elementos.
                recalcularProximos(guardado);
            }
            quedan.add(guardado.getId());
        }
        actuales.stream()
                .filter(x -> x.getStatus() && !quedan.contains(x.getId()))
                .forEach(x -> {
                    x.setStatus(false);
                    repuestoRepository.save(x);
                });
    }

    /**
     * «Otro» desde el móvil: el repuesto con esa referencia en el elemento o en su lista (sin mayúsculas, tildes,
     * espacios ni guiones) o uno nuevo «Por revisar». Uno quitado antes se reutiliza y vuelve a quedar por revisar.
     * Dos teléfonos que escriben lo mismo sin señal chocan en el índice único; el registro de la visita lo reintenta
     * una vez y el segundo encuentra el del primero (ver {@code SubstationController}).
     */
    public RepuestoEntity porNombre(ConjuntoElementoEntity ce, String texto) {
        String limpio = nombre(texto);
        String clave = ClaveNombre.sinSeparadores(limpio);
        List<RepuestoEntity> actuales = todosDe(ce);
        return actuales.stream()
                .filter(x -> ClaveNombre.sinSeparadores(x.getNombre()).equals(clave))
                .findFirst()
                .map(x -> {
                    if (!x.getStatus()) {
                        x.setStatus(true);
                        x.setProvisional(true);
                        cambioDeOperario(ce);
                        return repuestoRepository.save(x);
                    }
                    return x;
                })
                .orElseGet(() -> {
                    cambioDeOperario(ce);
                    return repuestoRepository.save(RepuestoEntity.builder()
                            .conjuntoElemento(ce.getListaRepuestos() == null ? ce : null)
                            .lista(ce.getListaRepuestos())
                            .nombre(limpio)
                            .provisional(true)
                            .orden(actuales.stream().mapToInt(RepuestoEntity::getOrden).max().orElse(0) + 1)
                            .build());
                });
    }

    /**
     * Un operario dejó algo nuevo «Por revisar» en este conjunto (o en la lista que comparte con otros): su versión
     * sube, así una página de Configuración abierta desde antes recibe 409 al guardar en vez de borrar lo que llegó
     * (revisión 2026-12-22).
     */
    void cambioDeOperario(ConjuntoElementoEntity ce) {
        java.util.Set<com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity> conjuntos = new java.util.LinkedHashSet<>();
        conjuntos.add(ce.getConjunto());
        if (ce.getListaRepuestos() != null) {
            conjuntoElementoRepository.findByListaRepuestos_IdAndStatusTrue(ce.getListaRepuestos().getId())
                    .forEach(x -> conjuntos.add(x.getConjunto()));
        }
        subirVersion(conjuntos);
    }

    void subirVersion(java.util.Collection<com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity> conjuntos) {
        // En la base, no en la entidad: ver ConjuntoRepository.subirVersion.
        List<Long> ids = conjuntos.stream().map(c -> c.getId()).filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            conjuntoRepository.subirVersion(ids);
        }
    }

    /**
     * Une un repuesto «Por revisar» (o cualquiera) con otro del mismo dueño (el mismo elemento en el mismo conjunto,
     * o la misma lista): las visitas pasan a apuntar al que queda, con su nombre (así la hoja de vida no muestra dos
     * nombres para lo mismo), y el unido se quita del catálogo.
     */
    public RepuestoEntity unir(Long origenId, Long destinoId) {
        if (origenId == null || origenId.equals(destinoId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elija otro repuesto para unirlo");
        }
        RepuestoEntity origen = repuestoRepository.findById(origenId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repuesto no encontrado: " + origenId));
        RepuestoEntity destino = repuestoRepository.findById(destinoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repuesto no encontrado: " + destinoId));
        if (!mismoDueno(origen, destino)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se unen repuestos del mismo elemento en el mismo conjunto, o de la misma lista");
        }
        ejecucionRepuestoRepository.reasignarRepuesto(origen.getId(), destino.getId(), destino.getNombre());
        // Las visitas pasan a tener la vida útil del que queda: su próximo cambio se recalcula
        // (el «Otro» no tenía vida útil y quedaba «Sin fecha» aunque el destino sí la tiene).
        recalcularProximos(destino);
        origen.setStatus(false);
        origen.setProvisional(false);
        repuestoRepository.save(origen);
        if (!destino.getStatus() || destino.getProvisional()) {
            destino.setStatus(true);
            destino.setProvisional(false);
            repuestoRepository.save(destino);
        }
        return destino;
    }

    /**
     * Deja revisado un repuesto escrito con «Otro», con el nombre corregido si viene. 409 si otro del mismo dueño ya
     * se llama así: son el mismo y hay que unirlos.
     */
    public RepuestoEntity confirmar(Long id, String nombreCorregido) {
        return confirmar(id, nombreCorregido, null);
    }

    /**
     * Confirma un «Por revisar»; con {@code vida} (QA 2026-12-21) le pone esa vida útil (NINGUNA = no avisa cambios) y
     * recalcula el próximo cambio de las visitas que lo usaron. Null = la vida útil queda como estaba.
     */
    public RepuestoEntity confirmar(Long id, String nombreCorregido, Vida vida) {
        if (vida != null && vida.meses() != null && vida.horas() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La vida útil va en meses o en horas, no en los dos");
        }
        RepuestoEntity r = repuestoRepository.findById(id).filter(RepuestoEntity::getStatus)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repuesto no encontrado: " + id));
        if (nombreCorregido != null && !nombreCorregido.isBlank()) {
            String limpio = nombre(nombreCorregido);
            String clave = ClaveNombre.sinSeparadores(limpio);
            delMismoDueno(r).stream()
                    .filter(x -> !x.getId().equals(id) && ClaveNombre.sinSeparadores(x.getNombre()).equals(clave))
                    .findFirst()
                    .ifPresent(x -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un repuesto «" + x.getNombre()
                                + "». Si son el mismo, únelos.");
                    });
            r.setNombre(limpio);
        }
        r.setProvisional(false);
        if (vida != null) {
            r.setVidaUtilMeses(vida.meses());
            r.setVidaUtilHoras(vida.horas());
        }
        RepuestoEntity guardado = repuestoRepository.save(r);
        if (vida != null) {
            recalcularProximos(guardado);
        }
        return guardado;
    }

    /** Los del mismo elemento o de la misma lista (él incluido; también los quitados). */
    List<RepuestoEntity> delMismoDueno(RepuestoEntity r) {
        return r.getLista() != null ? repuestoRepository.findByLista_IdOrderByOrdenAscIdAsc(r.getLista().getId())
                : repuestoRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(r.getConjuntoElemento().getId());
    }

    private static boolean mismoDueno(RepuestoEntity a, RepuestoEntity b) {
        if (a.getLista() != null || b.getLista() != null) {
            return a.getLista() != null && b.getLista() != null && a.getLista().getId().equals(b.getLista().getId());
        }
        return a.getConjuntoElemento().getId().equals(b.getConjuntoElemento().getId());
    }

    /** Próximo cambio por fecha: la fecha de la visita más la vida útil en meses; null si no tiene. */
    public static LocalDate proximoCambioFecha(RepuestoEntity r, LocalDate fechaVisita) {
        return r == null || r.getVidaUtilMeses() == null ? null : fechaVisita.plusMonths(r.getVidaUtilMeses());
    }

    public static LocalDate proximoCambioFecha(Vida vida, LocalDate fechaVisita) {
        return vida.meses() == null ? null : fechaVisita.plusMonths(vida.meses());
    }

    public static Integer proximoCambioHoras(Vida vida, Integer horasLeidas) {
        return vida.horas() == null || horasLeidas == null ? null : horasLeidas + vida.horas();
    }

    /** Próximo cambio por horas: la lectura de la visita más la vida útil en horas; null si falta alguna. */
    public static Integer proximoCambioHoras(RepuestoEntity r, Integer horasLeidas) {
        return r == null || r.getVidaUtilHoras() == null || horasLeidas == null ? null : horasLeidas + r.getVidaUtilHoras();
    }

    static void validarVida(Integer meses, Integer horas) {
        if (meses != null && meses <= 0 || horas != null && horas <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La vida útil debe ser mayor que cero");
        }
        if (meses != null && horas != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La vida útil va en meses o en horas, no en las dos");
        }
    }

    static String nombre(String texto) {
        String limpio = SubstationCatalogAdminService.normalizarNombre(texto);
        return limpio.length() > LARGO_NOMBRE ? limpio.substring(0, LARGO_NOMBRE) : limpio;
    }

    static String unidad(String texto) {
        if (texto == null || texto.isBlank()) {
            return RepuestoEntity.UNIDAD_POR_DEFECTO;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.forLanguageTag("es"));
        return limpio.length() > LARGO_UNIDAD ? limpio.substring(0, LARGO_UNIDAD) : limpio;
    }
}
