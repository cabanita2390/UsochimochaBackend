package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationHallazgoUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationCronogramaUseCase;
import com.app.usochicamochabackend.substation.application.service.CalendarioMantenimiento;
import com.app.usochicamochabackend.substation.application.port.SubstationIndicadoresUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationOrdenUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationMotivoRetrasoUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Reglas de SecurityConfig para /api/v1/substation (SUB-01). Varias rutas de escritura
 * (cronograma, hallazgos, catálogos) todavía no existen en el controller: para esas, "permitido"
 * significa que la seguridad deja pasar la petición (llega al 404/400/500 de la app) y
 * "denegado" que responde 403 antes de llegar al controller.
 */
@WebMvcTest({SubstationController.class, SubstationCatalogAdminController.class, SubstationHallazgoController.class,
        SubstationCronogramaController.class, SubstationOrdenController.class, SubstationMotivoRetrasoController.class,
        SubstationListasRepuestosController.class, SubstationTiposEquipoController.class,
        SubstationPorRevisarController.class})
@AutoConfigureMockMvc
@Import({SecurityConfig.class, CalendarioMantenimiento.class})
class SubstationSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubstationCatalogUseCase catalogUseCase;

    @MockBean
    private SubstationCatalogAdminUseCase catalogAdminUseCase;

    @MockBean
    private SubstationHallazgoUseCase hallazgoUseCase;

    @MockBean
    private SubstationCronogramaUseCase cronogramaUseCase;

    @MockBean
    private SubstationEjecucionUseCase ejecucionUseCase;

    @MockBean
    private SubstationIndicadoresUseCase indicadoresUseCase;

    @MockBean
    private SubstationOrdenUseCase ordenUseCase;

    @MockBean
    private SubstationMotivoRetrasoUseCase motivoRetrasoUseCase;

    @MockBean
    private com.app.usochicamochabackend.substation.application.port.SubstationListasRepuestosUseCase listasRepuestosUseCase;

    @MockBean
    private com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase tiposEquipoUseCase;

    @MockBean
    private com.app.usochicamochabackend.substation.application.port.SubstationPorRevisarUseCase porRevisarUseCase;

    @MockBean
    private JwtUtils jwtUtils;

    @MockBean
    private UserRepositoryJpa userRepositoryJpa;

    @MockBean
    private UserDetailsServiceImp userDetailsServiceImp;

    @ParameterizedTest(name = "{0} {1} como {2} → permitido={3}")
    @DisplayName("Permisos por endpoint de Subestaciones")
    @CsvSource({
            // Lecturas: móvil y web
            "GET,    /api/v1/substation/estaciones,                 OPERARIO,             true",
            "GET,    /api/v1/substation/cronograma/anios,           SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/observaciones/frecuentes?disciplina=CIVIL, OPERARIO, true",
            "GET,    /api/v1/substation/criticos/frecuentes?disciplina=ELECTROMECANICO, OPERARIO, true",
            "GET,    /api/v1/substation/indicadores/cumplimiento,   OPERARIO,             true",
            "GET,    /api/v1/substation/indicadores/por-estacion,   SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/indicadores/criticidad?estacionId=1, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/indicadores/por-actividad?disciplina=CIVIL, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/cronograma?anio=2026,       SUPERVISOR_OPERATIVO, true",
            // El OPERARIO solo usa el móvil: lee lo que pide la app y nada de la web
            "GET,    /api/v1/substation/disciplinas,                OPERARIO,             true",
            "GET,    /api/v1/substation/actividades,                OPERARIO,             true",
            "GET,    /api/v1/substation/programacion?estacionId=1&anio=2026&mes=10, OPERARIO, true",
            "GET,    /api/v1/substation/ejecuciones,                OPERARIO,             true",
            "GET,    /api/v1/substation/ejecuciones/1,              OPERARIO,             true",
            "GET,    /api/v1/substation/ejecuciones/por-programacion/1, OPERARIO,         true",
            "GET,    /api/v1/substation/cronograma?anio=2026,       OPERARIO,             false",
            "GET,    /api/v1/substation/cronograma/anios,           OPERARIO,             false",
            "GET,    /api/v1/substation/cronograma/borrador/resumen?anio=2026, OPERARIO,  false",
            "GET,    /api/v1/substation/indicadores/por-estacion,   OPERARIO,             false",
            "GET,    /api/v1/substation/indicadores/por-actividad?disciplina=CIVIL, OPERARIO, false",
            "GET,    /api/v1/substation/indicadores/criticidad?estacionId=1, OPERARIO,    false",
            // Captura y edición desde el móvil
            "POST,   /api/v1/substation/ejecuciones,                OPERARIO,             true",
            "POST,   /api/v1/substation/ejecuciones/1/evidencia,    OPERARIO,             true",
            "PUT,    /api/v1/substation/ejecuciones/1,              OPERARIO,             true",
            "PUT,    /api/v1/substation/ejecuciones/1,              SUPERVISOR_OPERATIVO, true",
            // Seguimiento de hallazgos: web, sin OPERARIO
            "PUT,    /api/v1/substation/hallazgos/1/resolver,       SUPERVISOR_OPERATIVO, true",
            "PUT,    /api/v1/substation/hallazgos/1/en-proceso,     ADMIN,                true",
            "PUT,    /api/v1/substation/hallazgos/1/resolver,       OPERARIO,             false",
            // Órdenes de trabajo: las gestionan Supervisor y Admin; el operario solo las ejecuta
            "POST,   /api/v1/substation/ordenes,                    SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/ordenes,                    ADMIN,                true",
            "POST,   /api/v1/substation/ordenes,                    OPERARIO,             false",
            "PUT,    /api/v1/substation/ordenes/1,                  SUPERVISOR_OPERATIVO, true",
            "PUT,    /api/v1/substation/ordenes/1/anular,           SUPERVISOR_OPERATIVO, true",
            "PUT,    /api/v1/substation/ordenes/1/anular,           OPERARIO,             false",
            "GET,    /api/v1/substation/ordenes,                    SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/ordenes/1,                  OPERARIO,             false",
            "GET,    /api/v1/substation/ordenes/operarios,          OPERARIO,             false",
            "GET,    /api/v1/substation/ordenes/asignadas,          OPERARIO,             true",
            "PUT,    /api/v1/substation/ordenes/1/cerrar,           SUPERVISOR_OPERATIVO, true",
            "PUT,    /api/v1/substation/ordenes/1/cerrar,           OPERARIO,             false",
            "PUT,    /api/v1/substation/ordenes/1/devolver,         ADMIN,                true",
            // Cronograma: el supervisor arma el borrador y pide aprobación; aprobar, rechazar y deshacer, solo ADMIN (V76)
            "PUT,    /api/v1/substation/cronograma/citas/semana,    SUPERVISOR_OPERATIVO, true",
            "PUT,    /api/v1/substation/cronograma/citas/semana,    OPERARIO,             false",
            "POST,   /api/v1/substation/cronograma/copiar,          SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/solicitudes,     SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/solicitudes,     OPERARIO,             false",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/retirar, SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/retirar, OPERARIO,       false",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/aprobar, SUPERVISOR_OPERATIVO, false",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/aprobar, ADMIN,          true",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/rechazar, SUPERVISOR_OPERATIVO, false",
            "POST,   /api/v1/substation/cronograma/solicitudes/1/rechazar, ADMIN,         true",
            "GET,    /api/v1/substation/cronograma/solicitudes?anio=2026, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/cronograma/solicitudes/pendientes, OPERARIO,      false",
            "POST,   /api/v1/substation/cronograma/publicar?anio=2026, OPERARIO,          false",
            "DELETE, /api/v1/substation/cronograma/citas/1,         OPERARIO,             false",
            "POST,   /api/v1/substation/cronograma/citas,           ADMIN,                true",
            "POST,   /api/v1/substation/cronograma/citas,           SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/citas,           OPERARIO,             false",
            "POST,   /api/v1/substation/cronograma/publicar?anio=2026, SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/publicar?anio=2026, ADMIN,             true",
            "POST,   /api/v1/substation/cronograma/publicaciones/deshacer?anio=2026, ADMIN, true",
            "POST,   /api/v1/substation/cronograma/publicaciones/deshacer?anio=2026, SUPERVISOR_OPERATIVO, false",
            "GET,    /api/v1/substation/cronograma/borrador/resumen?anio=2026, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/cronograma/publicaciones?anio=2026, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/cronograma/historial/cambios?anio=2026, ADMIN, true",
            "GET,    /api/v1/substation/cronograma/historial/cambios?anio=2026, OPERARIO, false",
            "DELETE, /api/v1/substation/cronograma/citas/1,         SUPERVISOR_OPERATIVO, true",
            "DELETE, /api/v1/substation/cronograma/citas/1,         ADMIN,                true",
            "POST,   /api/v1/substation/cronograma/citas/1/restaurar, ADMIN,              true",
            "POST,   /api/v1/substation/cronograma/citas/1/restaurar, SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/cronograma/copiar,          ADMIN,                true",
            "POST,   /api/v1/substation/cronograma/copiar,          OPERARIO,             false",
            "DELETE, /api/v1/substation/cronograma/borrador?anio=2026, ADMIN,             true",
            "DELETE, /api/v1/substation/cronograma/borrador?anio=2026, SUPERVISOR_OPERATIVO, true",
            // Catálogos: solo ADMIN
            "POST,   /api/v1/substation/estaciones,                 ADMIN,                true",
            "POST,   /api/v1/substation/estaciones,                 SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/actividades/1,              SUPERVISOR_OPERATIVO, false",
            "PATCH,  /api/v1/substation/estaciones/1/estado,        OPERARIO,             false",
            "PATCH,  /api/v1/substation/estaciones/1/estado,        ADMIN,                true",
            // Motivos de retraso: el móvil los lee; la lista la edita solo ADMIN
            "GET,    /api/v1/substation/motivos-retraso,            OPERARIO,             true",
            "GET,    /api/v1/substation/motivos-retraso?incluirInactivos=true, SUPERVISOR_OPERATIVO, true",
            "POST,   /api/v1/substation/motivos-retraso,            ADMIN,                true",
            "POST,   /api/v1/substation/motivos-retraso,            SUPERVISOR_OPERATIVO, false",
            "POST,   /api/v1/substation/motivos-retraso,            OPERARIO,             false",
            "PUT,    /api/v1/substation/disciplinas/ELECTRICO,      ADMIN,                true",
            "PUT,    /api/v1/substation/disciplinas/ELECTRICO,      SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/disciplinas/ELECTRICO,      OPERARIO,             false",
            "PUT,    /api/v1/substation/motivos-retraso/1,          SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/motivos-retraso/1,          ADMIN,                true",
            "PATCH,  /api/v1/substation/motivos-retraso/1/estado,   OPERARIO,             false",
            "PATCH,  /api/v1/substation/motivos-retraso/1/estado,   ADMIN,                true",
            // Listas de repuestos (V61): la web las lee; las edita solo ADMIN
            "GET,    /api/v1/substation/listas-repuestos?disciplina=ELECTROMECANICO, SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/listas-repuestos?disciplina=ELECTROMECANICO, OPERARIO, false",
            "POST,   /api/v1/substation/listas-repuestos,           ADMIN,                true",
            "POST,   /api/v1/substation/listas-repuestos,           SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/listas-repuestos/1,         SUPERVISOR_OPERATIVO, false",
            "PATCH,  /api/v1/substation/listas-repuestos/1/estado,  ADMIN,                true",
            "PATCH,  /api/v1/substation/listas-repuestos/1/estado,  OPERARIO,             false",
            // Tipos de equipo (V61): la web los lee; los edita solo ADMIN
            // Piezas de un solo equipo (V78)
            "GET,    /api/v1/substation/equipos/1/piezas,                SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/equipos/1/piezas,                OPERARIO,             false",
            "POST,   /api/v1/substation/equipos/1/piezas,                ADMIN,                true",
            "POST,   /api/v1/substation/equipos/1/piezas,                SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/equipos/1/piezas/2,              SUPERVISOR_OPERATIVO, false",
            "DELETE, /api/v1/substation/equipos/1/piezas/2,              ADMIN,                true",
            "DELETE, /api/v1/substation/equipos/1/piezas/2,              SUPERVISOR_OPERATIVO, false",
            "DELETE, /api/v1/substation/equipos/1/piezas/2,              OPERARIO,             false",
            "GET,    /api/v1/substation/tipos-equipo,               SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/tipos-equipo,               OPERARIO,             false",
            "POST,   /api/v1/substation/tipos-equipo,               ADMIN,                true",
            "POST,   /api/v1/substation/tipos-equipo,               SUPERVISOR_OPERATIVO, false",
            "PUT,    /api/v1/substation/tipos-equipo/1,             SUPERVISOR_OPERATIVO, false",
            "POST,   /api/v1/substation/tipos-equipo/1/duplicar,    ADMIN,                true",
            "POST,   /api/v1/substation/tipos-equipo/1/duplicar,    SUPERVISOR_OPERATIVO, false",
            "POST,   /api/v1/substation/tipos-equipo/1/duplicar,    OPERARIO,             false",
            "PATCH,  /api/v1/substation/tipos-equipo/1/estado,      ADMIN,                true",
            "POST,   /api/v1/substation/tipos-equipo/1/repuestos,   ADMIN,                true",
            "POST,   /api/v1/substation/tipos-equipo/1/repuestos,   SUPERVISOR_OPERATIVO, false",
            // Por revisar (V61): la web lo lee; marcar visto el crítico escrito, solo ADMIN
            "GET,    /api/v1/substation/por-revisar,                SUPERVISOR_OPERATIVO, true",
            "GET,    /api/v1/substation/por-revisar,                OPERARIO,             false",
            "PATCH,  /api/v1/substation/ejecuciones/1/critico-otro/visto, ADMIN,          true",
            "PATCH,  /api/v1/substation/repuestos/1/confirmar, ADMIN, true",
            "PATCH,  /api/v1/substation/repuestos/1/confirmar, SUPERVISOR_OPERATIVO, false",
            "PATCH,  /api/v1/substation/repuestos/1/confirmar, OPERARIO, false",
            "PATCH,  /api/v1/substation/conjunto-elementos/1/confirmar, ADMIN, true",
            "PATCH,  /api/v1/substation/conjunto-elementos/1/confirmar, SUPERVISOR_OPERATIVO, false",
            "PATCH,  /api/v1/substation/conjunto-elementos/1/confirmar, OPERARIO, false",
            "PATCH,  /api/v1/substation/ejecuciones/1/critico-otro/visto, SUPERVISOR_OPERATIVO, false",
            "PATCH,  /api/v1/substation/ejecuciones/1/critico-otro/visto, OPERARIO,       false",
    })
    void permisosPorEndpoint(String metodo, String ruta, String rol, boolean permitido) throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(1L, "usuario-" + rol.toLowerCase()),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + rol)));

        int status = mockMvc.perform(request(HttpMethod.valueOf(metodo), ruta)
                        .with(authentication(auth))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getStatus();

        if (permitido) {
            assertThat(status).as("%s %s como %s no debe dar 401/403", metodo, ruta, rol).isNotIn(401, 403);
        } else {
            assertThat(status).as("%s %s como %s debe dar 403", metodo, ruta, rol).isEqualTo(403);
        }
    }

    @ParameterizedTest(name = "{0} {1} → 400")
    @DisplayName("Parámetros faltantes, de tipo inválido o JSON ilegible responden 400 (no 500)")
    @CsvSource({
            "GET,    /api/v1/substation/cronograma,                 Falta el parámetro obligatorio 'anio'.",
            "GET,    /api/v1/substation/cronograma?anio=abc,        Valor inválido para 'anio': abc",
            "DELETE, /api/v1/substation/cronograma/citas/abc,       Valor inválido para 'id': abc",
            "POST,   /api/v1/substation/cronograma/citas,           El cuerpo de la petición no es un JSON válido o tiene datos del tipo incorrecto.",
    })
    void erroresDeEntradaResponden400(String metodo, String ruta, String mensaje) throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(1L, "admin"), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var respuesta = mockMvc.perform(request(HttpMethod.valueOf(metodo), ruta)
                        .with(authentication(auth))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"anio\": \"dos mil\""))
                .andReturn().getResponse();
        assertThat(respuesta.getStatus()).isEqualTo(400);
        assertThat(respuesta.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).isEqualTo(mensaje);
    }
}
