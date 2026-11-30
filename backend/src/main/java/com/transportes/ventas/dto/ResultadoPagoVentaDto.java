// === ventas/dto/ResultadoPagoVentaDto.java
package com.transportes.ventas.dto;

import java.math.BigDecimal;

public record ResultadoPagoVentaDto(boolean pagada, String resultado, String metodo, BigDecimal monto,
                                    String estadoVenta, String mensajeParaAgente, boolean asientosLiberados) {
}