package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Clases de máquina (V61): componentes y preventivo de la ficha F18; desde V74, la plantilla de sus equipos. */
public interface SubstationTiposEquipoUseCase {

    List<TipoEquipoResponse> listar(boolean incluirInactivos);

    /** Los tipos pedidos, por id (la ficha F18 de una estación los lee de una vez). */
    Map<Long, TipoEquipoResponse> porIds(Collection<Long> ids);

    TipoEquipoResponse crear(TipoEquipoRequest request, UserPrincipal usuario);

    TipoEquipoResponse actualizar(Long id, TipoEquipoRequest request, UserPrincipal usuario);

    TipoEquipoResponse cambiarEstado(Long id, boolean activo, UserPrincipal usuario);

    /** Un tipo nuevo igual a ese (componentes, repuestos, medidas, preventivo y rol), sin equipos. */
    TipoEquipoResponse duplicar(Long id, UserPrincipal usuario);


    /** Asistente «Pasar a tipo» (V74): tipo nuevo con los elementos de esos conjuntos, puesto a sus equipos. */
    com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse pasarATipo(
            com.app.usochicamochabackend.substation.application.dto.PasarATipoRequest request, UserPrincipal usuario);
}
