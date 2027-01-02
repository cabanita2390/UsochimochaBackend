package com.app.usochicamochabackend.performance.application.dto;


import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LaborResponse(Long id, LocalDateTime date, BigDecimal price, Boolean sameMecanic, Mecanico user, String contractor, String observations) {

    /** Solo quién lo hizo: nunca la entidad del usuario, que lleva su clave cifrada y sus datos personales. */
    public record Mecanico(Long id, String fullName, String username) {}
}