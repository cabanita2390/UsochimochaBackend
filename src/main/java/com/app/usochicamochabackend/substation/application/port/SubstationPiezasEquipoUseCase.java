package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** «+ Pieza solo de este equipo» (V78): lo que una máquina tiene y las demás de su tipo no. */
public interface SubstationPiezasEquipoUseCase {

    List<TipoEquipoResponse.Componente> deEquipo(Long equipoId);

    /** Las piezas propias de cada uno de esos equipos (la ficha F18 de una estación las lee de una vez). */
    Map<Long, List<TipoEquipoResponse.Componente>> porEquipos(Collection<Long> equipoIds);

    TipoEquipoResponse.Componente crear(Long equipoId, TipoEquipoRequest.Componente request, UserPrincipal usuario);

    TipoEquipoResponse.Componente actualizar(Long equipoId, Long piezaId, TipoEquipoRequest.Componente request, UserPrincipal usuario);

    void quitar(Long equipoId, Long piezaId, UserPrincipal usuario);
}
