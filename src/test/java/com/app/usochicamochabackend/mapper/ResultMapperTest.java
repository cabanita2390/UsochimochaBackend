package com.app.usochicamochabackend.mapper;

import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.performance.application.dto.ExecuteAnOrderRequest;
import com.app.usochicamochabackend.performance.application.dto.LaborRequest;
import com.app.usochicamochabackend.performance.application.dto.ResultDTO;
import com.app.usochicamochabackend.performance.application.dto.SparePartRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.app.usochicamochabackend.performance.infrastructure.entity.ResultEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ResultMapperTest {

    @Test
    @DisplayName("toResponseResult: null devuelve null")
    void toResponseResult_Null() {
        assertNull(ResultMapper.toResponseResult(null));
    }

    @Test
    @DisplayName("toResponseResult: horas y minutos → timeSpent formateado")
    void toResponseResult_ConHorasMinutos() {
        ResultEntity entity = new ResultEntity();
        entity.setHoursSpent(1);
        entity.setMinutesSpent(45);

        ResultDTO dto = ResultMapper.toResponseResult(entity);

        assertEquals("1h 45m", dto.timeSpent());
    }

    @Test
    @DisplayName("toResponseResult: solo minutos → '20m'")
    void toResponseResult_SoloMinutos() {
        ResultEntity entity = new ResultEntity();
        entity.setHoursSpent(0);
        entity.setMinutesSpent(20);

        ResultDTO dto = ResultMapper.toResponseResult(entity);
        assertEquals("20m", dto.timeSpent());
    }

    @Test
    @DisplayName("toResponseResult: ambos null → fallback a legacy string")
    void toResponseResult_LegacyFallback() {
        ResultEntity entity = new ResultEntity();
        entity.setTimeSpent("30 minutos");

        ResultDTO dto = ResultMapper.toResponseResult(entity);
        assertEquals("30 minutos", dto.timeSpent());
    }

    @Test
    @DisplayName("toResponseResult: ambos null sin legacy → timeSpent null")
    void toResponseResult_SinDatos() {
        ResultEntity entity = new ResultEntity();

        ResultDTO dto = ResultMapper.toResponseResult(entity);
        assertNull(dto.timeSpent());
    }

    @Test
    @DisplayName("toResponseResult: en vehículos y motos la medida es el kilometraje de la inspección")
    void toResponseResult_KilometrajeDelVehiculo() {
        InspPreOperativaEntity inspeccion = new InspPreOperativaEntity();
        inspeccion.setKilometrajeReportado(45200);
        ResultEntity entity = new ResultEntity();
        entity.setOrder(OrderEntity.builder().id(1L).vehicleInspection(inspeccion).build());

        assertEquals(45200.0, ResultMapper.toResponseResult(entity).hourMeter());
    }

    @Test
    @DisplayName("toResponseList: null devuelve null")
    void toResponseList_Null() {
        assertNull(ResultMapper.toResponseList(null));
    }

    @Test
    @DisplayName("toResponseList: lista vacía devuelve lista vacía")
    void toResponseList_Vacia() {
        assertTrue(ResultMapper.toResponseList(java.util.List.of()).isEmpty());
    }

    @Test
    @DisplayName("un precio sin escribir vale 0 y no tumba la hoja de vida")
    void toResponseResult_PreciosVacios() {
        ResultEntity entity = new ResultEntity();
        entity.setLaborForce(LaborMapper.toEntity(new LaborRequest(null, true, null, null), null));
        entity.setSparePart(SparePartMapper.toEntity(new SparePartRequest("", "", "", null, "")));

        assertEquals(BigDecimal.ZERO, ResultMapper.toResponseResult(entity).totalPrice());
    }

    @Test
    @DisplayName("quién hizo el arreglo sale con su nombre y nunca con su clave")
    void toResponseResult_SinClaveDelOperario() throws Exception {
        UserEntity operario = UserEntity.builder().id(4L).fullName("Ana Ruiz").username("ana").password("$2a$10$hash").build();
        ResultEntity entity = new ResultEntity();
        entity.setLaborForce(LaborMapper.toEntity(new LaborRequest(BigDecimal.TEN, true, null, null), operario));

        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        String hoja = json.writeValueAsString(ResultMapper.toResponseResult(entity));
        assertTrue(hoja.contains("\"fullName\":\"Ana Ruiz\""));
        assertFalse(hoja.contains("password") || hoja.contains("$2a$"));
        assertFalse(json.writeValueAsString(operario).contains("$2a$"));
    }

    @Test
    @DisplayName("ejecutar exige tiempo, descripción y precios que no sean negativos")
    void toEntity_Exigencias() {
        OrderEntity orden = new OrderEntity();
        assertThrows(IllegalArgumentException.class, () -> ResultMapper.toEntity(
                new ExecuteAnOrderRequest(1L, 0, 0, "Hecho", null, null), orden, null));
        assertThrows(IllegalArgumentException.class, () -> ResultMapper.toEntity(
                new ExecuteAnOrderRequest(1L, 1, 0, " ", null, null), orden, null));
        assertThrows(IllegalArgumentException.class, () -> ResultMapper.toEntity(new ExecuteAnOrderRequest(1L, 1, 0,
                "Hecho", new LaborRequest(new BigDecimal("-5"), false, "Taller", null), null), orden, null));
        assertEquals("Hecho", ResultMapper.toEntity(
                new ExecuteAnOrderRequest(1L, 0, 20, "Hecho", null, null), orden, null).getDescription());
    }
}
