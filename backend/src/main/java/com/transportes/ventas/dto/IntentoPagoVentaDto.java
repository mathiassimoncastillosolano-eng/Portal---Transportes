// === ventas/dto/IntentoPagoVentaDto.java
package com.transportes.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record IntentoPagoVentaDto(int numero, String metodo, BigDecimal monto, String resultado,
                                  String numeroOperacion, LocalDateTime fecha, Integer idEmpleado) {
}