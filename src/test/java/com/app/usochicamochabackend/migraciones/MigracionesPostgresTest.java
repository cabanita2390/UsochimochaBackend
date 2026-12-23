package com.app.usochicamochabackend.migraciones;

import com.app.usochicamochabackend.common.text.ClaveNombre;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las migraciones en un PostgreSQL real (las demás pruebas usan H2 sin Flyway): todas corren sobre una base vacía,
 * cada entidad encuentra en el esquema todas sus columnas y las vistas e índices responden. No se usa
 * {@code ddl-auto=validate}: hay diferencias de tipo heredadas (SMALLINT contra Integer) que no fallan en la práctica.
 * Se salta si la máquina no tiene Docker.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.show-sql=false",
        "logging.level.org.hibernate.SQL=WARN",
        "logging.level.org.hibernate.type.descriptor.sql.BasicBinder=WARN"
})
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class MigracionesPostgresTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository ejecucionRepository;
    @Autowired private jakarta.persistence.EntityManager entityManager;
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationIndicadoresUseCase indicadoresUseCase;
    @Autowired private com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository programacionRepository;

    @Test
    void todasLasMigracionesCorrenYQuedaLaUltima() {
        var info = flyway.info();
        assertEquals(0, info.pending().length, "no queda ninguna migración sin correr");
        String ultimaEnDisco = java.util.Arrays.stream(info.all())
                .map(m -> m.getVersion()).filter(java.util.Objects::nonNull)
                .max(org.flywaydb.core.api.MigrationVersion::compareTo).orElseThrow().getVersion();
        assertEquals(ultimaEnDisco, info.current().getVersion().getVersion());
    }

    /** Leer una entidad pide todas sus columnas: una que ninguna migración crea falla aquí y no en producción. */
    @Test
    void cadaEntidadEncuentraSusColumnasEnElEsquema() {
        List<String> fallan = new java.util.ArrayList<>();
        for (var entidad : entityManager.getMetamodel().getEntities()) {
            try {
                entityManager.createQuery("SELECT x FROM " + entidad.getName() + " x").setMaxResults(1).getResultList();
            } catch (RuntimeException e) {
                fallan.add(entidad.getName() + ": " + raiz(e).getMessage());
            }
        }
        assertTrue(fallan.isEmpty(), String.join("\n", fallan));
    }

    private static Throwable raiz(Throwable e) {
        return e.getCause() == null || e.getCause() == e ? e : raiz(e.getCause());
    }

    @Test
    void lasVistasDeIndicadoresSeConsultan() {
        for (String vista : List.of("v_mant_cumplimiento", "v_mant_indicadores_estacion", "v_mant_resumen_actividad")) {
            Integer filas = jdbc.queryForObject("SELECT count(*) FROM " + vista, Integer.class);
            assertTrue(filas != null && filas >= 0, vista);
        }
    }

    @Test
    void laClaveDeReferenciasEsLaMismaEnJavaYEnLaBase() {
        for (String ref : List.of("6311-ZZ", "6311 zz", "6311_ZZ", "NU 2215 ECP", "Terminal de ojo 4/0", "Cable 2.5", "Cordón plomajinado")) {
            assertEquals(ClaveNombre.sinSeparadores(ref), jdbc.queryForObject("SELECT mant_clave_referencia(?)", String.class, ref),
                    "«" + ref + "»");
        }
    }

    /** V61: dos órdenes pueden escribir la misma actividad (cada una la suya); el catálogo sigue sin repetidos. */
    @Test
    void lasActividadesDeUnUsoNoChocanConElIndiceDeNombres() {
        Long disciplina = jdbc.queryForObject(
                "INSERT INTO mant_disciplina (codigo, nombre, sigla) VALUES ('PRUEBA_V61', 'Prueba', 'P') RETURNING id", Long.class);
        String insertar = "INSERT INTO mant_actividad (nombre, disciplina_id, de_un_uso) VALUES (?, ?, ?)";
        jdbc.update(insertar, "Cambio de empaque", disciplina, true);
        jdbc.update(insertar, "cambio de  EMPAQUE", disciplina, true);
        jdbc.update(insertar, "Cambio de empaque", disciplina, false);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insertar, "CAMBIO DE EMPAQUE", disciplina, false));
    }

    /** V61: un repuesto es de un elemento o de una lista; en la lista no se repite la misma referencia. */
    @Test
    void unRepuestoEsDeUnElementoODeUnaListaYNoSeRepiteSuClave() {
        Long disciplina = jdbc.queryForObject(
                "INSERT INTO mant_disciplina (codigo, nombre, sigla) VALUES ('PRUEBA_REP', 'Prueba', 'R') RETURNING id", Long.class);
        Long lista = jdbc.queryForObject(
                "INSERT INTO mant_lista_repuestos (disciplina_id, nombre) VALUES (?, 'Rodamientos') RETURNING id", Long.class, disciplina);
        String insertar = "INSERT INTO mant_repuesto (lista_id, nombre, clave) VALUES (?, ?, mant_clave_referencia(?))";
        jdbc.update(insertar, lista, "6311-ZZ", "6311-ZZ");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insertar, lista, "6311 zz", "6311 zz"), "la misma referencia escrita distinto");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO mant_repuesto (nombre, clave) VALUES ('Sin dueño', 'sindueno')"),
                "ni de un elemento ni de una lista");
    }

    @Test
    void laMismaMedidaPuedeIrEnDosGruposPeroNoDosVecesEnElMismo() {
        Long disciplina = jdbc.queryForObject(
                "INSERT INTO mant_disciplina (codigo, nombre, sigla) VALUES ('PRUEBA_MED', 'Prueba', 'M') RETURNING id", Long.class);
        Long conjunto = jdbc.queryForObject(
                "INSERT INTO mant_conjunto (nombre, disciplina_id) VALUES ('Motor', ?) RETURNING id", Long.class, disciplina);
        Long elemento = jdbc.queryForObject(
                "INSERT INTO mant_elemento (nombre, disciplina_id) VALUES ('Alineación', ?) RETURNING id", Long.class, disciplina);
        Long ce = jdbc.queryForObject("INSERT INTO mant_conjunto_elemento (conjunto_id, elemento_id) VALUES (?, ?) RETURNING id",
                Long.class, conjunto, elemento);
        String insertar = "INSERT INTO mant_medida (conjunto_elemento_id, nombre, tipo, grupo) VALUES (?, ?, 'NUMERO', ?)";
        jdbc.update(insertar, ce, "Horizontal", "Antes de alinear");
        jdbc.update(insertar, ce, "Horizontal", "Después de alinear");
        jdbc.update(insertar, ce, "Horizontal", null);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insertar, ce, "HORIZONTAL", "antes de alinear"));
    }

    @Test
    void losCriticosFrecuentesSeConsultan() {
        assertEquals(List.of(), ejecucionRepository.criticosFrecuentes("ELECTROMECANICO", 10));
    }

    @Test
    void laClaveDeNombresEsLaMismaEnJavaYEnLaBase() {
        for (String nombre : List.of("Papúas", "  PAPUAS ", "Motor\t 1", "Caña Brava", "Válvula de pie", "Ñame", "Motor eléctrico 3")) {
            assertEquals(ClaveNombre.de(nombre), jdbc.queryForObject("SELECT mant_clave_nombre(?)", String.class, nombre),
                    "«" + nombre + "»");
        }
    }

    /** V62: la cita sin mes es única como las demás, sale en la lista de citas y no en el avance. */
    @Test
    void laCitaSinMesNoSeRepiteYNoCuentaEnElAvance() {
        Long disciplina = jdbc.queryForObject(
                "INSERT INTO mant_disciplina (codigo, nombre, sigla) VALUES ('PRUEBA_V62', 'Prueba', 'S') RETURNING id", Long.class);
        Long estacion = jdbc.queryForObject("INSERT INTO mant_estacion (nombre, tipo, frecuencia_base) "
                + "VALUES ('Prueba V62', 'BOMBEO', 'TRIMESTRAL') RETURNING id", Long.class);
        Long actividad = jdbc.queryForObject(
                "INSERT INTO mant_actividad (nombre, disciplina_id) VALUES ('Limpieza de rejillas', ?) RETURNING id", Long.class, disciplina);
        String insertar = "INSERT INTO mant_programacion (anio, mes, estacion_id, actividad_id) VALUES (2031, ?, ?, ?) RETURNING id";
        Long sinMes = jdbc.queryForObject(insertar, Long.class, null, estacion, actividad);
        jdbc.queryForObject(insertar, Long.class, 4, estacion, actividad);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.queryForObject(insertar, Long.class, null, estacion, actividad), "dos sin mes iguales");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO mant_programacion (anio, mes, estacion_id, actividad_id) VALUES (2031, 0, ?, ?)",
                        estacion, actividad), "el mes 0 no existe");
        // Retirada, deja volver a programarla.
        jdbc.update("UPDATE mant_programacion SET estado = 'RETIRADA' WHERE id = ?", sinMes);
        Long otraVez = jdbc.queryForObject(insertar, Long.class, null, estacion, actividad);

        // La lista de citas la trae con mes NULL; los totales de las vistas, no.
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM v_mant_cumplimiento WHERE estacion_id = ?", Integer.class, estacion));
        assertEquals(1, jdbc.queryForObject("SELECT programado FROM v_mant_indicadores_estacion WHERE estacion_id = ?",
                Integer.class, estacion));
        assertEquals(1, jdbc.queryForObject("SELECT programado_anual FROM v_mant_resumen_actividad WHERE actividad_id = ?",
                Integer.class, actividad));

        // Lo mismo desde Java, sobre la base real.
        assertEquals(1, indicadoresUseCase.cumplimientoPorEstacion(estacion, 2031, "PRUEBA_V62").size());
        assertEquals(java.util.Arrays.asList(4, null), indicadoresUseCase.cumplimientoPorEstacion(estacion, 2031, "PRUEBA_V62", true)
                .stream().map(c -> c.mes()).toList());
        assertEquals(1, indicadoresUseCase.indicadoresPorEstacion(2031, "PRUEBA_V62").stream()
                .filter(f -> f.estacionId().equals(estacion)).findFirst().orElseThrow().programado());
        assertTrue(programacionRepository.existsByAnioAndMesAndEstacion_IdAndActividad_IdAndStatusTrueAndEstadoNot(
                2031, null, estacion, actividad, "RETIRADA"), "el mes null se busca como IS NULL");
        assertEquals(otraVez, programacionRepository.findFirstByAnioAndMesAndEstacion_IdAndActividad_IdAndStatusTrueAndEstadoNot(
                2031, null, estacion, actividad, "RETIRADA").orElseThrow().getId());
        assertEquals(java.util.Arrays.asList(4, null), programacionRepository.citasDelCronograma(2031).stream()
                .filter(f -> f[2].equals(estacion)).map(f -> f[1] == null ? null : ((Number) f[1]).intValue()).toList(),
                "en la grilla la sin mes va al final");
    }
}
