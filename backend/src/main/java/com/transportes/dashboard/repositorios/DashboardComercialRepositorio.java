package com.transportes.dashboard.repositorios;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.transportes.dashboard.dto.IncidenciaDto;
import com.transportes.dashboard.dto.OcupacionDiaDto;
import com.transportes.dashboard.dto.PasajeComercialDto;
import com.transportes.dashboard.dto.SalidaRiesgoDto;

/**
 * Consultas de solo lectura para el Dashboard comercial del gerente (patrón Repositorio: todo el SQL vive aquí).
 *
 * Una venta cuenta cuando está pagada, su pago está aprobado y no fue reembolsada (la misma regla que usa
 * DashboardRepositorio).
 *
 * Canal de venta: la tabla venta todavía no guarda si la compra se hizo en el Portal Web o en el mostrador de una
 * agencia, y hoy el Sistema Empresarial no registra ventas. Por eso todas las ventas salen como WEB (constante
 * CANAL_VENTA). Cuando exista la columna venta.canal, basta con cambiar esa constante por "ve.canal".
 */
@Repository
public class DashboardComercialRepositorio {

    /** Canal de cada venta. Ver el comentario de la clase. */
    private static final String CANAL_VENTA = "'WEB'";

    /** Reglas que debe cumplir una venta para contar (se usa junto con los alias ve = venta y pg = pago). */
    private static final String VENTA_VALIDA = """
            ve.entorno = :entorno
              AND UPPER(ve.estado_venta) = 'PAGADA'
              AND UPPER(pg.estado_pago) = 'APROBADO'
              AND NOT EXISTS (SELECT 1 FROM operacion_pago op
                              WHERE op.id_venta = ve.id_venta AND UPPER(op.estado) = 'REEMBOLSADO')
            """;

    /** Pasajes vendidos del período, con su ruta, servicio y método de pago. */
    private static final String SQL_PASAJES = """
            SELECT ve.id_venta,
                   %s AS canal,
                   ve.fecha_venta,
                   pa.precio,
                   uo.nombre AS origen,
                   ud.nombre AS destino,
                   tb.nombre_tipo AS servicio,
                   mp.nombre_metodo AS metodo,
                   (v.fecha_salida + v.hora_salida) AS salida,
                   v.id_viaje
            FROM pasaje pa
            JOIN venta ve ON ve.id_venta = pa.id_venta
            JOIN pago pg ON pg.id_venta = ve.id_venta
            LEFT JOIN metodo_pago mp ON mp.id_metodo_pago = pg.id_metodo_pago
            JOIN viaje_asiento va ON va.id_viaje_asiento = pa.id_viaje_asiento
            JOIN viaje v ON v.id_viaje = va.id_viaje
            JOIN programacion_viaje pv ON pv.id_programacion = v.id_programacion
            JOIN ruta r ON r.id_ruta = pv.id_ruta
            JOIN agencia ao ON ao.id_agencia = r.id_agencia_origen
            JOIN ubicacion uo ON uo.id_ubicacion = ao.id_ubicacion
            JOIN agencia ad ON ad.id_agencia = r.id_agencia_destino
            JOIN ubicacion ud ON ud.id_ubicacion = ad.id_ubicacion
            LEFT JOIN bus bu ON bu.id_bus = v.id_bus
            LEFT JOIN tipo_bus tb ON tb.id_tipo_bus = bu.id_tipo_bus
            WHERE %s
              AND ve.fecha_venta >= :desde
              AND ve.fecha_venta < :diaSiguienteAlHasta
            ORDER BY ve.fecha_venta, pa.id_pasaje
            """.formatted(CANAL_VENTA, VENTA_VALIDA);

    /**
     * Cada salida (viaje no cancelado) con su ruta, la capacidad de su bus y los pasajes vendidos para ella.
     * Se usa como subconsulta "s" en las consultas de ocupación.
     */
    private static final String SQL_SALIDAS = """
            SELECT v.id_viaje,
                   v.fecha_salida,
                   (v.fecha_salida + v.hora_salida) AS salida,
                   uo.nombre AS origen,
                   ud.nombre AS destino,
                   bu.capacidad_asientos AS capacidad,
                   COALESCE(vv.vendidos, 0) AS vendidos
            FROM viaje v
            JOIN bus bu ON bu.id_bus = v.id_bus
            JOIN programacion_viaje pv ON pv.id_programacion = v.id_programacion
            JOIN ruta r ON r.id_ruta = pv.id_ruta
            JOIN agencia ao ON ao.id_agencia = r.id_agencia_origen
            JOIN ubicacion uo ON uo.id_ubicacion = ao.id_ubicacion
            JOIN agencia ad ON ad.id_agencia = r.id_agencia_destino
            JOIN ubicacion ud ON ud.id_ubicacion = ad.id_ubicacion
            LEFT JOIN (SELECT va.id_viaje, COUNT(*) AS vendidos
                       FROM pasaje pa
                       JOIN venta ve ON ve.id_venta = pa.id_venta
                       JOIN pago pg ON pg.id_venta = ve.id_venta
                       JOIN viaje_asiento va ON va.id_viaje_asiento = pa.id_viaje_asiento
                       WHERE %s
                       GROUP BY va.id_viaje) vv ON vv.id_viaje = v.id_viaje
            WHERE UPPER(v.estado_viaje) <> 'CANCELADO'
            """.formatted(VENTA_VALIDA);

    private final NamedParameterJdbcTemplate jdbc;

    public DashboardComercialRepositorio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Pasajes vendidos entre desde y hasta (ambos días inclusive). */
    public List<PasajeComercialDto> pasajes(String entorno, LocalDate desde, LocalDate hasta) {
        return jdbc.query(SQL_PASAJES, parametrosDeRango(entorno, desde, hasta), (rs, fila) -> new PasajeComercialDto(
                rs.getInt("id_venta"),
                rs.getString("canal"),
                rs.getTimestamp("fecha_venta").toLocalDateTime(),
                rs.getBigDecimal("precio"),
                rs.getString("origen"),
                rs.getString("destino"),
                textoODefecto(rs.getString("servicio"), "Sin servicio"),
                metodoVisible(rs.getString("metodo")),
                rs.getTimestamp("salida").toLocalDateTime(),
                rs.getLong("id_viaje")));
    }

    /**
     * Postergaciones (cambios de fecha) del período. Si las hizo un empleado, fueron en agencia; si no, el
     * pasajero las hizo desde la web.
     */
    public List<IncidenciaDto> postergaciones(String entorno, LocalDate desde, LocalDate hasta) {
        String sql = """
                SELECT CAST(po.fecha_postergacion AS DATE) AS fecha,
                       CASE WHEN po.id_empleado IS NULL THEN 'WEB' ELSE 'AGENCIA' END AS canal,
                       po.importe_adicional AS monto
                FROM postergacion po
                JOIN venta ve ON ve.id_venta = po.id_venta
                WHERE ve.entorno = :entorno
                  AND po.fecha_postergacion >= :desde
                  AND po.fecha_postergacion < :diaSiguienteAlHasta
                ORDER BY po.fecha_postergacion
                """;
        return jdbc.query(sql, parametrosDeRango(entorno, desde, hasta),
                (rs, fila) -> incidencia(rs, IncidenciaDto.POSTERGACION));
    }

    /**
     * Pagos del Portal que terminaron en reembolso o que no se pudieron cobrar (rechazados o con error).
     * Todos son del canal web: el cobro en mostrador no pasa por operacion_pago.
     */
    public List<IncidenciaDto> pagosConProblema(String entorno, LocalDate desde, LocalDate hasta) {
        String sql = """
                SELECT CAST(op.fecha_creacion AS DATE) AS fecha,
                       'WEB' AS canal,
                       op.monto,
                       CASE WHEN UPPER(op.estado) = 'REEMBOLSADO' THEN 'REEMBOLSO' ELSE 'PAGO_FALLIDO' END AS tipo
                FROM operacion_pago op
                WHERE op.entorno = :entorno
                  AND UPPER(op.estado) IN ('REEMBOLSADO', 'RECHAZADO', 'ERROR')
                  AND op.fecha_creacion >= :desde
                  AND op.fecha_creacion < :diaSiguienteAlHasta
                ORDER BY op.fecha_creacion
                """;
        return jdbc.query(sql, parametrosDeRango(entorno, desde, hasta),
                (rs, fila) -> incidencia(rs, rs.getString("tipo")));
    }

    /** Ocupación por día de toda la red: solo salidas entre desde y ahora (las que ya partieron). */
    public List<OcupacionDiaDto> ocupacionRed(String entorno, LocalDate desde, LocalDateTime ahora) {
        String sql = """
                SELECT s.fecha_salida, SUM(s.capacidad) AS capacidad, SUM(s.vendidos) AS vendidos
                FROM (%s) s
                WHERE s.fecha_salida >= :desde AND s.salida <= :ahora
                GROUP BY s.fecha_salida
                ORDER BY s.fecha_salida
                """.formatted(SQL_SALIDAS);
        return jdbc.query(sql, parametrosDeSalidas(entorno, desde, ahora), (rs, fila) -> new OcupacionDiaDto(
                rs.getObject("fecha_salida", LocalDate.class), null, null,
                rs.getInt("capacidad"), rs.getInt("vendidos")));
    }

    /**
     * Ocupación por día y ruta, solo de las rutas que vendieron algún pasaje en esas fechas (así la respuesta no
     * trae las 140 rutas de la red). Las agencias duplicadas de una ciudad se unen porque se agrupa por nombre.
     */
    public List<OcupacionDiaDto> ocupacionRutas(String entorno, LocalDate desde, LocalDateTime ahora) {
        String sql = """
                SELECT t.fecha_salida, t.origen, t.destino, t.capacidad, t.vendidos
                FROM (SELECT s.fecha_salida, s.origen, s.destino,
                             SUM(s.capacidad) AS capacidad,
                             SUM(s.vendidos) AS vendidos,
                             SUM(SUM(s.vendidos)) OVER (PARTITION BY s.origen, s.destino) AS vendidos_ruta
                      FROM (%s) s
                      WHERE s.fecha_salida >= :desde AND s.salida <= :ahora
                      GROUP BY s.fecha_salida, s.origen, s.destino) t
                WHERE t.vendidos_ruta > 0
                ORDER BY t.fecha_salida, t.origen, t.destino
                """.formatted(SQL_SALIDAS);
        return jdbc.query(sql, parametrosDeSalidas(entorno, desde, ahora), (rs, fila) -> new OcupacionDiaDto(
                rs.getObject("fecha_salida", LocalDate.class), rs.getString("origen"), rs.getString("destino"),
                rs.getInt("capacidad"), rs.getInt("vendidos")));
    }

    /** Salidas entre ahora y el límite con menos del porcentaje mínimo de asientos vendidos, de la más cercana a la más lejana. */
    public List<SalidaRiesgoDto> salidasConBajaVenta(String entorno, LocalDateTime ahora, LocalDateTime limite,
            int porcentajeMinimo) {
        String sql = """
                SELECT s.origen, s.destino, s.salida, s.capacidad, s.vendidos
                FROM (%s) s
                WHERE s.salida > :ahora AND s.salida <= :limite
                  AND s.vendidos * 100 < s.capacidad * :porcentajeMinimo
                ORDER BY s.salida, s.origen
                """.formatted(SQL_SALIDAS);
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("entorno", entorno);
        parametros.put("ahora", ahora);
        parametros.put("limite", limite);
        parametros.put("porcentajeMinimo", porcentajeMinimo);
        return jdbc.query(sql, parametros, (rs, fila) -> new SalidaRiesgoDto(
                rs.getString("origen"), rs.getString("destino"), rs.getTimestamp("salida").toLocalDateTime(),
                rs.getInt("capacidad"), rs.getInt("vendidos")));
    }

    /**
     * Junta los nombres de métodos de pago de la base ("Culqi - Yape", "Yape DEMO", "Tarjeta DEMO"...) en los
     * nombres que ve el gerente: Tarjeta, Yape, Efectivo, Transferencia u Otro.
     */
    static String metodoVisible(String nombre) {
        String texto = nombre == null ? "" : nombre.toLowerCase();
        if (texto.contains("yape")) {
            return "Yape";
        }
        if (texto.contains("tarjeta")) {
            return "Tarjeta";
        }
        if (texto.contains("efectivo")) {
            return "Efectivo";
        }
        if (texto.contains("transferencia")) {
            return "Transferencia";
        }
        return "Otro";
    }

    private static IncidenciaDto incidencia(ResultSet rs, String tipo) throws SQLException {
        return new IncidenciaDto(tipo, rs.getString("canal"), rs.getObject("fecha", LocalDate.class),
                rs.getBigDecimal("monto"));
    }

    /** Parámetros para filtrar por fecha: se compara con el inicio del día siguiente para incluir todo el último día. */
    private static Map<String, Object> parametrosDeRango(String entorno, LocalDate desde, LocalDate hasta) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("entorno", entorno);
        parametros.put("desde", desde.atStartOfDay());
        parametros.put("diaSiguienteAlHasta", hasta.plusDays(1).atStartOfDay());
        return parametros;
    }

    private static Map<String, Object> parametrosDeSalidas(String entorno, LocalDate desde, LocalDateTime ahora) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("entorno", entorno);
        parametros.put("desde", desde);
        parametros.put("ahora", ahora);
        return parametros;
    }

    private static String textoODefecto(String texto, String porDefecto) {
        return texto == null || texto.isBlank() ? porDefecto : texto;
    }
}
