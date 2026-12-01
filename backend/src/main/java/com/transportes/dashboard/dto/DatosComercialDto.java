package com.transportes.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta de GET /api/dashboard/comercial: los hechos de los últimos días para las pantallas de Gerencia
 * (Resumen general, Ventas por canal y Rutas y ocupación). El frontend suma estos hechos según el período elegido.
 *
 * @param hoy                  fecha de hoy en Perú (último día de los datos)
 * @param desde                primer día de los datos
 * @param entorno              SANDBOX (compras de prueba) o PRODUCTION (dinero real)
 * @param pasajes              pasajes vendidos entre desde y hoy
 * @param incidencias          postergaciones, reembolsos y pagos fallidos entre desde y hoy
 * @param ocupacionRed         ocupación diaria de toda la red
 * @param ocupacionRutas       ocupación diaria de las rutas que tuvieron ventas
 * @param salidasEnRiesgo      las próximas salidas (72 h) con baja venta, de la más cercana a la más lejana
 * @param totalSalidasEnRiesgo cuántas salidas de las próximas 72 h tienen baja venta
 * @param ciudades             ciudades con agencia activa (opciones de los filtros de ciudad y sede), en orden
 */
public record DatosComercialDto(LocalDate hoy, LocalDate desde, String entorno, List<PasajeComercialDto> pasajes,
        List<IncidenciaDto> incidencias, List<OcupacionDiaDto> ocupacionRed, List<OcupacionDiaDto> ocupacionRutas,
        List<SalidaRiesgoDto> salidasEnRiesgo, int totalSalidasEnRiesgo, List<String> ciudades) {
}
