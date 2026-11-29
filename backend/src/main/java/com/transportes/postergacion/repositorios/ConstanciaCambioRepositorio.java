package com.transportes.postergacion.repositorios;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Lee el último cambio de viaje de un pasaje con los datos del viaje anterior. */
@Repository
public class ConstanciaCambioRepositorio {

    public record FilaConstancia(String origen, String destino, LocalDate fechaSalida, LocalTime horaSalida,
                                 String asiento, String bus, BigDecimal importePagado, BigDecimal tarifaNueva,
                                 BigDecimal importeAdicional, LocalDateTime fechaCambio) {
    }

    // importe_pagado: precio del pasaje más lo cobrado en los cambios anteriores a este.
    private static final String ULTIMO_CAMBIO = """
            SELECT uo.nombre AS origen, ud.nombre AS destino, v.fecha_salida, v.hora_salida,
                   a.numero_asiento, tb.nombre_tipo,
                   pa.precio + COALESCE((SELECT SUM(x.importe_adicional) FROM postergacion x
                                         WHERE x.id_pasaje = po.id_pasaje
                                           AND x.id_postergacion < po.id_postergacion), 0) AS importe_pagado,
                   van.precio AS tarifa_nueva, po.importe_adicional, po.fecha_postergacion
            FROM postergacion po
            JOIN pasaje pa ON pa.id_pasaje = po.id_pasaje
            JOIN viaje_asiento vaa ON vaa.id_viaje_asiento = po.id_viaje_asiento_anterior
            JOIN asiento a ON a.id_asiento = vaa.id_asiento
            JOIN viaje_asiento van ON van.id_viaje_asiento = po.id_viaje_asiento_nuevo
            JOIN viaje v ON v.id_viaje = po.id_viaje_anterior
            LEFT JOIN programacion_viaje pv ON pv.id_programacion = v.id_programacion
            LEFT JOIN ruta r ON r.id_ruta = pv.id_ruta
            LEFT JOIN agencia ao ON ao.id_agencia = r.id_agencia_origen
            LEFT JOIN ubicacion uo ON uo.id_ubicacion = ao.id_ubicacion
            LEFT JOIN agencia ad ON ad.id_agencia = r.id_agencia_destino
            LEFT JOIN ubicacion ud ON ud.id_ubicacion = ad.id_ubicacion
            LEFT JOIN bus b ON b.id_bus = v.id_bus
            LEFT JOIN tipo_bus tb ON tb.id_tipo_bus = b.id_tipo_bus
            WHERE po.id_pasaje = :idPasaje
            ORDER BY po.id_postergacion DESC
            LIMIT 1
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public ConstanciaCambioRepositorio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FilaConstancia> ultimoCambio(int idPasaje) {
        return jdbc.query(ULTIMO_CAMBIO, Map.of("idPasaje", idPasaje), (rs, fila) -> new FilaConstancia(
                rs.getString("origen"), rs.getString("destino"),
                rs.getObject("fecha_salida", LocalDate.class), rs.getObject("hora_salida", LocalTime.class),
                rs.getString("numero_asiento"), rs.getString("nombre_tipo"),
                rs.getBigDecimal("importe_pagado"), rs.getBigDecimal("tarifa_nueva"),
                rs.getBigDecimal("importe_adicional"),
                rs.getObject("fecha_postergacion", LocalDateTime.class)))
                .stream().findFirst();
    }
}
