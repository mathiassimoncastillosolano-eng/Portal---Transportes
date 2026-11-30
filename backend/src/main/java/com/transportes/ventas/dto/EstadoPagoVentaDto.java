// === ventas/dto/EstadoPagoVentaDto.java
package com.transportes.ventas.dto;

import java.math.BigDecimal;
import java.util.List;

/** estadoPago: APROBADO, RECHAZADO (último intento) o SIN_PAGO. Sirve para ventas del SE y del Portal. */
public record EstadoPagoVentaDto(int idVenta, String codigoVenta, String canal, String estadoVenta,
                                 String estadoPago, BigDecimal montoTotal, List<IntentoPagoVentaDto> intentos) {
}