package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.service.FormatoMedidas.Valor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FormatoMedidasTest {

    @Test
    void sinGrupoVanSeguidasConSuUnidadYSiNoLegibles() {
        assertEquals("Pata coja Sí; Desalineación horizontal 0.12 mm; Anillos 4",
                FormatoMedidas.texto(List.of(
                        new Valor(null, "Pata coja", null, "SI"),
                        new Valor(null, "Desalineación horizontal", "mm", "0.12"),
                        new Valor(null, "Anillos", null, "4"))));
        assertEquals("Prensa estopa instalado No", FormatoMedidas.texto(List.of(new Valor(null, "Prensa estopa instalado", null, "NO"))));
    }

    @Test
    void conGrupoCadaGrupoLlevaSuTituloEnElOrdenDeSuPrimeraMedida() {
        assertEquals("Antes de alinear: Horizontal 0.42 mm; Vertical 0.10 mm · Después de alinear: Horizontal 0.03 mm · Pata coja No",
                FormatoMedidas.texto(List.of(
                        new Valor("Antes de alinear", "Horizontal", "mm", "0.42"),
                        new Valor("Antes de alinear", "Vertical", "mm", "0.10"),
                        new Valor("Después de alinear", "Horizontal", "mm", "0.03"),
                        new Valor(null, "Pata coja", null, "NO"))));
    }

    @Test
    void sinMedidasNoHayTexto() {
        assertNull(FormatoMedidas.texto(List.of()));
        assertNull(FormatoMedidas.texto(null));
        assertNull(FormatoMedidas.deGuardadas(null));
    }
}
