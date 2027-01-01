package com.app.usochicamochabackend.fuel.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.fuel.application.port.GetRefuelingReportUseCase;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelTypesRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría E2E 2026-12-16: /api/v1/fuel/** caía en "cualquier autenticado" y el OPERARIO (o un
 * usuario con un rol inventado) leía todos los tanqueos con precio unitario y totales en
 * /fuel/refueling/reporte. Combustible es solo de la web: SUPERVISOR_OPERATIVO y ADMIN.
 */
@WebMvcTest({RefuelingReportController.class, FuelTypeController.class})
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class FuelSoloWebPermisosTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private GetRefuelingReportUseCase getRefuelingReportUseCase;
    @MockBean private FuelTypesRepository fuelTypesRepository;
    @MockBean private JwtUtils jwtUtils;
    @MockBean private UserRepositoryJpa userRepositoryJpa;
    @MockBean private UserDetailsServiceImp userDetailsServiceImp;

    private static RequestPostProcessor as(String role) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(5L, role.toLowerCase()), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Test
    @DisplayName("OPERARIO no ve el reporte de tanqueos (precios) ni el catálogo de combustibles")
    void operario_SinAccesoACombustible() throws Exception {
        mockMvc.perform(get("/api/v1/fuel/refueling/reporte").param("tipo", "VEHICULO").with(as("OPERARIO")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fuel/refueling/reporte/{id}", 1L).with(as("OPERARIO")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fuel/types").with(as("OPERARIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Un rol que no existe (p. ej. SUPERADMIN) tampoco entra a combustible")
    void rolInventado_SinAcceso() throws Exception {
        mockMvc.perform(get("/api/v1/fuel/types").with(as("SUPERADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SUPERVISOR_OPERATIVO y ADMIN siguen viendo el reporte y el catálogo")
    void supervisorYAdmin_ConAcceso() throws Exception {
        for (String rol : List.of("SUPERVISOR_OPERATIVO", "ADMIN")) {
            mockMvc.perform(get("/api/v1/fuel/refueling/reporte").param("tipo", "VEHICULO").with(as(rol)))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/v1/fuel/types").with(as(rol)))
                    .andExpect(status().isOk());
        }
    }
}
