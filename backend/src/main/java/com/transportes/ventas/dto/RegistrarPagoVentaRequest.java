// === ventas/dto/RegistrarPagoVentaRequest.java
package com.transportes.ventas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Pago de una venta pendiente. resultado = lo que marcó el POS (no hace falta en efectivo).
 * numeroOperacion = código del POS (obligatorio en Yape y tarjeta). claveIdempotencia = una por intento.
 */
public record RegistrarPagoVentaRequest(
        @NotBlank(message = "Elija el método de pago")
        @Pattern(regexp = "^(EFECTIVO|YAPE|TARJETA)$", message = "Método de pago no válido") String metodo,
        @Pattern(regexp = "^(APROBADO|RECHAZADO)$", message = "Resultado del pago no válido") String resultado,
        @Size(max = 64, message = "El código del POS es demasiado largo") String numeroOperacion,
        @NotBlank(message = "Falta la clave del intento") @Size(max = 64) String claveIdempotencia) {
}