package com.app.usochicamochabackend.update.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.update.application.port.GetConsolidateHydraulicAndMotorOilAllMachinesUseCase;
import com.app.usochicamochabackend.update.application.port.ManageMachineOilChangeHistoryUseCase;
import com.app.usochicamochabackend.update.application.port.PerformHydraulicChangeUseCase;
import com.app.usochicamochabackend.update.application.port.PerformMotorOilChangeUseCase;
import com.app.usochicamochabackend.update.application.service.VehicleOilChangeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Corregir o eliminar un cambio de aceite ya registrado es solo del ADMIN. Antes la regla vivía
 * en un @PreAuthorize que no se aplicaba (no hay @EnableMethodSecurity) y el SecurityConfig
 * dejaba corregir al OPERARIO (maquinaria) y al SUPERVISOR (vehículos).
 */
@WebMvcTest({OilChangeController.class, VehicleOilChangeController.class})
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class OilChangeCorreccionPermisosTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private GetConsolidateHydraulicAndMotorOilAllMachinesUseCase consolidado;
    @MockBean private PerformMotorOilChangeUseCase motor;
    @MockBean private PerformHydraulicChangeUseCase hidraulico;
    @MockBean private ManageMachineOilChangeHistoryUseCase historial;
    @MockBean private VehicleOilChangeService vehicleOilChangeService;
    @MockBean private JwtUtils jwtUtils;
    @MockBean private UserRepositoryJpa userRepositoryJpa;
    @MockBean private UserDetailsServiceImp userDetailsServiceImp;

    private static RequestPostProcessor as(String role) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(5L, role.toLowerCase()), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPERARIO", "SUPERVISOR_OPERATIVO"})
    @DisplayName("Solo ADMIN corrige o elimina un cambio de aceite de maquinaria")
    void maquinaria_NoAdmin_Prohibido(String rol) throws Exception {
        mockMvc.perform(put("/api/v1/oil-changes/{id}", 1L).with(csrf()).with(as(rol))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/oil-changes/{id}", 1L).with(csrf()).with(as(rol))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/oil-changes/{id}", 1L).with(csrf()).with(as(rol)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPERARIO", "SUPERVISOR_OPERATIVO"})
    @DisplayName("Solo ADMIN corrige o elimina un cambio de aceite de vehículo")
    void vehiculo_NoAdmin_Prohibido(String rol) throws Exception {
        mockMvc.perform(put("/api/v1/vehicle/oil-change/{id}", 1L).with(csrf()).with(as(rol))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/vehicle/oil-change/{id}", 1L).with(csrf()).with(as(rol)))
                .andExpect(status().isForbidden());
    }

    @org.junit.jupiter.api.Test
    @DisplayName("ADMIN sí corrige y elimina")
    void admin_Permitido() throws Exception {
        mockMvc.perform(put("/api/v1/oil-changes/{id}", 1L).with(csrf()).with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(put("/api/v1/vehicle/oil-change/{id}", 1L).with(csrf()).with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(delete("/api/v1/vehicle/oil-change/{id}", 1L).with(csrf()).with(as("ADMIN")))
                .andExpect(status().is2xxSuccessful());
    }
}
