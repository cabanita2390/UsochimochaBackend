package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.PorRevisarResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationPorRevisarUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * «Por revisar» (V61): elementos y repuestos provisionales (escritos con «Otro» en el celular) y críticos escritos sin
 * ver. Los provisionales salen de la lista cuando el administrador guarda el elemento, el repuesto o la lista en
 * Configuración (o los une a uno que ya existía); este servicio solo los reúne.
 */
@Service
@RequiredArgsConstructor
public class SubstationPorRevisarService implements SubstationPorRevisarUseCase {

    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final RepuestoRepository repuestoRepository;
    private final EjecucionRepository ejecucionRepository;
    private final EjecucionElementoRepository ejecucionElementoRepository;
    private final EjecucionRepuestoRepository ejecucionRepuestoRepository;
    private final CatalogoRepuestos catalogoRepuestos;
    private final ElementoRepository elementoRepository;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public PorRevisarResponse listar(String disciplina) {
        String codigo = disciplina == null || disciplina.isBlank() ? null : disciplina.trim();
        return new PorRevisarResponse(
                // QA 2026-12-17: quién y cuándo salen de la primera visita que lo usó (antes la columna quedaba en «—»).
                conjuntoElementoRepository.provisionales(codigo).stream()
                        .map(ce -> PorRevisarResponse.Elemento.de(ce, ejecucionElementoRepository
                                .findFirstByConjunto_IdAndElemento_IdOrderByIdAsc(ce.getConjunto().getId(), ce.getElemento().getId())
                                .map(EjecucionElementoEntity::getEjecucion).orElse(null)))
                        .toList(),
                repuestoRepository.provisionales(codigo).stream()
                        .map(r -> PorRevisarResponse.Repuesto.de(r, ejecucionRepuestoRepository.findFirstByRepuesto_IdOrderByIdAsc(r.getId())
                                .map(EjecucionRepuestoEntity::getEjecucion).orElse(null),
                                catalogoRepuestos.delMismoDueno(r).stream()
                                        .filter(x -> x.getStatus() && !x.getProvisional())
                                        .map(x -> new PorRevisarResponse.Opcion(x.getId(), x.getNombre())).toList()))
                        .toList(),
                ejecucionRepository.criticosOtroSinVer(codigo).stream().map(PorRevisarResponse.Critico::de).toList());
    }

    @Override
    @Transactional
    public void marcarCriticoVisto(Long ejecucionId, UserPrincipal usuario) {
        EjecucionEntity ejecucion = ejecucionRepository.findById(ejecucionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ejecución no encontrada: " + ejecucionId));
        if (ejecucion.getCriticoOtro() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esa visita no tiene un crítico escrito");
        }
        if (Boolean.TRUE.equals(ejecucion.getCriticoOtroVisto())) {
            return;
        }
        ejecucion.setCriticoOtroVisto(true);
        ejecucionRepository.save(ejecucion);
        saveActionUseCase.save("El usuario " + usuario.username() + " revisó el crítico escrito «"
                + ejecucion.getCriticoOtro() + "» de la visita " + ejecucionId);
    }

    @Override
    @Transactional
    public RepuestoResponse confirmarRepuesto(Long repuestoId,
            com.app.usochicamochabackend.substation.application.dto.ConfirmarRepuestoRequest request, UserPrincipal usuario) {
        RepuestoEntity confirmado = catalogoRepuestos.confirmar(repuestoId, request.nombre(),
                Boolean.TRUE.equals(request.cambiarVidaUtil())
                        ? new CatalogoRepuestos.Vida(request.vidaUtilMeses(), request.vidaUtilHoras()) : null);
        saveActionUseCase.save("El usuario " + usuario.username() + " confirmó el repuesto «" + confirmado.getNombre() + "»");
        return RepuestoResponse.fromEntity(confirmado);
    }

    @Override
    @Transactional
    public void confirmarElemento(Long conjuntoElementoId, UserPrincipal usuario) {
        ConjuntoElementoEntity ce = conjuntoElementoRepository.findById(conjuntoElementoId)
                .filter(ConjuntoElementoEntity::getStatus)
                .orElseThrow(() -> new ResourceNotFoundException("Elemento no encontrado en el conjunto: " + conjuntoElementoId));
        ElementoEntity elemento = ce.getElemento();
        if (elemento.getProvisional()) {
            elemento.setProvisional(false);
            elementoRepository.save(elemento);
        }
        ce.setProvisional(false);
        conjuntoElementoRepository.save(ce);
        saveActionUseCase.save("El usuario " + usuario.username() + " confirmó el elemento «" + elemento.getNombre()
                + "» en «" + ce.getConjunto().getNombre() + "»");
    }
}
