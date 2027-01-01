package com.app.usochicamochabackend.order.application.port;

import com.app.usochicamochabackend.order.application.dto.PendienteOrdenResponse;

import java.util.List;

public interface GetPendientesOrdenUseCase {

    /** Lo que está mal en todo el sistema y todavía no tiene orden de trabajo. */
    List<PendienteOrdenResponse> pendientes();
}
