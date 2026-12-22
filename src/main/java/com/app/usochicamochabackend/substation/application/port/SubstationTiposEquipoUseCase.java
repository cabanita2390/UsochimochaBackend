package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.RepuestoDesdeTipoRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Clases de máquina (V61): componentes y preventivo de la ficha F18. */
public interface SubstationTiposEquipoUseCase {

    List<TipoEquipoResponse> listar(boolean incluirInactivos);

    /** Los tipos pedidos, por id (la ficha F18 de una estación los lee de una vez). */
    Map<Long, TipoEquipoResponse> porIds(Collection<Long> ids);

    TipoEquipoResponse crear(TipoEquipoRequest request, UserPrincipal usuario);

    TipoEquipoResponse actualizar(Long id, TipoEquipoRequest request, UserPrincipal usuario);

    TipoEquipoResponse cambiarEstado(Long id, boolean activo, UserPrincipal usuario);

    /**
     * Un componente del tipo pasa a ser repuesto de un elemento del conjunto (o de su lista compartida), para que
     * salga en el paso «Repuestos» del móvil. 409 si ya es repuesto de ese elemento.
     */
    RepuestoResponse crearRepuesto(Long tipoId, RepuestoDesdeTipoRequest request, UserPrincipal usuario);
}
