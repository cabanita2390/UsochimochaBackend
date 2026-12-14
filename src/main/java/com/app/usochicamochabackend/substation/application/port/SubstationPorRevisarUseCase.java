package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.PorRevisarResponse;

public interface SubstationPorRevisarUseCase {

    /** Lo que falta revisar; {@code disciplina} null = todas. */
    PorRevisarResponse listar(String disciplina);

    /** El administrador ya leyó el crítico escrito de esa visita. */
    void marcarCriticoVisto(Long ejecucionId, UserPrincipal usuario);
}
