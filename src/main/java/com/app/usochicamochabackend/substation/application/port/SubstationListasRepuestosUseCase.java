package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosRequest;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosResponse;

import java.util.List;

/** Listas de repuestos compartidas por varios elementos (V61, D19). */
public interface SubstationListasRepuestosUseCase {

    List<ListaRepuestosResponse> listar(String disciplina, boolean incluirInactivas);

    ListaRepuestosResponse crear(ListaRepuestosRequest request, UserPrincipal usuario);

    ListaRepuestosResponse actualizar(Long id, ListaRepuestosRequest request, UserPrincipal usuario);

    ListaRepuestosResponse cambiarEstado(Long id, boolean activa, UserPrincipal usuario);
}
