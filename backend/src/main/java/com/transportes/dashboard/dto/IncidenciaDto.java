package com.transportes.dashboard.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un hecho que no es una venta normal: un cambio de fecha, un reembolso o un pago que no se pudo cobrar.
 *
 * @param tipo  POSTERGACION, REEMBOLSO o PAGO_FALLIDO
 * @param canal WEB o AGENCIA
 * @param fecha día en que ocurrió
 * @param monto en una postergación, la diferencia cobrada (0 si no se cobró); en los demás, el monto del pago
 */
public record IncidenciaDto(String tipo, String canal, LocalDate fecha, BigDecimal monto) {

    public static final String POSTERGACION = "POSTERGACION";
    public static final String REEMBOLSO = "REEMBOLSO";
    public static final String PAGO_FALLIDO = "PAGO_FALLIDO";
}
