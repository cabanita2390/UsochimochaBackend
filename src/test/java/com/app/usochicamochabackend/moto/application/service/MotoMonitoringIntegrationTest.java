package com.app.usochicamochabackend.moto.application.service;

import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import com.app.usochicamochabackend.catalog.infrastructure.entity.UbicacionEntity;
import com.app.usochicamochabackend.update.infrastructure.entity.BrandEntity;
import com.app.usochicamochabackend.update.infrastructure.entity.VehicleOilChangeEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.MarcaModeloEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.DocumentacionYElementosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** El tablero de motos con motos de verdad en la base. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MotoMonitoringIntegrationTest {

    @Autowired
    private MotoMonitoringService monitoreo;

    @Autowired
    private EntityManager em;

    @Test
    void cadaMotoSaleConLoVigenteYLoDeSuUltimaInspeccion() {
        LocalDate hoy = LocalDate.now();
        UbicacionEntity base = ubicacion("Base prueba");
        VehicleEntity moto = moto("MMO-01A", 4500, true);
        moto.setUbicacionBase(base);
        documento(moto, "SOAT", hoy.minusDays(200));
        documento(moto, "SOAT", hoy.plusDays(5));
        documento(moto, "TECNOMECANICA", hoy.plusDays(60));
        cambioDeAceite(moto, 4000, hoy.minusDays(10));
        cambioDeAceite(moto, 1000, hoy.minusDays(90));
        inspeccion(moto, hoy.minusDays(2), "Malo", "Freno largo", ubicacion("Estación prueba"));
        inspeccion(moto, hoy.minusDays(20), "Optimo", "Todo bien", base);
        moto("MMO-02A", 100, true);
        moto("MMO-03A", 100, false);
        em.flush();
        em.clear();

        var filas = monitoreo.getConsolidatedMonitoring().stream()
                .filter(f -> f.placa().startsWith("MMO-")).toList();

        assertThat(filas).extracting(f -> f.placa()).containsExactly("MMO-01A", "MMO-02A");
        var fila = filas.get(0);
        assertThat(fila.soat().diasRestantes()).isEqualTo(5);
        assertThat(fila.tecno().estado()).isEqualTo("Vigente");
        assertThat(fila.oil().kmCambio()).isEqualTo(4000);
        assertThat(fila.oil().kmParaProximo()).isEqualTo(2500);
        assertThat(fila.ubicacionBase()).isEqualTo("Base prueba");
        assertThat(fila.responsable()).isEqualTo("Estación prueba");
        assertThat(fila.estadoMoto()).isEqualTo("Malo");
        assertThat(fila.novedadActual()).isEqualTo("Freno largo");
        assertThat(fila.diasUltimoReporte()).isEqualTo(2);

        // Sin documentos, aceite ni inspecciones sale igual, con esos datos vacíos.
        var vacia = filas.get(1);
        assertThat(vacia.soat()).isNull();
        assertThat(vacia.oil()).isNull();
        assertThat(vacia.responsable()).isNull();
        assertThat(vacia.novedadActual()).isEqualTo("Ninguna");
        assertThat(vacia.diasUltimoReporte()).isNull();
    }

    @Test
    void hacerElTableroCuestaLasMismasConsultasConPocasOConMuchasMotos() {
        llenar(1, 2);
        long conPocas = consultasDelTablero();
        llenar(3, 30);
        long conMuchas = consultasDelTablero();

        assertThat(conMuchas).as("el tablero no debe consultar la base por cada moto").isEqualTo(conPocas);
        assertThat(conMuchas).isLessThanOrEqualTo(6);
    }

    /** Cada moto con su propia marca, ubicaciones, documentos, aceite e inspección. */
    private void llenar(int desde, int hasta) {
        for (int i = desde; i <= hasta; i++) {
            VehicleEntity moto = moto("CMO-" + i, 4500, true);
            moto.setIdMarca(guardar(MarcaModeloEntity.builder().descripcion("Marca " + i).build()).getIdMarca());
            moto.setUbicacionBase(ubicacion("Base " + i));
            documento(moto, "SOAT", LocalDate.now().plusDays(i));
            documento(moto, "TECNOMECANICA", LocalDate.now().plusDays(i));
            cambioDeAceite(moto, 4000, LocalDate.now().minusDays(5));
            inspeccion(moto, LocalDate.now().minusDays(1), "Optimo", null, ubicacion("Estación " + i));
        }
    }

    /** Consultas que hace el tablero con la sesión vacía, como en una petición real. */
    private long consultasDelTablero() {
        em.flush();
        em.clear();
        var estadisticas = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();
        monitoreo.getConsolidatedMonitoring();
        long consultas = estadisticas.getPrepareStatementCount();
        estadisticas.setStatisticsEnabled(false);
        return consultas;
    }

    private VehicleEntity moto(String placa, int km, boolean activo) {
        TipoVehiculoEntity tipo = em.createQuery(
                        "SELECT t FROM TipoVehiculoEntity t WHERE t.nombreTipo = 'MOTOCICLETA'", TipoVehiculoEntity.class)
                .getResultStream().findFirst()
                .orElseGet(() -> guardar(TipoVehiculoEntity.builder().nombreTipo("MOTOCICLETA").activo(true).build()));
        return guardar(VehicleEntity.builder().placa(placa).idTipoVehiculo(tipo.getId())
                .kilometrajeActual(km).belongsTo("distrito").activo(activo).build());
    }

    private UbicacionEntity ubicacion(String nombre) {
        return guardar(UbicacionEntity.builder().nombreUbicacion(nombre).activo(true).build());
    }

    private void documento(VehicleEntity v, String tipo, LocalDate vence) {
        guardar(DocumentacionYElementosEntity.builder().idVehiculo(v.getIdVehiculo()).tipoDocumento(tipo)
                .fechaVencimiento(vence).activo(true).build());
    }

    private void cambioDeAceite(VehicleEntity v, int km, LocalDate dia) {
        BrandEntity marca = guardar(BrandEntity.builder().name("Aceite " + v.getPlaca()).type("motor").build());
        guardar(VehicleOilChangeEntity.builder().vehicle(v).brand(marca).quantity(1.0).kmAtChange(km)
                .intervalKm(3000).dateStamp(dia.atStartOfDay()).build());
    }

    private void inspeccion(VehicleEntity v, LocalDate dia, String estado, String novedad, UbicacionEntity donde) {
        guardar(InspPreOperativaEntity.builder().idVehiculo(v.getIdVehiculo()).loginUser("operario")
                .kilometrajeReportado(100).fechaRegistro(dia.atTime(7, 0)).estadoVehiculo(estado)
                .observacionesFinales(novedad).idUbicacion(donde.getId()).build());
    }

    private <T> T guardar(T entidad) {
        em.persist(entidad);
        return entidad;
    }
}
