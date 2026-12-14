package com.app.usochicamochabackend.migraciones;

import com.app.usochicamochabackend.substation.application.service.ClaveNombre;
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
    @Autowired private jakarta.persistence.EntityManager entityManager;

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
    void laClaveDeNombresEsLaMismaEnJavaYEnLaBase() {
        for (String nombre : List.of("Papúas", "  PAPUAS ", "Motor\t 1", "Caña Brava", "Válvula de pie", "Ñame", "Motor eléctrico 3")) {
            assertEquals(ClaveNombre.de(nombre), jdbc.queryForObject("SELECT mant_clave_nombre(?)", String.class, nombre),
                    "«" + nombre + "»");
        }
    }
}
