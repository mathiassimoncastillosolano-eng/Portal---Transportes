package com.transportes.dashboard.dto;

import java.time.LocalDateTime;

/** Una próxima salida con pocos pasajes vendidos (por debajo del 40 % de su capacidad). */
public record SalidaRiesgoDto(String origen, String destino, LocalDateTime salida, int capacidad, int vendidos) {
}
