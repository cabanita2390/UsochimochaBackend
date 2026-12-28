package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LecturaTanqueoValidatorTest {

    @Mock private RefuelingRecordsRepository tanqueos;
    @Mock private AssetFuelConfigRepository configs;
    @Mock private FuelUnidades fuelUnidades;

    private LecturaTanqueoValidator validator;

    @BeforeEach
    void setUp() {
        validator = new LecturaTanqueoValidator(tanqueos, configs, fuelUnidades);
        when(fuelUnidades.tiposEnM3()).thenReturn(Set.of(4L));
    }

    private static RefuelingRecordsEntity t(long id, int dia, String lectura) {
        return RefuelingRecordsEntity.builder().id(id).fuelTypeId(1L).horometroKm(new BigDecimal(lectura))
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 12, dia, 8, 0))).status(true).build();
    }

    private void historial(RefuelingRecordsEntity... h) {
        when(tanqueos.findByVehicleIdOrderByFechaRegistroAsc(1)).thenReturn(List.of(h));
        when(tanqueos.findByMachineIdOrderByFechaRegistroAsc(1L)).thenReturn(List.of(h));
    }

    /** Código de respuesta (0 = pasa) y motivo de un tanqueo del vehículo 1. */
    private String km(Long id, int dia, String lectura, boolean confirmada) {
        return probar(id, 1, null, dia, lectura, confirmada);
    }

    private String horas(int dia, String lectura) {
        return probar(null, null, 1L, dia, lectura, false);
    }

    private String probar(Long id, Integer vehiculo, Long maquina, int dia, String lectura, boolean confirmada) {
        try {
            validator.validar(id, vehiculo, maquina, 1L, new BigDecimal(lectura), LocalDateTime.of(2026, 12, dia, 8, 0), confirmada);
            return "0";
        } catch (ResponseStatusException e) {
            return e.getStatusCode().value() + " " + e.getReason();
        }
    }

    @Test
    void menorQueElAnterior_NoSeGuardaNiConfirmando() {
        historial(t(1, 10, "55000.00"));
        String r = km(null, 17, "5530", true);
        assertTrue(r.startsWith("400"), r);
        assertTrue(r.contains("5530 km") && r.contains("55000 km") && r.contains("10/12/2026"), r);
    }

    @Test
    void lecturaNormalYPrimerTanqueo_Pasan() {
        historial(t(1, 10, "55000"));
        assertEquals("0", km(null, 17, "55300", false));
        historial();
        assertEquals("0", km(null, 17, "55300", false));
    }

    @Test
    void igualAlAnteriorOEnCero_PideConfirmar() {
        historial(t(1, 10, "55000"));
        assertTrue(km(null, 17, "55000", false).startsWith("409"));
        assertEquals("0", km(null, 17, "55000", true));
        assertTrue(km(null, 17, "0", false).startsWith("409"));
        assertEquals("0", km(null, 17, "0", true));
    }

    @Test
    void saltoImposibleParaLosDias_PideConfirmar() {
        historial(t(1, 10, "55000"));
        assertTrue(km(null, 17, "553000", false).startsWith("409"));
        assertEquals("0", km(null, 17, "553000", true));
        historial(t(1, 10, "1000"));
        assertEquals("0", horas(12, "1048"));        // 48 h en 2 días
        assertTrue(horas(12, "1049").contains("demasiado para 2 días"));
    }

    @Test
    void masDeLoQueRindeUnTanque_PideConfirmar() {
        // 15 gal x 40 km/gal x 1,5 = 900 km
        when(configs.findByVehicleId(1)).thenReturn(Optional.of(AssetFuelConfigEntity.builder().vehicleId(1)
                .consumoEstandar(new BigDecimal("40")).tanqueCapacidadGal(new BigDecimal("15")).unidadConsumo("KM_POR_GALON").build()));
        historial(t(1, 10, "55000"));
        assertEquals("0", km(null, 17, "55900", false));
        assertTrue(km(null, 17, "55901", false).contains("tanque lleno"));
        // Un tanqueo sin lectura en medio también aportó un tanque.
        historial(t(1, 10, "55000"), t(2, 13, "0"));
        assertEquals("0", km(null, 17, "56500", false));
        // Con gas en medio no se sabe cuánto rindió: solo quedan los límites por día.
        RefuelingRecordsEntity gas = t(2, 13, "0");
        gas.setFuelTypeId(4L);
        historial(t(1, 10, "55000"), gas);
        assertEquals("0", km(null, 17, "58000", false));
    }

    @Test
    void tanqueoAtrasadoOEditado_SeComparaConSusVecinosYNoConsigoMismo() {
        historial(t(1, 10, "55000"), t(2, 17, "55300"), t(3, 24, "55600"));
        assertEquals("0", km(2L, 17, "55250", false));
        assertTrue(km(2L, 17, "55700", false).contains("posterior (55600 km, 24/12/2026)"));
        assertEquals("0", km(2L, 17, "55700", true)); // la errada puede ser la siguiente
        assertTrue(km(2L, 17, "54000", true).startsWith("400"));
        assertEquals("0", km(null, 12, "55100", false));
    }
}
