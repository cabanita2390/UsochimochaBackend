package com.app.usochicamochabackend.upload.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Auditoría H-20/H-21: nada fuera de uploads/ y caché solo privada. */
class FileServeControllerTest {

    private final FileServeController controller = new FileServeController();

    @Test
    void unaRutaConPuntosNoSaleDeUploads() {
        // uploads/../pom.xml existe (es el pom del proyecto): sin la comprobación se serviría.
        assertThat(controller.serveFile("..", ".", "pom.xml").getStatusCode().value()).isEqualTo(404);
        assertThat(controller.serveFile("..", "..", "pom.xml").getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void unArchivoQueNoExisteResponde404() {
        assertThat(controller.serveFile("evidencias", "2026", "no-existe.jpg").getStatusCode().value()).isEqualTo(404);
    }
}
