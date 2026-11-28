package com.transportes.postergacion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Datos del último cambio de viaje de un pasaje, para la constancia en PDF del Sistema Empresarial.
 * El viaje vigente no va aquí: la pantalla ya lo tiene en el boleto.
 */
public record ConstanciaCambioDto(
        ViajeAnterior anterior,
        BigDecimal importePagado,       // lo que el pasajero había pagado antes de este cambio
        BigDecimal tarifaNueva,         // precio del asiento nuevo
        String escenario,               // IGUAL, SUPERIOR o INFERIOR
        BigDecimal diferenciaCobrada,   // pago adicional registrado en este cambio
        BigDecimal diferenciaNoDevuelta,
        LocalDateTime fechaCambio) {

    public record ViajeAnterior(String origen, String destino, LocalDate fechaSalida, String horaSalida,
                                String asiento, String bus) {
    }
}
