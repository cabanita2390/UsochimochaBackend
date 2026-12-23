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
     * tipos de equipo (V74), cada una con su tipoEquipoId: el celular nuevo muestra a cada equipo las propias más las
     * de su tipo ({@link #paraEquipo}).
     */
    public Map<Long, List<ElementoDeConjuntoResponse>> elementosPorConjunto(Collection<Long> conjuntoIds, boolean conTipos) {
        if (conjuntoIds.isEmpty()) {
            return Map.of();
        }
        List<ConjuntoElementoEntity> vigentes = conjuntoElementoRepository.findByConjunto_IdInOrderByOrdenAscIdAsc(conjuntoIds)
                .stream()
                .filter(ce -> ce.getStatus() && ce.getElemento().getStatus())
                .filter(ce -> conTipos || ce.esPropio())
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
     * Lo que se le pregunta a un equipo en ese conjunto (V74): los elementos propios del conjunto más los componentes
     * de su tipo, sin los que el equipo no tiene; si un elemento está en los dos, vale el del tipo. Sin equipo, o
     * equipo sin tipo, los propios (lo de siempre).
     */
    public List<ElementoDeConjuntoResponse> paraEquipo(Long conjuntoId, EquipoEntity equipo) {
        return paraEquipo(elementosPorConjunto(List.of(conjuntoId), true).getOrDefault(conjuntoId, List.of()), equipo);
    }

    /** {@link #paraEquipo(Long, EquipoEntity)} sobre los elementos ya leídos de un conjunto (con los de los tipos). */
    public static List<ElementoDeConjuntoResponse> paraEquipo(List<ElementoDeConjuntoResponse> delConjunto, EquipoEntity equipo) {
        Long tipoId = equipo != null && equipo.getTipoEquipo() != null ? equipo.getTipoEquipo().getId() : null;
        java.util.Set<Long> quitados = equipo != null ? equipo.getComponentesQuitados() : java.util.Set.of();
        java.util.Set<Long> delTipo = delConjunto.stream()
                .filter(e -> tipoId != null && tipoId.equals(e.tipoEquipoId()) && !quitados.contains(e.tipoComponenteId()))
                .map(ElementoDeConjuntoResponse::id)
                .collect(java.util.stream.Collectors.toSet());
        return delConjunto.stream()
                .filter(e -> e.tipoEquipoId() == null
                        ? !delTipo.contains(e.id())
                        : tipoId != null && tipoId.equals(e.tipoEquipoId()) && !quitados.contains(e.tipoComponenteId()))
                .toList();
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
