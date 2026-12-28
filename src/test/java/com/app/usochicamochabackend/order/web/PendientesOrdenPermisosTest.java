package com.app.usochicamochabackend.order.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.security.SecurityConfig;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import com.app.usochicamochabackend.order.application.port.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** «Pendientes» de Órdenes de trabajo: la ven ADMIN y SUPERVISOR_OPERATIVO, que son quienes crean órdenes. */
@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class PendientesOrdenPermisosTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private AssignOrderUseCase assignOrderUseCase;
    @MockBean private GetAllOrdersUseCase getAllOrdersUseCase;
    @MockBean private AssignVehicleOrderUseCase assignVehicleOrderUseCase;
    @MockBean private GetAllOrdersByVehicleInspectionIdUseCase getAllOrdersByVehicleInspectionIdUseCase;
    @MockBean private GetAllVehicleOrdersUseCase getAllVehicleOrdersUseCase;
    @MockBean private GetPendientesOrdenUseCase getPendientesOrdenUseCase;
    @MockBean private JwtUtils jwtUtils;
    @MockBean private UserRepositoryJpa userRepositoryJpa;
    @MockBean private UserDetailsServiceImp userDetailsServiceImp;

    @ParameterizedTest
    @CsvSource({"ADMIN,200", "SUPERVISOR_OPERATIVO,200", "OPERARIO,403"})
    void quienVeLosPendientes(String rol, int esperado) throws Exception {
        mockMvc.perform(get("/api/v1/order/pendientes").with(authentication(new UsernamePasswordAuthenticationToken(
                        new UserPrincipal(5L, "x"), null, List.of(new SimpleGrantedAuthority("ROLE_" + rol))))))
                .andExpect(status().is(esperado));
    }
}
