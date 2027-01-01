package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoResponse;
import com.app.usochicamochabackend.substation.application.dto.MedidaValorResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** La alineación se guarda en el motor y en la bomba, pero en el Excel es una sola medición. */
class MedidasDelParExcelTest {

    private static ElementoMarcadoResponse marca(long equipo, String nombre, Long linea, boolean par) {
        MedidaValorResponse medida = mock(MedidaValorResponse.class);
        when(medida.nombre()).thenReturn("Pata coja");
        when(medida.valor()).thenReturn("No");
        return new ElementoMarcadoResponse(9L, "Alineación láser", 60L, "Par", null, equipo, nombre, false, null, false,
                List.of(medida), null, true, linea, par);
    }

    @Test
    void loMedidoEnElParSaleUnaVezPorLinea() {
        EjecucionResponse e = mock(EjecucionResponse.class);
        List<ElementoMarcadoResponse> marcas = List.of(marca(1, "Motor 1", 1L, true), marca(2, "Bomba 1", 1L, true),
                marca(3, "Motor 2", 2L, true));
        when(e.elementos()).thenReturn(marcas);
        String[] partes = ExportacionEstacionesService.medidas(e).split(" \\| ");
        assertEquals(2, partes.length);
        assertTrue(partes[0].startsWith("Par › Motor 1 y Bomba 1 › Alineación láser: "), partes[0]);
        assertTrue(partes[1].startsWith("Par › Motor 2 › Alineación láser: "), partes[1]);
    }

    @Test
    void fueraDeUnParCadaEquipoVaAparte() {
        EjecucionResponse e = mock(EjecucionResponse.class);
        List<ElementoMarcadoResponse> marcas = List.of(marca(1, "Motor 1", null, false), marca(2, "Motor 2", null, false));
        when(e.elementos()).thenReturn(marcas);
        assertEquals(2, ExportacionEstacionesService.medidas(e).split(" \\| ").length);
    }
}
