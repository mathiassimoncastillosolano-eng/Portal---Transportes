// === ventas/dto/VentaRegistradaDto.java
package com.transportes.ventas.dto;

import java.math.BigDecimal;
import java.util.List;

/** yaRegistrada = true cuando es el mismo envío repetido. asientosReservados = false si un rechazo los liberó. */
public record VentaRegistradaDto(int idVenta, String codigoVenta, String estadoVenta, BigDecimal montoTotal,
                                 boolean yaRegistrada, boolean asientosReservados, List<PasajeVentaDto> pasajes) {
}