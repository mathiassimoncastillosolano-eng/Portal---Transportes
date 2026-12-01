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
 * Una venta cuenta cuando está pagada, su cobro está aprobado y no fue reembolsada.
 *
 * Canal de venta (sin cambiar la base de datos): la tabla venta no guarda el canal, pero cada cobro hecho en el
 * mostrador del Sistema Empresarial queda en auditoria_pago con concepto VENTA, el resultado y el empleado que cobró.
 * Por eso:
 *   - AGENCIA = la venta tiene un cobro VENTA aprobado en auditoria_pago (de ahí salen el empleado y su sede).
 *   - WEB     = todas las demás (el Portal cobra con Culqi y guarda el pago en la tabla pago).
 * Mientras el Sistema Empresarial no registre ventas de mostrador, todas salen como WEB.
 */
@Repository
public class DashboardComercialRepositorio {

    /**
     * Cobros de una venta (alias ve = venta): pg = pago del Portal; ap = cobro aprobado en el mostrador.
     * Hay como máximo uno de cada uno: pago tiene id_venta único y la base tiene el índice único
     * uq_auditoria_pago_venta_aprobada (un solo cobro VENTA aprobado por venta).
     */
    private static final String JOIN_COBROS = """
            LEFT JOIN pago pg ON pg.id_venta = ve.id_venta
            LEFT JOIN auditoria_pago ap ON ap.id_venta = ve.id_venta
                                       AND ap.concepto = 'VENTA'
                                       AND UPPER(ap.resultado) = 'APROBADO'
            """;

    /** Reglas que debe cumplir una venta para contar (usa los alias ve, pg y ap). */
    private static final String VENTA_VALIDA = """
            ve.entorno = :entorno
              AND UPPER(ve.estado_venta) = 'PAGADA'
              AND (UPPER(pg.estado_pago) = 'APROBADO' OR ap.id_auditoria_pago IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM operacion_pago op
                              WHERE op.id_venta = ve.id_venta AND UPPER(op.estado) = 'REEMBOLSADO')
            """;

    /** Pasajes vendidos del período, con su canal, ruta, servicio, método de pago y (en agencia) quién vendió. */
    private static final String SQL_PASAJES = """
            SELECT ve.id_venta,
                   CASE WHEN ap.id_auditoria_pago IS NOT NULL THEN 'AGENCIA' ELSE 'WEB' END AS canal,
                   ve.fecha_venta,
                   pa.precio,
                   uo.nombre AS origen,
                   ud.nombre AS destino,
                   tb.nombre_tipo AS servicio,
                   COALESCE(mpa.nombre_metodo, mp.nombre_metodo) AS metodo,
                   (v.fecha_salida + v.hora_salida) AS salida,
                   v.id_viaje,
                   ap.id_empleado,
                   us.nombres AS vendedor_nombres,
                   us.apellidos AS vendedor_apellidos,
                   usede.nombre AS sede
            FROM pasaje pa
            JOIN venta ve ON ve.id_venta = pa.id_venta
            %s
            LEFT JOIN metodo_pago mp ON mp.id_metodo_pago = pg.id_metodo_pago
            LEFT JOIN metodo_pago mpa ON mpa.id_metodo_pago = ap.id_metodo_pago
            LEFT JOIN empleado em ON em.id_empleado = ap.id_empleado
            LEFT JOIN usuario us ON us.id_usuario = em.id_usuario
            LEFT JOIN agencia asede ON asede.id_agencia = em.id_agencia
            LEFT JOIN ubicacion usede ON usede.id_ubicacion = asede.id_ubicacion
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
            """.formatted(JOIN_COBROS, VENTA_VALIDA);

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
                       %s
                       JOIN viaje_asiento va ON va.id_viaje_asiento = pa.id_viaje_asiento
                       WHERE %s
                       GROUP BY va.id_viaje) vv ON vv.id_viaje = v.id_viaje
            WHERE UPPER(v.estado_viaje) <> 'CANCELADO'
            """.formatted(JOIN_COBROS, VENTA_VALIDA);

    private final NamedParameterJdbcTemplate jdbc;

    public DashboardComercialRepositorio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ciudades con las que trabaja la empresa: cada ciudad activa que tiene al menos una agencia activa (una agencia
     * del Sistema Empresarial). Son las opciones de los filtros "Ciudad de origen" y "Sede", aunque no tengan ventas.
     * DISTINCT junta las ciudades con dos agencias (Lima, Trujillo...).
     */
    public List<String> ciudades() {
        String sql = """
                SELECT DISTINCT u.nombre
                FROM ubicacion u
                JOIN agencia a ON a.id_ubicacion = u.id_ubicacion
                WHERE u.activa = true AND a.activa = true
                ORDER BY u.nombre
                """;
        return jdbc.query(sql, (rs, fila) -> rs.getString("nombre"));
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
                rs.getLong("id_viaje"),
                numeroONulo(rs, "id_empleado"),
                nombreCompleto(rs.getString("vendedor_nombres"), rs.getString("vendedor_apellidos")),
                rs.getString("sede")));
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

    /** Cobros de mostrador rechazados (auditoria_pago con concepto VENTA). Son pagos fallidos del canal agencia. */
    public List<IncidenciaDto> cobrosRechazadosEnAgencia(String entorno, LocalDate desde, LocalDate hasta) {
        String sql = """
                SELECT CAST(ap.fecha_intento AS DATE) AS fecha,
                       'AGENCIA' AS canal,
                       ap.monto
                FROM auditoria_pago ap
                JOIN venta ve ON ve.id_venta = ap.id_venta
                WHERE ve.entorno = :entorno
                  AND ap.concepto = 'VENTA'
                  AND UPPER(ap.resultado) = 'RECHAZADO'
                  AND ap.fecha_intento >= :desde
                  AND ap.fecha_intento < :diaSiguienteAlHasta
                ORDER BY ap.fecha_intento
                """;
        return jdbc.query(sql, parametrosDeRango(entorno, desde, hasta),
                (rs, fila) -> incidencia(rs, IncidenciaDto.PAGO_FALLIDO));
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

    /**
     * Lee una columna numérica que puede venir vacía (NULL). Se usa getInt + wasNull porque el driver de PostgreSQL
     * no convierte bien algunas columnas con getObject(..., Integer.class).
     */
    private static Integer numeroONulo(ResultSet rs, String columna) throws SQLException {
        int valor = rs.getInt(columna);
        return rs.wasNull() ? null : valor;
    }

    /** "Lucía" + "Ramos" → "Lucía Ramos"; null si la venta no tiene vendedor (ventas web). */
    private static String nombreCompleto(String nombres, String apellidos) {
        if (nombres == null && apellidos == null) {
            return null;
        }
        return ((nombres == null ? "" : nombres) + " " + (apellidos == null ? "" : apellidos)).trim();
    }

    private static String textoODefecto(String texto, String porDefecto) {
        return texto == null || texto.isBlank() ? porDefecto : texto;
    }
}
