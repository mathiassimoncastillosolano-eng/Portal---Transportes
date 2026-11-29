package com.transportes.dashboard.dto;

import java.time.LocalDate;

/**
 * Ocupación de las salidas de un día que ya partieron.
 * Si origen y destino vienen en null, la fila es el total de toda la red; si no, es solo esa ruta.
 *
 * @param fecha     día de salida
 * @param origen    ciudad de salida de la ruta (null en el total de la red)
 * @param destino   ciudad de llegada de la ruta (null en el total de la red)
 * @param capacidad suma de los asientos de los buses de esas salidas
 * @param vendidos  pasajes vendidos (pagados y no reembolsados) para esas salidas
 */
public record OcupacionDiaDto(LocalDate fecha, String origen, String destino, int capacidad, int vendidos) {
}
