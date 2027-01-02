package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Lo que tiene adentro cada conjunto (V54) y los nombres de elemento que se reutilizan entre
 * conjuntos. Lo usan Configuración (web) y el registro de visitas ("Otro" desde el móvil).
 */
@Component
@RequiredArgsConstructor
public class CatalogoElementos {

    private final ElementoRepository elementoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CatalogoMedidas catalogoMedidas;

    /**
     * Elementos propios vigentes de cada conjunto (en el conjunto y activos), en su orden, con sus repuestos y medidas.
     * Sin los de los tipos de equipo (V74): es lo que ven Configuración y los celulares anteriores a la plantilla.
     */
    public Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto(Collection<Long> conjuntoIds) {
        return elementosPorConjunto(conjuntoIds, false);
    }

    /**
     * Como {@link #elementosPorConjunto(Collection)}; con {@code conTipos} también las filas de los componentes de los
     * tipos de equipo (V74), cada una con su tipoEquipoId, y las piezas de un solo equipo (V78), con su equipoId: a cada
     * equipo le tocan las propias o las de su tipo, más las suyas ({@link #paraEquipo}).
     */
    public Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto(Collection<Long> conjuntoIds, boolean conTipos) {
        return elementosPorConjunto(conjuntoIds, conTipos, conTipos);
    }

    /**
     * {@code conPiezas} = también las piezas de un solo equipo (V78). Solo se le mandan a quien las pide: un celular
     * anterior las tomaría por elementos del conjunto y se las preguntaría a todos los equipos.
     */
    public Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto(Collection<Long> conjuntoIds, boolean conTipos,
            boolean conPiezas) {
        if (conjuntoIds.isEmpty()) {
            return Map.of();
        }
        List<ConjuntoElementoEntity> vigentes = conjuntoElementoRepository.findByConjunto_IdInOrderByOrdenAscIdAsc(conjuntoIds)
                .stream()
                .filter(ce -> ce.getStatus() && ce.getElemento().getStatus())
                .filter(ce -> ce.getEquipo() != null ? conPiezas : conTipos || ce.esPropio())
                .toList();
        List<Long> ids = vigentes.stream().map(ConjuntoElementoEntity::getId).toList();
        Map<Long, List<RepuestoResponse>> repuestos = catalogoRepuestos.vigentesPorConjuntoElemento(vigentes);
        Map<Long, List<com.app.usochicamochabackend.substation.application.dto.MedidaResponse>> medidas =
                catalogoMedidas.vigentesPorConjuntoElemento(ids);
        return vigentes.stream()
                .collect(Collectors.groupingBy(ce -> ce.getConjunto().getId(),
                        java.util.LinkedHashMap::new,
                        Collectors.mapping(ce -> ElementoDeConjuntoResponse.fromEntity(ce,
                                repuestos.getOrDefault(ce.getId(), List.of()), medidas.getOrDefault(ce.getId(), List.of())),
                                Collectors.toList())));
    }

    public List<ElementoDeConjuntoResponse> elementosDe(Long conjuntoId) {
        return elementosPorConjunto(List.of(conjuntoId)).getOrDefault(conjuntoId, List.of());
    }

    /**
     * Lo que se le pregunta a un equipo en ese conjunto (V74), de una sola fuente para que nada salga repetido:
     * <ul>
     *   <li>Si su tipo tiene componentes en el conjunto, manda el tipo: sus componentes (menos los que el equipo no
     *   tiene) y, del conjunto, solo lo que es de la línea ({@link #propioValePara}).</li>
     *   <li>Sin equipo, sin tipo, o con un tipo sin componentes en ese conjunto: los elementos propios.</li>
     *   <li>Siempre, además, sus piezas propias (V78), sin que eso cambie de dónde sale lo demás. Si el tipo o el
     *   conjunto traen después una con el mismo nombre, queda la del equipo.</li>
     * </ul>
     * El celular calcula lo mismo sin señal (PlantillaCaptura.kt): un cambio aquí va también allá.
     */
    public List<ElementoDeConjuntoResponse> paraEquipo(ConjuntoEntity conjunto, EquipoEntity equipo) {
        return paraEquipo(elementosPorConjunto(List.of(conjunto.getId()), true).getOrDefault(conjunto.getId(), List.of()),
                Boolean.TRUE.equals(conjunto.getEsPar()), equipo);
    }

    /** {@link #paraEquipo(ConjuntoEntity, EquipoEntity)} sobre los elementos ya leídos de un conjunto (con los de los tipos). */
    public static List<ElementoDeConjuntoResponse> paraEquipo(List<ElementoDeConjuntoResponse> delConjunto, boolean esPar,
            EquipoEntity equipo) {
        Long tipoId = tipoDe(equipo);
        java.util.Set<Long> quitados = equipo != null ? equipo.getComponentesQuitados() : java.util.Set.of();
        return delConjunto.stream()
                .filter(e -> e.equipoId() != null ? esSoloDe(e, equipo)
                        : e.tipoEquipoId() == null ? propioValePara(e, delConjunto, esPar, equipo)
                        : e.tipoEquipoId().equals(tipoId) && !quitados.contains(e.tipoComponenteId())
                                && !laTieneSuya(e.nombre(), delConjunto, equipo))
                .toList();
    }

    private static boolean esSoloDe(ElementoDeConjuntoResponse e, EquipoEntity equipo) {
        return equipo != null && e.equipoId() != null && e.equipoId().equals(equipo.getId());
    }

    /** ¿Tiene el equipo una pieza propia (V78) con ese nombre? */
    private static boolean laTieneSuya(String nombre, List<ElementoDeConjuntoResponse> delConjunto, EquipoEntity equipo) {
        return delConjunto.stream().anyMatch(e -> esSoloDe(e, equipo) && claveSinRol(e.nombre()).equals(claveSinRol(nombre)));
    }

    /**
     * Un elemento propio del conjunto se le pregunta a ese equipo:
     * <ul>
     *   <li>en un par, si no es del otro (el sello mecánico de la bomba no es del motor);</li>
     *   <li>si su tipo tiene componentes en el conjunto, solo si es de la línea y no de la máquina: lo de paso propio
     *   (la alineación), la pieza única (el acoplamiento) y, en un par, lo de los dos que el tipo no nombre ya
     *   («Rodamientos» si el tipo trae «Rodamientos del motor»). Cuenta también lo que el equipo no tiene: quitarle
     *   un componente no hace volver el del conjunto.</li>
     * </ul>
     */
    static boolean propioValePara(ElementoDeConjuntoResponse propio, List<ElementoDeConjuntoResponse> delConjunto,
            boolean esPar, EquipoEntity equipo) {
        boolean deLosDos = propio.destino() == null || ConjuntoElementoEntity.DESTINO_AMBOS.equals(propio.destino());
        if (esPar && equipo != null && equipo.esDelPar() && !deLosDos && !propio.destino().equals(equipo.getRolPar())) {
            return false;
        }
        if (laTieneSuya(propio.nombre(), delConjunto, equipo)) {
            return false;
        }
        Long tipoId = tipoDe(equipo);
        List<ElementoDeConjuntoResponse> delTipo = tipoId == null ? List.of()
                : delConjunto.stream().filter(e -> tipoId.equals(e.tipoEquipoId())).toList();
        if (delTipo.isEmpty() || Boolean.TRUE.equals(propio.pasoPropio()) || Boolean.TRUE.equals(propio.piezaUnica())) {
            return true;
        }
        return esPar && deLosDos
                && delTipo.stream().noneMatch(e -> claveSinRol(e.nombre()).equals(claveSinRol(propio.nombre())));
    }

    /**
     * De los equipos de una línea a los que iría un elemento de los dos, los que de verdad lo tienen: «Rodamientos» del
     * conjunto no va al motor cuyo tipo ya trae «Rodamientos del motor», solo a la bomba. Si no quedara ninguno
     * (celular con el catálogo de antes), todos: lo marcado no se pierde.
     */
    List<EquipoEntity> losQueLoLlevan(ConjuntoEntity conjunto, ElementoEntity elemento, List<EquipoEntity> equipos) {
        List<ElementoDeConjuntoResponse> filas = conjuntoElementoRepository
                .findByConjunto_IdOrderByOrdenAscIdAsc(conjunto.getId()).stream()
                .filter(ce -> Boolean.TRUE.equals(ce.getStatus())).map(ElementoDeConjuntoResponse::fromEntity).toList();
        return filas.stream().filter(f -> f.delConjunto() && f.id().equals(elemento.getId())).findFirst()
                .map(f -> equipos.stream()
                        .filter(e -> propioValePara(f, filas, Boolean.TRUE.equals(conjunto.getEsPar()), e)).toList())
                .filter(l -> !l.isEmpty())
                .orElse(equipos);
    }

    /** «Rodamientos del motor» y «Rodamientos de la bomba» son «rodamientos»: el rol lo agrega la plantilla en un par. */
    static String claveSinRol(String nombre) {
        return ClaveNombre.de(nombre).replaceFirst(" (del motor|de la bomba)$", "");
    }

    private static Long tipoDe(EquipoEntity equipo) {
        return equipo != null && equipo.getTipoEquipo() != null ? equipo.getTipoEquipo().getId() : null;
    }

    /**
     * El componente del tipo del equipo, o su pieza propia (V78), que se llama así en ese conjunto (con o sin «del
     * motor»), si lo tiene: lo que un operario escribe en «Otro» y el equipo ya trae no se agrega otra vez al conjunto.
     */
    public java.util.Optional<ElementoEntity> componenteDelTipo(ConjuntoEntity conjunto, EquipoEntity equipo, String texto) {
        Long tipoId = tipoDe(equipo);
        if (conjunto == null || equipo == null) {
            return java.util.Optional.empty();
        }
        String clave = claveSinRol(SubstationCatalogAdminService.normalizarNombre(texto));
        return conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(conjunto.getId()).stream()
                .filter(ce -> Boolean.TRUE.equals(ce.getStatus()) && (ce.esSoloDe(equipo.getId()) || ce.esDelTipo(tipoId)
                        && !equipo.getComponentesQuitados().contains(ce.getTipoComponente().getId())))
                .map(ConjuntoElementoEntity::getElemento)
                .filter(e -> claveSinRol(e.getNombre()).equals(clave))
                .findFirst();
    }

    /**
     * El elemento de la disciplina con ese nombre, comparando sin mayúsculas ni tildes ("fusibles" es
     * "Fusibles"); si no existe se crea con el nombre normalizado. Uno desactivado se reutiliza tal
     * cual: el nombre es el mismo.
     */
    public ElementoEntity elementoPorNombre(DisciplinaEntity disciplina, String nombre, boolean provisional) {
        String limpio = SubstationCatalogAdminService.normalizarNombre(nombre);
        String clave = ClaveNombre.de(limpio);
        return elementoRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()).stream()
                .filter(e -> ClaveNombre.de(e.getNombre()).equals(clave))
                .findFirst()
                .orElseGet(() -> elementoRepository.save(ElementoEntity.builder()
                        .nombre(limpio)
                        .disciplina(disciplina)
                        .provisional(provisional)
                        .build()));
    }

    /**
     * Mete el elemento en el conjunto si no está (o lo vuelve a poner si se había quitado), al final de
     * la lista. Con {@code provisional} queda marcado para que el administrador lo revise.
     */
    public ConjuntoElementoEntity agregarAConjunto(ConjuntoEntity conjunto, ElementoEntity elemento, boolean provisional) {
        var existente = conjuntoElementoRepository.propio(conjunto.getId(), elemento.getId());
        if (existente.isPresent()) {
            ConjuntoElementoEntity ce = existente.get();
            if (!ce.getStatus()) {
                ce.setStatus(true);
                ce.setProvisional(provisional);
                if (provisional) {
                    catalogoRepuestos.subirVersion(java.util.List.of(conjunto));
                }
                return conjuntoElementoRepository.save(ce);
            }
            return ce;
        }
        if (provisional) {
            // Lo trajo un operario: una página de Configuración abierta desde antes ya no lo borra al guardar.
            catalogoRepuestos.subirVersion(java.util.List.of(conjunto));
        }
        int siguiente = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(conjunto.getId()).stream()
                .mapToInt(ConjuntoElementoEntity::getOrden).max().orElse(0) + 1;
        return conjuntoElementoRepository.save(ConjuntoElementoEntity.builder()
                .conjunto(conjunto)
                .elemento(elemento)
                .orden(siguiente)
                .provisional(provisional)
                .build());
    }
}
