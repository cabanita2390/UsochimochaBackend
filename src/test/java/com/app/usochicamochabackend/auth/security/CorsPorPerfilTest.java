package com.app.usochicamochabackend.auth.security;

import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.upload.web.FileServeController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría H-19: producción acepta solo sus propios orígenes (app.cors.origenes); antes también
 * localhost y front-test, con credenciales.
 */
@WebMvcTest(FileServeController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
@TestPropertySource(properties = "app.cors.origenes=https://usochicamocha.co,https://web.usochicamocha.co")
class CorsPorPerfilTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtUtils jwtUtils;
    @MockBean private UserRepositoryJpa userRepositoryJpa;
    @MockBean private UserDetailsServiceImp userDetailsServiceImp;

    private org.springframework.test.web.servlet.ResultActions preflight(String origen) throws Exception {
        return mockMvc.perform(options("/api/v1/vehicle")
                .header("Origin", origen)
                .header("Access-Control-Request-Method", "GET"));
    }

    @Test
    void laWebDeProduccionPasa() throws Exception {
        preflight("https://web.usochicamocha.co")
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://web.usochicamocha.co"));
    }

    @Test
    void localhostYFrontTestNoPasanEnProduccion() throws Exception {
        preflight("http://localhost:5173").andExpect(status().isForbidden());
        preflight("https://front-test.usochicamocha.co").andExpect(status().isForbidden());
    }
}
