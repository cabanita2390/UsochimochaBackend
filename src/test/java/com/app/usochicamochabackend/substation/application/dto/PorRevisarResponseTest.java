package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Prueba del tipo al límite (2026-12-23, D): la disciplina de un «Otro» escrito en la lista de un componente de tipo. */
class PorRevisarResponseTest {

    private final DisciplinaEntity electrico = DisciplinaEntity.builder().id(1L).codigo("ELECTRICO").nombre("Eléctrico").build();
    private final DisciplinaEntity electromecanico = DisciplinaEntity.builder().id(2L).codigo("ELECTROMECANICO").nombre("Electromecánico").build();

    private RepuestoEntity otroDeTipo() {
        TipoEquipoComponenteEntity componente = TipoEquipoComponenteEntity.builder().id(5L).descripcion("Rodamientos")
                .disciplinas(new java.util.HashSet<>(Set.of(electrico, electromecanico))).build();
        ListaRepuestosEntity lista = ListaRepuestosEntity.builder().id(9L).nombre("Motor › Rodamientos").tipoComponente(componente).build();
        return RepuestoEntity.builder().id(30L).nombre("6316 ZZ").lista(lista).provisional(true).build();
    }

    @Test
    void esLaDeLaVisitaQueLoEscribio() {
        EjecucionEntity visita = EjecucionEntity.builder().id(1L).fecha(LocalDate.of(2026, 12, 23)).disciplina(electromecanico).build();
        assertEquals("ELECTROMECANICO", PorRevisarResponse.Repuesto.de(otroDeTipo(), visita, List.of()).disciplina());
    }

    @Test
    void sinVisitaEsLaPrimeraDelComponente() {
        assertEquals("ELECTRICO", PorRevisarResponse.Repuesto.de(otroDeTipo(), null, List.of()).disciplina());
    }
}
