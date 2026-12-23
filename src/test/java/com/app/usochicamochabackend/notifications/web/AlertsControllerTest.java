package com.app.usochicamochabackend.notifications.web;

import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.notifications.application.PreventiveAlertCalculationService;
import com.app.usochicamochabackend.notifications.infrastructure.repository.PreventiveAlertRepository;
import com.app.usochicamochabackend.update.infrastructure.repository.OilChangeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regresión: /api/v1/alerts (alertas preventivas) solo cargaba para ADMIN porque
 * SecurityConfig tenía reglas para /new-data/alerts (endpoint que ya no existe en ningún
 * controlador) en vez del path real /api/v1/alerts, cayendo en el catch-all ADMIN-only.
 */
@WebMvcTest(AlertsController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class AlertsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PreventiveAlertRepository alertRepository;

    @MockBean
    private PreventiveAlertCalculationService preventiveAlertCalculationService;

    @MockBean
    private OilChangeRepository oilChangeRepository;

    @MockBean
    private com.app.usochicamochabackend.actions.application.port.SaveActionUseCase saveActionUseCase;

    @MockBean
    private JwtUtils jwtUtils;

    @MockBean
    private UserRepositoryJpa userRepositoryJpa;

    @MockBean
    private UserDetailsServiceImp userDetailsServiceImp;

    @Test
    @DisplayName("GET /api/v1/alerts: OPERARIO puede ver las alertas")
    @WithMockUser(roles = "OPERARIO")
    void getAllAlerts_Operario_Devuelve200() throws Exception {
        when(alertRepository.findByStatus(anyBoolean(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/alerts: SUPERVISOR_OPERATIVO puede ver las alertas")
    @WithMockUser(roles = "SUPERVISOR_OPERATIVO")
    void getAllAlerts_SupervisorOperativo_Devuelve200() throws Exception {
        when(alertRepository.findByStatus(anyBoolean(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/alerts/refresh: SUPERVISOR_OPERATIVO puede refrescar alertas")
    @WithMockUser(roles = "SUPERVISOR_OPERATIVO")
    void refreshAlerts_SupervisorOperativo_Devuelve200() throws Exception {
        when(alertRepository.count()).thenReturn(0L);
        when(alertRepository.findByStatus(anyBoolean(), any())).thenReturn(Page.empty());

        mockMvc.perform(post("/api/v1/alerts/refresh").with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/alerts/calculate: SUPERVISOR_OPERATIVO también puede (hace lo mismo que /refresh)")
    @WithMockUser(roles = "SUPERVISOR_OPERATIVO")
    void calculateAlerts_SupervisorOperativo_Devuelve200() throws Exception {
        when(alertRepository.count()).thenReturn(0L);
        when(alertRepository.findByStatus(anyBoolean(), any())).thenReturn(Page.empty());

        mockMvc.perform(post("/api/v1/alerts/calculate").with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/alerts/calculate: ADMIN también puede")
    @WithMockUser(roles = "ADMIN")
    void calculateAlerts_Admin_Devuelve200() throws Exception {
        when(alertRepository.count()).thenReturn(0L);
        when(alertRepository.findByStatus(anyBoolean(), any())).thenReturn(Page.empty());

        mockMvc.perform(post("/api/v1/alerts/calculate").with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/alerts/debug/oil-changes: SUPERVISOR_OPERATIVO NO puede (solo ADMIN, es diagnóstico)")
    @WithMockUser(roles = "SUPERVISOR_OPERATIVO")
    void debugOilChanges_SupervisorOperativo_Devuelve403() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/debug/oil-changes"))
                .andExpect(status().isForbidden());
    }

    // Auditoría E2E 2026-12-16: el OPERARIO podía borrar alertas, recalcularlas y limpiarlas.

    @Test
    @DisplayName("OPERARIO no borra, no recalcula ni limpia alertas (solo las ve)")
    @WithMockUser(roles = "OPERARIO")
    void operario_NoModificaAlertas() throws Exception {
        mockMvc.perform(delete("/api/v1/alerts/{id}", 1L).with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/alerts/cleanup").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/alerts/refresh").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/alerts/calculate").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SUPERVISOR_OPERATIVO descarta una alerta desde la campana, pero no hace la limpieza masiva")
    @WithMockUser(roles = "SUPERVISOR_OPERATIVO")
    void supervisor_DescartaPeroNoLimpia() throws Exception {
        when(alertRepository.desactivar(1L)).thenReturn(1);
        mockMvc.perform(delete("/api/v1/alerts/{id}", 1L).with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/alerts/cleanup").with(csrf())).andExpect(status().isForbidden());
        // borrado lógico, nunca físico
        org.mockito.Mockito.verify(alertRepository).desactivar(1L);
        org.mockito.Mockito.verify(alertRepository, org.mockito.Mockito.never()).deleteById(any());
        org.mockito.Mockito.verify(saveActionUseCase).save(org.mockito.ArgumentMatchers.contains("1"));
    }

    @Test
    @DisplayName("ADMIN hace la limpieza masiva")
    @WithMockUser(roles = "ADMIN")
    void admin_Limpia() throws Exception {
        when(alertRepository.findByAlertType(anyString(), any())).thenReturn(Page.empty());
        mockMvc.perform(delete("/api/v1/alerts/cleanup").with(csrf())).andExpect(status().isOk());
    }
}
