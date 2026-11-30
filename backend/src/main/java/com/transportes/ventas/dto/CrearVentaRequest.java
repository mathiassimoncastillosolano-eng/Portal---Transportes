// === ventas/dto/CrearVentaRequest.java
package com.transportes.ventas.dto;

import java.util.List;

import com.transportes.viajes.dto.PasajeroAsientoRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Venta de agencia: viaje, reserva temporal de los asientos, pasajeros (uno por asiento) y clave del envío. */
public record CrearVentaRequest(
        @NotNull(message = "Falta el viaje") Long idViaje,
        @NotBlank(message = "Falta la reserva temporal de los asientos") @Size(max = 2000) String tokenSesion,
        @NotBlank(message = "Falta la clave del envío") @Size(max = 64) String claveIdempotencia,
        @NotEmpty(message = "Debe enviar al menos un pasajero") @Size(max = 20) List<PasajeroAsientoRequest> pasajeros) {
}