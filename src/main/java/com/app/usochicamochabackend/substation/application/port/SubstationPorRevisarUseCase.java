package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.PorRevisarResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;

public interface SubstationPorRevisarUseCase {

    /** Lo que falta revisar; {@code disciplina} null = todas. */
    PorRevisarResponse listar(String disciplina);

    /** El administrador ya leyó el crítico escrito de esa visita. */
    void marcarCriticoVisto(Long ejecucionId, UserPrincipal usuario);

    /** El repuesto escrito con «Otro» queda como está, o con {@code nombre} si se corrige (null = igual). */
    RepuestoResponse confirmarRepuesto(Long repuestoId, com.app.usochicamochabackend.substation.application.dto.ConfirmarRepuestoRequest request,
            UserPrincipal usuario);

    /** El elemento escrito con «Otro» queda en su conjunto. */
    void confirmarElemento(Long conjuntoElementoId, UserPrincipal usuario);
}
