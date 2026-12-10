package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoRequest;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoResponse;

import java.util.List;

/** Lista de motivos de «¿Por qué no se hizo a tiempo?» (V60): el móvil la lee, el administrador la edita. */
public interface SubstationMotivoRetrasoUseCase {

    List<MotivoRetrasoResponse> listar(boolean incluirInactivos);

    MotivoRetrasoResponse crear(MotivoRetrasoRequest request, UserPrincipal usuario);

    MotivoRetrasoResponse actualizar(Long id, MotivoRetrasoRequest request, UserPrincipal usuario);

    MotivoRetrasoResponse cambiarEstado(Long id, boolean activo, UserPrincipal usuario);
}
