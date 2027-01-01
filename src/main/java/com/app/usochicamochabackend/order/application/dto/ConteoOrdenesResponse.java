package com.app.usochicamochabackend.order.application.dto;

/** Cuántas órdenes de un módulo (MAQUINARIA, VEHICULO, MOTO) faltan por ejecutar y cuántas están completadas. */
public record ConteoOrdenesResponse(String modulo, long porEjecutar, long completadas) {
}
