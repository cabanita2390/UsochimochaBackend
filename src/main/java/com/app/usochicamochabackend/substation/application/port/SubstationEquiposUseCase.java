package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaResponse;

import java.util.List;

/**
 * Equipos de cada instalación y repuestos «Por revisar» (hoja de vida, V55). Leer los equipos de una
 * disciplina lo usa el móvil; lo demás es Configuración (solo ADMIN, ver SecurityConfig).
 */
public interface SubstationEquiposUseCase {

    /** Equipos activos que ve una disciplina, con su última lectura de horas (caché del móvil). */
    List<EquipoResponse> equiposDeDisciplina(String disciplina);

    /** Configuración › Equipos: todos (también los dados de baja), opcionalmente de una estación. */
    List<EquipoResponse> equiposParaConfiguracion(Long estacionId);

    EquipoResponse crearEquipo(EquipoRequest request, UserPrincipal usuario);

    EquipoResponse actualizarEquipo(Long id, EquipoRequest request, UserPrincipal usuario);

    /** Dar de baja o reactivar (nunca se borra: las visitas lo siguen mostrando). */
    EquipoResponse cambiarEstadoEquipo(Long id, boolean activo, UserPrincipal usuario);

    /** Une un repuesto (normalmente «Por revisar») con otro del mismo elemento. */
    RepuestoResponse unirRepuesto(Long origenId, Long destinoId, UserPrincipal usuario);

    /** Subsistemas (líneas de bombeo, D12) de una estación, también los quitados. */
    List<SubsistemaResponse> subsistemas(Long estacionId);

    SubsistemaResponse crearSubsistema(SubsistemaRequest request, UserPrincipal usuario);

    SubsistemaResponse actualizarSubsistema(Long id, SubsistemaRequest request, UserPrincipal usuario);

    /** Quitar o reactivar (nunca se borra). Quitar uno con equipos activos es un 409: primero se mueven. */
    SubsistemaResponse cambiarEstadoSubsistema(Long id, boolean activo, UserPrincipal usuario);
}
