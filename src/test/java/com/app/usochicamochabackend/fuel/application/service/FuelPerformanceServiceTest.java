package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.fuel.application.dto.FuelPerformanceResponse;
import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelReintegrationsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelReintegrationsRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.MarcaModeloEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FuelPerformanceServiceTest {

    @Mock private RefuelingRecordsRepository refuelingRecordsRepository;
    @Mock private AssetFuelConfigRepository assetFuelConfigRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private MachineRepository machineRepository;
    @Mock private FuelReintegrationsRepository fuelReintegrationsRepository;

    @Mock private FuelUnidades fuelUnidades;

    private FuelPerformanceService fuelPerformanceService;

    @BeforeEach
    void setUp() {
        fuelPerformanceService = new FuelPerformanceService(refuelingRecordsRepository, assetFuelConfigRepository, vehicleRepository, machineRepository, fuelReintegrationsRepository, fuelUnidades);
        ReflectionTestUtils.setField(fuelPerformanceService, "toleranciaFija", new BigDecimal("0.15"));
        ReflectionTestUtils.setField(fuelPerformanceService, "multiplicadorAprendido", 1.5);
        ReflectionTestUtils.setField(fuelPerformanceService, "toleranciaMaximaAprendida", new BigDecimal("0.13"));
        ReflectionTestUtils.setField(fuelPerformanceService, "desviacionMinima", new BigDecimal("0.04"));
    }

    @Test
    void loReintegradoNoCuentaComoConsumo() {
        RefuelingRecordsEntity anterior = RefuelingRecordsEntity.builder()
                .id(1L).machineId(10L).horometroKm(new BigDecimal("100")).esFull(true).build();
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(10L).horometroKm(new BigDecimal("150"))
                .cantidadGalones(new BigDecimal("40")).esFull(true).fuelTypeId(3L)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0))).build();
        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(10L)).thenReturn(List.of(anterior, actual));
        when(assetFuelConfigRepository.findByMachineId(10L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(10L).consumoEstandar(new BigDecimal("2")).unidadConsumo("HORA_POR_GALON").build()));
        when(fuelReintegrationsRepository.findByRefuelingIdIn(List.of(1L, 2L))).thenReturn(List.of(
                FuelReintegrationsEntity.builder().refuelingId(2L).cantidadReintegrada(new BigDecimal("10")).build(),
                FuelReintegrationsEntity.builder().refuelingId(2L).cantidadReintegrada(new BigDecimal("5")).build()));

        FuelPerformanceResponse fila = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31)).get(0);

        // 40 tanqueados - 15 devueltos = 25, justo lo que piden 50 horas a 2 h/gal.
        assertEquals(0, new BigDecimal("25").compareTo(fila.galonesReal()));
        assertEquals(0, fila.diferencia().signum());
        assertFalse(fila.alerta());
    }

    @Test
    void maquinaConTanqueoPrevioYConfig_CalculaProyectadoYDiferencia() {
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(10L).horometroKm(new BigDecimal("150"))
                .cantidadGalones(new BigDecimal("40")).esFull(true).fuelTypeId(3L)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0)))
                .build();
        RefuelingRecordsEntity anterior = RefuelingRecordsEntity.builder()
                .id(1L).machineId(10L).horometroKm(new BigDecimal("100")).esFull(true).build();

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(10L))
                .thenReturn(List.of(anterior, actual));
        when(assetFuelConfigRepository.findByMachineId(10L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(10L).consumoEstandar(new BigDecimal("2")).unidadConsumo("HORA_POR_GALON").build()));
        when(machineRepository.findById(10L)).thenReturn(Optional.of(
                MachineEntity.builder().id(10L).name("Excavadora CAT 01").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertEquals(1, resultado.size());
        FuelPerformanceResponse fila = resultado.get(0);
        // 50 horas ejecutadas / 2 horas-por-galón = 25 galones proyectados; real 40 -> diferencia 15
        assertEquals(0, new BigDecimal("50").compareTo(fila.ejecutado()));
        assertEquals(0, new BigDecimal("25").compareTo(fila.galonesProyectados()));
        assertEquals(0, new BigDecimal("15").compareTo(fila.diferencia()));
        assertTrue(fila.alerta());
        // Sin historial previo (0 desviaciones), usa la tolerancia fija, no la aprendida.
        assertFalse(fila.usaRangoAprendido());
        // Máquinas no tienen placa — se identifican por su nombre, igual que en el
        // módulo de Maquinaria (no hay categoría formal).
        assertEquals("Excavadora CAT 01", fila.identificacionActivo());
        assertTrue(fila.esFull());
        // El producto/combustible de la fila debe salir del tanqueo real, no de la
        // config default del activo.
        assertEquals(3L, fila.fuelTypeId());
    }

    @Test
    void vehiculoConTanqueoPrevioYConfig_IdentificacionActivoUsaPlacaYMarca() {
        // El "tipo de vehículo" (Camioneta, Sedán...) no identifica CUÁL vehículo hizo
        // el tanqueo si hay varios del mismo tipo — se necesita la placa (única por
        // vehículo) para poder ubicarlo rápido en Rendimiento, igual que ya se hace
        // en Tanqueo y Distribución.
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(4L).vehicleId(5).horometroKm(new BigDecimal("47680"))
                .cantidadGalones(new BigDecimal("17")).esFull(true).fuelTypeId(2L)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 21, 10, 0)))
                .build();
        RefuelingRecordsEntity anterior = RefuelingRecordsEntity.builder()
                .id(3L).vehicleId(5).horometroKm(new BigDecimal("47498")).esFull(true).build();

        when(refuelingRecordsRepository.findByVehicleIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(refuelingRecordsRepository.findByVehicleIdOrderByFechaRegistroAsc(5))
                .thenReturn(List.of(anterior, actual));
        when(assetFuelConfigRepository.findByVehicleId(5)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().vehicleId(5).consumoEstandar(new BigDecimal("11")).unidadConsumo("KM_POR_GALON").build()));
        TipoVehiculoEntity camioneta = TipoVehiculoEntity.builder().nombreTipo("Camioneta").build();
        MarcaModeloEntity toyota = MarcaModeloEntity.builder().descripcion("Toyota").build();
        when(vehicleRepository.findById(5)).thenReturn(Optional.of(
                VehicleEntity.builder().idVehiculo(5).placa("ABC123").marca(toyota).tipoVehiculo(camioneta).build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "VEHICULO", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertEquals(1, resultado.size());
        FuelPerformanceResponse fila = resultado.get(0);
        assertEquals("ABC123 — Toyota", fila.identificacionActivo());
        assertTrue(fila.esFull());
        assertEquals(2L, fila.fuelTypeId());
    }

    @Test
    void maquinaAGasConTanqueoPrevioYConfig_CalculaProyectadoConUnidadHoraPorM3() {
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(11L).horometroKm(new BigDecimal("150"))
                .cantidadGalones(new BigDecimal("30")).esFull(true)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0)))
                .build();
        RefuelingRecordsEntity anterior = RefuelingRecordsEntity.builder()
                .id(1L).machineId(11L).horometroKm(new BigDecimal("100")).esFull(true).build();

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(11L))
                .thenReturn(List.of(anterior, actual));
        when(assetFuelConfigRepository.findByMachineId(11L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(11L).consumoEstandar(new BigDecimal("2")).unidadConsumo("HORA_POR_M3").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertEquals(1, resultado.size());
        FuelPerformanceResponse fila = resultado.get(0);
        // 50 horas ejecutadas / 2 horas-por-m3 = 25 proyectados; real 30 -> diferencia 5
        assertEquals(0, new BigDecimal("50").compareTo(fila.ejecutado()));
        assertEquals(0, new BigDecimal("25").compareTo(fila.galonesProyectados()));
        assertEquals(0, new BigDecimal("5").compareTo(fila.diferencia()));
    }

    @Test
    void maquinaSinTanqueoPrevio_QuedaExcluidaDelReporte() {
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(10L).horometroKm(new BigDecimal("150"))
                .cantidadGalones(new BigDecimal("40")).esFull(true)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0)))
                .build();
        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        // Historial completo del activo = solo este tanqueo -> no hay línea base.
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(10L))
                .thenReturn(List.of(actual));
        when(assetFuelConfigRepository.findByMachineId(10L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(10L).consumoEstandar(new BigDecimal("0.5")).unidadConsumo("HORA_POR_GALON").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertTrue(resultado.isEmpty());
    }

    @Test
    void horometroRetrocedeRespectoAlAnterior_MarcaAlertaSiempre() {
        // El horómetro/km actual es MENOR que el anterior (150 -> 90): un dato mal
        // digitado o corregido hacia atrás. El cálculo normal (ejecutado negativo)
        // no tiene sentido, así que debe marcarse como alerta sin importar qué tan
        // "parecida" salga la diferencia con el proyectado.
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(10L).horometroKm(new BigDecimal("90"))
                .cantidadGalones(new BigDecimal("40")).esFull(true)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0)))
                .build();
        RefuelingRecordsEntity anterior = RefuelingRecordsEntity.builder()
                .id(1L).machineId(10L).horometroKm(new BigDecimal("150")).esFull(true).build();

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(10L))
                .thenReturn(List.of(anterior, actual));
        when(assetFuelConfigRepository.findByMachineId(10L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(10L).consumoEstandar(new BigDecimal("0.5")).unidadConsumo("HORA_POR_GALON").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertEquals(1, resultado.size());
        assertEquals(0, new BigDecimal("-60").compareTo(resultado.get(0).ejecutado()));
        assertTrue(resultado.get(0).alerta(), "Un horómetro/km que retrocede siempre debe marcarse como alerta");
        assertFalse(resultado.get(0).usaRangoAprendido());
    }

    @Test
    void consumoEstandarConfiguradoEnCeroOMenos_QuedaExcluidaDelReporte_NoRompeElCalculo() {
        // Config vieja/inválida (consumoEstandar<=0) no debería tumbar todo el
        // reporte con una división por cero — se excluye esa fila, igual que
        // cuando falta config por completo.
        RefuelingRecordsEntity actual = RefuelingRecordsEntity.builder()
                .id(2L).machineId(10L).horometroKm(new BigDecimal("150"))
                .cantidadGalones(new BigDecimal("40")).esFull(true)
                .fechaRegistro(Timestamp.valueOf(LocalDateTime.of(2026, 7, 15, 10, 0)))
                .build();

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(actual));
        when(assetFuelConfigRepository.findByMachineId(10L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(10L).consumoEstandar(BigDecimal.ZERO).unidadConsumo("KM_POR_GALON").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31));

        assertTrue(resultado.isEmpty());
    }

    @Test
    void tipoInvalido_Lanza400() {
        org.springframework.web.server.ResponseStatusException ex = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> fuelPerformanceService.obtenerRendimiento("INVALIDO", null, null));

        assertEquals(400, ex.getStatusCode().value());
    }

    // --- Tolerancia aprendida por activo (promedio ± desviación estándar) ---

    private RefuelingRecordsEntity tanqueoMaquina(long id, long machineId, String horometro, String galones, LocalDateTime fecha) {
        return RefuelingRecordsEntity.builder()
                .id(id).machineId(machineId).horometroKm(new BigDecimal(horometro))
                .cantidadGalones(new BigDecimal(galones)).esFull(true).fechaRegistro(Timestamp.valueOf(fecha))
                .build();
    }

    @Test
    void conDosOMasDesviacionesPreviasDelMismoActivo_UsaElRangoAprendidoEnVezDelFijo() {
        // Máquina 20, consumoEstandar=1 hora/galón (HORA_POR_GALON) para simplificar la
        // aritmética a mano: proyectado = ejecutado / 1 = ejecutado.
        // Secuencia (10 horas ejecutadas entre cada tanqueo, mismo ejecutado siempre):
        //   T1 (línea base, sin fila)              horómetro=100
        //   T2: real=11 -> diferencia=1  -> desviación=0.1   (0 previas -> fijo)
        //   T3: real=12 -> diferencia=2  -> desviación=0.2   (1 previa  -> fijo)
        //   T4: real=13 -> diferencia=3  -> desviación=0.3   (2 previas -> APRENDIDO)
        //   T5: real=11.6 -> diferencia=1.6 -> desviación=0.16 (3 previas -> APRENDIDO)
        RefuelingRecordsEntity t1 = tanqueoMaquina(1, 20, "100", "0", LocalDateTime.of(2026, 1, 1, 8, 0));
        RefuelingRecordsEntity t2 = tanqueoMaquina(2, 20, "110", "11", LocalDateTime.of(2026, 1, 2, 8, 0));
        RefuelingRecordsEntity t3 = tanqueoMaquina(3, 20, "120", "12", LocalDateTime.of(2026, 1, 3, 8, 0));
        RefuelingRecordsEntity t4 = tanqueoMaquina(4, 20, "130", "13", LocalDateTime.of(2026, 1, 4, 8, 0));
        RefuelingRecordsEntity t5 = tanqueoMaquina(5, 20, "140", "11.6", LocalDateTime.of(2026, 1, 5, 8, 0));

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(t2, t3, t4, t5));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(20L))
                .thenReturn(List.of(t1, t2, t3, t4, t5));
        when(assetFuelConfigRepository.findByMachineId(20L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(20L).consumoEstandar(new BigDecimal("1")).unidadConsumo("HORA_POR_GALON").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        Map<Long, FuelPerformanceResponse> porId = resultado.stream()
                .collect(java.util.stream.Collectors.toMap(FuelPerformanceResponse::refuelingId, f -> f));
        assertEquals(4, resultado.size());

        // T2 y T3: todavía sin las 2 desviaciones previas mínimas -> tolerancia fija (15%).
        assertFalse(porId.get(2L).usaRangoAprendido());
        assertFalse(porId.get(2L).alerta()); // |1| > 10*0.15=1.5 ? no
        assertFalse(porId.get(3L).usaRangoAprendido());
        assertTrue(porId.get(3L).alerta()); // |2| > 10*0.15=1.5 ? sí

        // T4: ya hay 2 desviaciones previas (0.1, 0.2) -> rango aprendido.
        // μ=0.15, σ_muestral=sqrt(((0.1-0.15)^2+(0.2-0.15)^2)/1)=sqrt(0.005)≈0.0707
        // |0.3-0.15|=0.15 > 1.5*0.0707≈0.1061 -> alerta
        assertTrue(porId.get(4L).usaRangoAprendido());
        assertTrue(porId.get(4L).alerta());

        // T5: 3 desviaciones previas (0.1, 0.2, 0.3) -> μ=0.2, σ_muestral=0.1
        // |0.16-0.2|=0.04 <= 1.5*0.1=0.15 -> dentro del rango PROPIO del activo...
        // ...pero |0.16| > toleranciaMaximaAprendida=0.13 -> alerta igual, por el techo
        // absoluto: no importa qué tan "normal" sea 16% para este activo puntual, sigue
        // siendo más de lo que el negocio tolera como máximo (ver toleranciaMaximaAprendida
        // en FuelPerformanceService).
        assertTrue(porId.get(5L).usaRangoAprendido());
        assertTrue(porId.get(5L).alerta());
    }

    @Test
    void conMenosDeDosDesviacionesPrevias_NuncaUsaElRangoAprendido() {
        // Mismo activo que la config por defecto de los tests de arriba: con exactamente
        // 1 tanqueo previo (0 desviaciones previas comparables), sigue en modo fijo.
        RefuelingRecordsEntity t1 = tanqueoMaquina(1, 30, "100", "0", LocalDateTime.of(2026, 1, 1, 8, 0));
        RefuelingRecordsEntity t2 = tanqueoMaquina(2, 30, "110", "11", LocalDateTime.of(2026, 1, 2, 8, 0));

        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any()))
                .thenReturn(List.of(t2));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(30L))
                .thenReturn(List.of(t1, t2));
        when(assetFuelConfigRepository.findByMachineId(30L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(30L).consumoEstandar(new BigDecimal("1")).unidadConsumo("HORA_POR_GALON").build()));

        List<FuelPerformanceResponse> resultado = fuelPerformanceService.obtenerRendimiento(
                "MAQUINARIA", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertEquals(1, resultado.size());
        assertFalse(resultado.get(0).usaRangoAprendido());
    }

    private List<FuelPerformanceResponse> rendimiento(String unidad, RefuelingRecordsEntity... historial) {
        when(refuelingRecordsRepository.findByMachineIdIsNotNullAndFechaRegistroBetween(any(), any())).thenReturn(List.of(historial));
        when(refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(40L)).thenReturn(List.of(historial));
        when(assetFuelConfigRepository.findByMachineId(40L)).thenReturn(Optional.of(
                AssetFuelConfigEntity.builder().machineId(40L).consumoEstandar(BigDecimal.ONE).unidadConsumo(unidad).build()));
        return fuelPerformanceService.obtenerRendimiento("MAQUINARIA", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
    }

    private RefuelingRecordsEntity dia(int dia, String lectura, String cantidad) {
        return tanqueoMaquina(dia, 40, lectura, cantidad, LocalDateTime.of(2026, 1, dia, 8, 0));
    }

    @Test
    void lecturaEnCero_NoEsUnRetroceso_YSuCombustibleSeSumaAlSiguiente() {
        List<FuelPerformanceResponse> filas = rendimiento("HORA_POR_GALON",
                dia(1, "45000", "10"), dia(2, "0", "6"), dia(3, "45010", "4"));

        assertEquals(1, filas.size());
        assertEquals(3L, filas.get(0).refuelingId());
        assertEquals(0, new BigDecimal("10").compareTo(filas.get(0).ejecutado()));
        assertEquals(0, new BigDecimal("10").compareTo(filas.get(0).galonesReal()));
        assertFalse(filas.get(0).alerta());
    }

    private RefuelingRecordsEntity aMedias(int dia, String lectura, String cantidad) {
        RefuelingRecordsEntity t = dia(dia, lectura, cantidad);
        t.setEsFull(false);
        return t;
    }

    @Test
    void seMideDeTanqueLlenoATanqueLleno_LoTanqueadoAMediasSeSumaAlSiguienteLleno() {
        List<FuelPerformanceResponse> filas = rendimiento("HORA_POR_GALON",
                aMedias(1, "90", "3"), dia(2, "100", "10"), aMedias(3, "110", "2"), aMedias(4, "120", "3"), dia(5, "130", "25"));

        assertEquals(1, filas.size());
        assertEquals(5L, filas.get(0).refuelingId());
        assertEquals(0, new BigDecimal("100").compareTo(filas.get(0).horometroAnterior()));
        assertEquals(0, new BigDecimal("30").compareTo(filas.get(0).ejecutado()));
        assertEquals(0, new BigDecimal("30").compareTo(filas.get(0).galonesReal()));
        assertFalse(filas.get(0).alerta());
    }

    @Test
    void sinTanquesLlenosNoHayMedicion() {
        assertTrue(rendimiento("HORA_POR_GALON", aMedias(1, "100", "10"), aMedias(2, "110", "20")).isEmpty());
    }

    @Test
    void lecturaEnCeroAlComienzo_NoSirveDeLineaBase() {
        assertTrue(rendimiento("HORA_POR_GALON", dia(1, "0", "10"), dia(2, "45000", "10")).isEmpty());
    }

    @Test
    void tanqueoEnGalonesDeUnActivoAGas_NoSeComparaYLaSerieVuelveAEmpezar() {
        when(fuelUnidades.tiposEnM3()).thenReturn(java.util.Set.of(4L));
        RefuelingRecordsEntity[] h = {dia(1, "100", "10"), dia(2, "110", "10"), dia(3, "115", "2"), dia(4, "130", "10"), dia(5, "140", "10")};
        for (RefuelingRecordsEntity t : h) t.setFuelTypeId(4L);
        h[2].setFuelTypeId(1L); // gasolina, en galones

        List<FuelPerformanceResponse> filas = rendimiento("HORA_POR_M3", h);

        assertEquals(List.of(2L, 5L), filas.stream().map(FuelPerformanceResponse::refuelingId).toList());
        assertTrue(filas.stream().noneMatch(FuelPerformanceResponse::alerta));
    }

    @Test
    void unaLecturaMalDigitadaNoCambiaLoQueSeAprendeDelActivo() {
        // 1010 se digitó 101: retrocede y luego salta. Sin esos dos, solo hay una desviación previa.
        List<FuelPerformanceResponse> filas = rendimiento("HORA_POR_GALON",
                dia(1, "990", "10"), dia(2, "1000", "10"), dia(3, "101", "10"), dia(4, "1020", "10"), dia(5, "1030", "10"));

        assertEquals(List.of(false, true, true, false), filas.stream().map(FuelPerformanceResponse::alerta).toList());
        assertFalse(filas.get(3).usaRangoAprendido());
    }

    @Test
    void activoMuyParejo_PorDebajoDelCuatroPorCientoNoAlerta() {
        // Previas 0 % y 1 %: su propio rango es de ±1 %. Un 3 % se sale de ahí pero no llega al mínimo; un 6 % sí.
        assertFalse(rendimiento("HORA_POR_GALON", dia(1, "100", "10"), dia(2, "110", "10"),
                dia(3, "120", "10.1"), dia(4, "130", "10.3")).get(2).alerta());
        assertTrue(rendimiento("HORA_POR_GALON", dia(1, "100", "10"), dia(2, "110", "10"),
                dia(3, "120", "10.1"), dia(4, "130", "10.6")).get(2).alerta());
    }
}
