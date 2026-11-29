package com.transportes.dashboard.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Un pasaje vendido para el Dashboard comercial del gerente (sin datos del pasajero).
 *
 * @param idVenta    compra a la que pertenece (una compra puede tener varios pasajes)
 * @param canal      WEB (Portal) o AGENCIA (mostrador del Sistema Empresarial)
 * @param fechaVenta día y hora de la compra, en hora de Perú
 * @param precio     precio del pasaje en soles
 * @param origen     ciudad de salida del viaje
 * @param destino    ciudad de llegada del viaje
 * @param servicio   tipo de bus (Estándar, Semi Cama, Bus Cama, Prime)
 * @param metodoPago Tarjeta, Yape, Efectivo, Transferencia u Otro
 * @param salida     día y hora de salida del viaje
 * @param idViaje    viaje del pasaje (sirve para contar salidas distintas)
 * @param idEmpleado en agencia, el empleado que cobró; null en la web
 * @param vendedor   en agencia, nombre del empleado; null en la web
 * @param sede       en agencia, ciudad de la agencia del empleado (null si no tiene agencia o si es web)
 */
public record PasajeComercialDto(int idVenta, String canal, LocalDateTime fechaVenta, BigDecimal precio,
        String origen, String destino, String servicio, String metodoPago, LocalDateTime salida, long idViaje,
        Integer idEmpleado, String vendedor, String sede) {
}
