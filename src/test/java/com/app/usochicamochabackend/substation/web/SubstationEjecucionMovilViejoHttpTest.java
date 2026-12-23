package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un celular con la versión anterior a V61 sigue mandando sus visitas de Electromecánico desde la cola: sin estado,
 * sin línea (subsistemaId), sin destino, sin crítico escrito y sin grupo en las medidas. El servidor las acepta.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SubstationEjecucionMovilViejoHttpTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private MockMvc mockMvc;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;
    @Autowired private UserRepositoryJpa userRepositoryJpa;

    private UsernamePasswordAuthenticationToken operario;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccion;
    private ItemCatalogoResponse par;
    private ElementoDeConjuntoResponse alineacion;
    private ElementoDeConjuntoResponse sello;
    private Long motor1;

    @BeforeEach
    void setUp() {
        UserEntity a = userRepositoryJpa.save(UserEntity.builder().username("admin.viejo").fullName("Admin")
                .email("admin.viejo@example.com").role("ADMIN").password("x").status(true).build());
        UserEntity o = userRepositoryJpa.save(UserEntity.builder().username("operario.viejo").fullName("Operario")
                .email("operario.viejo@example.com").role("OPERARIO").password("x").status(true).build());
        UserPrincipal admin = new UserPrincipal(a.getId(), a.getUsername());
        operario = new UsernamePasswordAuthenticationToken(new UserPrincipal(o.getId(), o.getUsername()), null,
                List.of(new SimpleGrantedAuthority("ROLE_OPERARIO")));

        DisciplinaEntity electromecanico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO")
                .nombre("Electromecánico").conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true)
                .usaEquipos(true).usaRepuestos(true).usaCriticos(true).usaEstado(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección motor-bomba")
                .disciplina(electromecanico).capturaMovilHabilitada(true).status(true).build());

        par = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Motor-Bomba", "ELECTROMECANICO", "MOTOR",
                false, true, null, true), admin);
        catalogAdminUseCase.guardarElementosConjunto(par.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Alineación", false, null, null, null, List.of(
                        new ConjuntoElementosRequest.MedidaItem(null, "Horizontal", "NUMERO", "mm", null, null, false,
                                null, "Antes de alinear")), null, null),
                new ConjuntoElementosRequest.Item(null, "Sello mecánico", false, null, null, null, null, "BOMBA", null))),
                admin);
        var elementos = catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).get(0).elementos();
        alineacion = elementos.get(0);
        sello = elementos.get(1);

        Long linea1 = equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "Línea 1", null), admin).id();
        motor1 = equipo("Motor 1", linea1, "MOTOR", admin);
        equipo("Bomba 1", linea1, "BOMBA", admin);
    }

    private Long equipo(String nombre, Long linea, String rol, UserPrincipal admin) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), par.id(), nombre, null, null, null, null,
                null, null, null, null, null, null, null, List.of(), linea, rol), admin).id();
    }

    @Test
    void laVisitaDeUnCelularViejoSeAcepta() throws Exception {
        // El JSON tal como lo arma la versión anterior (Room 65): ningún campo de V61.
        String json = """
                {
                  "fecha": "2026-12-10",
                  "mesEjecucion": 12,
                  "semanaEjecucion": 2,
                  "estacionId": %d,
                  "disciplina": "ELECTROMECANICO",
                  "tipoMantenimiento": "PREVENTIVO",
                  "tipoActividad": "INSPECCION",
                  "actividadId": %d,
                  "programacionId": null,
                  "resultado": "CON_HALLAZGOS",
                  "observaciones": "Sello goteando en la bomba",
                  "uuidCliente": "%s",
                  "conjuntoIds": [%d],
                  "elementosMarcados": [
                    {"conjuntoId": %d, "elementoId": %d, "detalle": null, "equipoId": %d,
                     "conHallazgo": false, "hallazgoDetalle": null, "critico": false,
                     "medidas": [{"medidaId": %d, "valor": "0,42"}]},
                    {"conjuntoId": %d, "elementoId": %d, "detalle": "Gotea", "equipoId": %d,
                     "conHallazgo": true, "hallazgoDetalle": "Cambiar sello", "critico": true, "medidas": []}
                  ],
                  "elementosOtros": [{"conjuntoId": %d, "texto": "Acople", "equipoId": %d}],
                  "repuestos": [],
                  "lecturasHoras": [{"equipoId": %d, "horas": 12500}],
                  "motivoRetrasoId": null,
                  "motivoRetrasoDetalle": null
                }
                """.formatted(ayalas.getId(), inspeccion.getId(), UUID.randomUUID(), par.id(),
                par.id(), alineacion.id(), motor1, alineacion.medidas().get(0).id(),
                par.id(), sello.id(), motor1,
                par.id(), motor1, motor1);

        mockMvc.perform(post("/api/v1/substation/ejecuciones").with(authentication(operario))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criticoOtro").value(nullValue()))
                // Sin estado: se acepta («todo o nada» solo exige cuando alguno lo trae).
                .andExpect(jsonPath("$.elementos[*].estado", everyItem(nullValue())))
                // Sin línea: el servidor la toma del equipo elegido y reparte por destino (el sello va a la bomba).
                .andExpect(jsonPath("$.elementos[?(@.nombre=='Sello mecánico')].equipoNombre").value(
                        containsInAnyOrder("Bomba 1")))
                .andExpect(jsonPath("$.elementos[?(@.nombre=='Alineación')].equipoNombre").value(
                        containsInAnyOrder("Motor 1", "Bomba 1")))
                .andExpect(jsonPath("$.elementos[?(@.nombre=='Alineación' && @.equipoNombre=='Motor 1')].medidas[0].grupo")
                        .value(containsInAnyOrder("Antes de alinear")))
                .andExpect(jsonPath("$.elementos[?(@.nombre=='Acople')]", hasSize(2)));
    }
}
