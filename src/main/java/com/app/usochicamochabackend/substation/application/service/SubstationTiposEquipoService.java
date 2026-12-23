package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.RepuestoDesdeTipoRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoPreventivoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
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

    private final TipoEquipoRepository tipoEquipoRepository;
    private final RepuestoRepository repuestoRepository;
    private final EquipoRepository equipoRepository;
    private final SaveActionUseCase saveActionUseCase;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoRepuestos catalogoRepuestos;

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
        TipoEquipoEntity tipo = tipoEquipoRepository.save(TipoEquipoEntity.builder().nombre(nombre).build());
        aplicarListas(tipo, request);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el tipo de equipo «" + nombre + "»");
        return respuesta(tipoEquipoRepository.saveAndFlush(tipo));
    }

    @Override
    @Transactional
    public TipoEquipoResponse actualizar(Long id, TipoEquipoRequest request, UserPrincipal usuario) {
        TipoEquipoEntity tipo = buscar(id);
        String nombre = nombre(request.nombre());
        if (tipo.getStatus()) {
            validarLibre(nombre, id);
        }
        tipo.setNombre(nombre);
        aplicarListas(tipo, request);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el tipo de equipo «" + nombre + "»");
        return respuesta(tipoEquipoRepository.saveAndFlush(tipo));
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
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha quitado")
                + " el tipo de equipo «" + tipo.getNombre() + "»");
        return respuesta(tipoEquipoRepository.saveAndFlush(tipo));
    }

    /** Deja exactamente esas filas, en ese orden; las que no vienen se quitan sin borrarlas. null = no se cambian. */
    private void aplicarListas(TipoEquipoEntity tipo, TipoEquipoRequest request) {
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
                if (fila.getId() != null) {
                    quedan.add(fila.getId());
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
    }

    private TipoEquipoResponse respuesta(TipoEquipoEntity t) {
        return new TipoEquipoResponse(t.getId(), t.getNombre(), t.getStatus(),
                t.getComponentes().stream().filter(TipoEquipoComponenteEntity::getStatus)
                        .map(c -> new TipoEquipoResponse.Componente(c.getId(), c.getCodigo(), c.getDescripcion(), c.getCantidad()))
                        .toList(),
                t.getPreventivo().stream().filter(TipoEquipoPreventivoEntity::getStatus)
                        .map(p -> new TipoEquipoResponse.Preventivo(p.getId(), p.getActividad(), periodicidad(p), p.getMateriales(),
                                p.getRepuesto() != null ? p.getRepuesto().getId() : null,
                                p.getRepuesto() != null ? p.getRepuesto().getNombre() : null))
                        .toList(),
                t.getId() == null ? 0 : equipoRepository.countByTipoEquipo_IdAndStatusTrue(t.getId()));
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

    private static String obligatorio(String texto, String que) {
        String limpio = texto(texto);
        if (limpio == null) {
            throw error(que + " es obligatoria");
        }
        return limpio;
    }

    private static String texto(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim().replaceAll("\\s+", " ");
    }

    private static ResponseStatusException error(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    @Override
    @Transactional
    public RepuestoResponse crearRepuesto(Long tipoId, RepuestoDesdeTipoRequest request, UserPrincipal usuario) {
        TipoEquipoEntity tipo = buscar(tipoId);
        ConjuntoElementoEntity ce = conjuntoElementoRepository
                .findByConjunto_IdAndElemento_Id(request.conjuntoId(), request.elementoId())
                .filter(x -> x.getStatus() && x.getConjunto().getStatus())
                .orElseThrow(() -> new ResourceNotFoundException("Ese elemento no está en el conjunto " + request.conjuntoId()));
        if (!Boolean.TRUE.equals(ce.getConjunto().getDisciplina().getUsaRepuestos())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La disciplina de «" + ce.getConjunto().getNombre()
                    + "» no registra repuestos");
        }
        var r = catalogoRepuestos.agregarUno(ce, request.nombre(), request.unidad(), request.vidaUtilMeses(),
                request.vidaUtilHoras());
        saveActionUseCase.save("El usuario " + usuario.username() + " agregó el repuesto «" + r.getNombre() + "» a «"
                + ce.getElemento().getNombre() + "» (" + ce.getConjunto().getNombre() + ") desde el tipo de equipo «"
                + tipo.getNombre() + "»");
        return RepuestoResponse.fromEntity(r);
    }

    private TipoEquipoEntity buscar(Long id) {
        return tipoEquipoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de equipo no encontrado: " + id));
    }
}
