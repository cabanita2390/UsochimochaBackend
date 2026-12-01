package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository;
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
    private final LecturaHorasRepository lecturaHorasRepository;

    /** Cada cuánto se cambia: en meses o en horas (nunca las dos); las dos null = sin fecha. */
    public record Vida(Integer meses, Integer horas) {
        public static final Vida NINGUNA = new Vida(null, null);
    }

    /**
     * Vida útil de lo que se cambió en una visita: la del repuesto del catálogo, o la del elemento en su
     * conjunto si fue «Se cambió completo» (V58).
     */
    public Vida vidaDe(EjecucionRepuestoEntity r) {
        if (r.getRepuesto() != null) {
            return new Vida(r.getRepuesto().getVidaUtilMeses(), r.getRepuesto().getVidaUtilHoras());
        }
        if (Boolean.TRUE.equals(r.getElementoCompleto()) && r.getConjunto() != null && r.getElemento() != null) {
            return conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(r.getConjunto().getId(), r.getElemento().getId())
                    .map(ce -> new Vida(ce.getVidaUtilMeses(), ce.getVidaUtilHoras()))
                    .orElse(Vida.NINGUNA);
        }
        return Vida.NINGUNA;
    }

    /**
     * Guarda la vida útil de «Se cambió completo» de un elemento en su conjunto. Si cambió, recalcula el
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
        List<EjecucionRepuestoEntity> completos = ejecucionRepuestoRepository
                .completosDe(ce.getConjunto().getId(), ce.getElemento().getId());
        for (EjecucionRepuestoEntity r : completos) {
            r.setProximoCambioFecha(proximoCambioFecha(vida, r.getEjecucion().getFecha()));
            r.setProximoCambioHoras(proximoCambioHoras(vida, horasDeLaVisita(r)));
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
            r.setProximoCambioHoras(proximoCambioHoras(vida, horasDeLaVisita(r)));
        }
        ejecucionRepuestoRepository.saveAll(usos);
    }

    /** Horas del equipo en esa visita: la lectura de la visita o, si no tiene, la última hasta ese día. */
    private Integer horasDeLaVisita(EjecucionRepuestoEntity r) {
        if (r.getEquipo() == null) {
            return null;
        }
        Long equipoId = r.getEquipo().getId();
        return r.getEjecucion().getLecturasHoras().stream()
                .filter(l -> l.getEquipo().getId().equals(equipoId))
                .map(LecturaHorasEntity::getHoras)
                .findFirst()
                .orElseGet(() -> lecturaHorasRepository.ultimaHasta(equipoId, r.getEjecucion().getFecha())
                        .map(LecturaHorasEntity::getHoras).orElse(null));
    }

    /** Repuestos vigentes de cada elemento-en-conjunto, en su orden. */
    public Map<Long, List<RepuestoResponse>> vigentesPorConjuntoElemento(Collection<Long> conjuntoElementoIds) {
        if (conjuntoElementoIds.isEmpty()) {
            return Map.of();
        }
        return repuestoRepository.findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(conjuntoElementoIds).stream()
                .filter(RepuestoEntity::getStatus)
                .collect(Collectors.groupingBy(r -> r.getConjuntoElemento().getId(),
                        Collectors.mapping(RepuestoResponse::fromEntity, Collectors.toList())));
    }

    /**
     * Deja en el elemento exactamente esos repuestos, en ese orden (Configuración). Lo que no venga se
     * quita sin borrarlo (las visitas lo siguen mostrando). Elegidos por el administrador: quedan revisados.
     */
    public void guardarRepuestos(ConjuntoElementoEntity ce, List<ConjuntoElementosRequest.RepuestoItem> items) {
        List<RepuestoEntity> actuales = repuestoRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(ce.getId());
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
                                "El repuesto " + item.id() + " no es de «" + ce.getElemento().getNombre() + "»"));
            } else if (item.nombre() != null && !item.nombre().isBlank()) {
                String clave = SubstationCatalogAdminService.claveNombre(nombre(item.nombre()));
                r = actuales.stream()
                        .filter(x -> SubstationCatalogAdminService.claveNombre(x.getNombre()).equals(clave))
                        .findFirst()
                        .orElseGet(() -> RepuestoEntity.builder().conjuntoElemento(ce).build());
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada repuesto necesita id o nombre");
            }
            // El nombre se decide antes de tocar la entidad: si es un repetido de la lista, la entidad ya
            // cargada no debe cambiar (se guardaría al confirmar aunque se salte).
            String nuevo = item.nombre() != null && !item.nombre().isBlank() ? nombre(item.nombre()) : null;
            // Renombrar uno existente con el nombre de otro del mismo elemento: se avisa. Si no, el renombrado
            // se saltaría como repetido y quedaría quitado sin que nadie lo note.
            if (item.id() != null && nuevo != null) {
                String claveNueva = SubstationCatalogAdminService.claveNombre(nuevo);
                RepuestoEntity propio = r;
                actuales.stream()
                        .filter(x -> !x.getId().equals(propio.getId()) && x.getStatus()
                                && SubstationCatalogAdminService.claveNombre(x.getNombre()).equals(claveNueva))
                        .findFirst()
                        .ifPresent(x -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un repuesto «" + x.getNombre()
                                    + "» en «" + ce.getElemento().getNombre() + "». Si son el mismo, únelos.");
                        });
            }
            String nombreFinal = nuevo != null ? nuevo : r.getNombre();
            if (nombreFinal == null || !vistos.add(SubstationCatalogAdminService.claveNombre(nombreFinal))) {
                continue; // repetido en la lista (por id o por nombre): cuenta una vez
            }
            r.setNombre(nombreFinal);
            r.setUnidad(unidad(item.unidad()));
            r.setVidaUtilMeses(item.vidaUtilMeses());
            r.setVidaUtilHoras(item.vidaUtilHoras());
            r.setOrden(++orden);
            r.setProvisional(false);
            r.setStatus(true);
            RepuestoEntity guardado = repuestoRepository.save(r);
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
     * «Otro» desde el móvil: el repuesto con ese nombre en ese elemento (sin mayúsculas ni tildes) o uno
     * nuevo «Por revisar». Uno quitado antes se reutiliza y vuelve a quedar por revisar.
     */
    public RepuestoEntity porNombre(ConjuntoElementoEntity ce, String texto) {
        String limpio = nombre(texto);
        String clave = SubstationCatalogAdminService.claveNombre(limpio);
        List<RepuestoEntity> actuales = repuestoRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(ce.getId());
        return actuales.stream()
                .filter(x -> SubstationCatalogAdminService.claveNombre(x.getNombre()).equals(clave))
                .findFirst()
                .map(x -> {
                    if (!x.getStatus()) {
                        x.setStatus(true);
                        x.setProvisional(true);
                        return repuestoRepository.save(x);
                    }
                    return x;
                })
                .orElseGet(() -> repuestoRepository.save(RepuestoEntity.builder()
                        .conjuntoElemento(ce)
                        .nombre(limpio)
                        .provisional(true)
                        .orden(actuales.stream().mapToInt(RepuestoEntity::getOrden).max().orElse(0) + 1)
                        .build()));
    }

    /**
     * Une un repuesto «Por revisar» (o cualquiera) con otro del mismo elemento: las visitas pasan a
     * apuntar al que queda, con su nombre (así la hoja de vida no muestra dos nombres para lo mismo),
     * y el unido se quita del catálogo.
     */
    public RepuestoEntity unir(Long origenId, Long destinoId) {
        if (origenId == null || origenId.equals(destinoId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elija otro repuesto para unirlo");
        }
        RepuestoEntity origen = repuestoRepository.findById(origenId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repuesto no encontrado: " + origenId));
        RepuestoEntity destino = repuestoRepository.findById(destinoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repuesto no encontrado: " + destinoId));
        if (!origen.getConjuntoElemento().getId().equals(destino.getConjuntoElemento().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se unen repuestos del mismo elemento en el mismo conjunto");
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
