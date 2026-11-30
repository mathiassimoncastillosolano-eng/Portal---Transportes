// === ventas/dto/PasajeVentaDto.java
package com.transportes.ventas.dto;

import java.math.BigDecimal;

public record PasajeVentaDto(int idPasaje, int idAsiento, String asiento, String pasajero, String documento,
                             BigDecimal precio) {
}