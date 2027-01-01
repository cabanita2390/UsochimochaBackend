package com.app.usochicamochabackend.web;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** H-16: un error no previsto no le muestra al cliente el mensaje interno. */
class ErrorInesperadoTest {

    @Test
    void elDetalleInternoNoSaleEnLaRespuesta() {
        ResponseEntity<String> r = new GlobalExceptionHandler()
                .handleGeneralException(new IllegalStateException("password=secreta en jdbc:postgresql://interno"));

        assertThat(r.getStatusCode().value()).isEqualTo(500);
        assertThat(r.getBody())
                .startsWith(GlobalExceptionHandler.MENSAJE_ERROR_INESPERADO)
                .containsPattern("código [0-9a-f]{8}")
                .doesNotContain("secreta")
                .doesNotContain("jdbc");
    }
}
