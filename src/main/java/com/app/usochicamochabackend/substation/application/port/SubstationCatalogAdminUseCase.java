package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.substation.application.dto.DisciplinaRequest;
import com.app.usochicamochabackend.substation.application.dto.DisciplinaResponse;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.ActividadRequest;
import com.app.usochicamochabackend.substation.application.dto.ActividadResponse;
import com.app.usochicamochabackend.substation.application.dto.EstacionRequest;
import com.app.usochicamochabackend.substation.application.dto.EstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;

import java.util.List;

/**
 * Catálogo de estaciones, actividades, conjuntos y elementos: lectura (móvil y web) y administración
 * (solo ADMIN, ver SecurityConfig).
 */
public interface SubstationCatalogAdminUseCase {

    // ----- Disciplinas -----

    /** Disciplinas con sus características, en su orden. Las leen la web y el móvil. */
    List<DisciplinaResponse> listarDisciplinas();

    /**
     * Cambia «cómo se registra» la disciplina (campos null = no cambian). 400 si la combinación no
     * tiene sentido (equipos sin conjuntos, repuestos sin equipos, crítico o estado sin elementos);
     * 409 si quitaría conjuntos o equipos que siguen activos.
     */
    DisciplinaResponse actualizarDisciplina(String codigo, DisciplinaRequest request,
            UserPrincipal usuario);

    // ----- Estaciones -----

    /** Sin inactivas es lo que ve el móvil; con inactivas, la pantalla Configuración de la web. */
    List<EstacionResponse> listarEstaciones(boolean incluirInactivas);

    EstacionResponse crearEstacion(EstacionRequest request, UserPrincipal usuario);

    EstacionResponse actualizarEstacion(Long id, EstacionRequest request, UserPrincipal usuario);

    /** Soft-delete: no toca citas ni ejecuciones de la estación. */
    EstacionResponse cambiarEstadoEstacion(Long id, boolean activa, UserPrincipal usuario);

    // ----- Actividades -----

    /**
     * Sin inactivas: solo activas y habilitadas para captura móvil (lo que ve el móvil).
     * Con inactivas: todas, para Configuración. {@code disciplina} null = todas las disciplinas.
     */
    List<ActividadResponse> listarActividades(String disciplina, boolean incluirInactivas);

    ActividadResponse crearActividad(ActividadRequest request, UserPrincipal usuario);

    ActividadResponse actualizarActividad(Long id, ActividadRequest request, UserPrincipal usuario);

    /** Soft-delete: el móvil deja de verla en su próxima sincronización de catálogos. */
    ActividadResponse cambiarEstadoActividad(Long id, boolean activa, UserPrincipal usuario);

    // ----- Conjuntos y elementos (Eléctrico) -----

    /**
     * Sin inactivas: solo activos (lo que ve el móvil). Con inactivas: todos, para Configuración.
     * {@code disciplina} null = todas las disciplinas.
     */
    List<ItemCatalogoResponse> listarConjuntos(String disciplina, boolean incluirInactivas);

    /**
     * Con {@code conTipos}, también los elementos que vienen de los tipos de equipo (V74); con {@code conPiezas}, las piezas
     * de un solo equipo (V78). Cada celular pide lo que conoce.
     */
    List<ItemCatalogoResponse> listarConjuntos(String disciplina, boolean incluirInactivas, boolean conTipos, boolean conPiezas);

    ItemCatalogoResponse crearConjunto(ItemCatalogoRequest request, UserPrincipal usuario);

    ItemCatalogoResponse actualizarConjunto(Long id, ItemCatalogoRequest request, UserPrincipal usuario);

    /** Soft-delete: las visitas que ya lo marcaron lo conservan. */
    ItemCatalogoResponse cambiarEstadoConjunto(Long id, boolean activa, UserPrincipal usuario);

    /**
     * Lo que tiene adentro el conjunto, en orden. Reemplaza la lista: lo que no venga se quita del
     * conjunto (sin borrarlo). Un nombre nuevo se reutiliza si ya existe escrito igual.
     */
    ItemCatalogoResponse guardarElementosConjunto(Long id,
            com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest request, UserPrincipal usuario);

    List<ItemCatalogoResponse> listarElementos(String disciplina, boolean incluirInactivas);

    ItemCatalogoResponse crearElemento(ItemCatalogoRequest request, UserPrincipal usuario);

    ItemCatalogoResponse actualizarElemento(Long id, ItemCatalogoRequest request, UserPrincipal usuario);

    /** Soft-delete: las visitas que ya lo marcaron lo conservan. */
    ItemCatalogoResponse cambiarEstadoElemento(Long id, boolean activa, UserPrincipal usuario);
}
