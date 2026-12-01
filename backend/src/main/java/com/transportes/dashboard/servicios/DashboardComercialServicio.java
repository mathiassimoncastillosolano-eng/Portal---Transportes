package com.transportes.dashboard.servicios;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.dashboard.dto.DatosComercialDto;
import com.transportes.dashboard.dto.IncidenciaDto;
import com.transportes.dashboard.dto.SalidaRiesgoDto;
import com.transportes.dashboard.repositorios.DashboardComercialRepositorio;
import com.transportes.pagos.entidades.EntornoPago;

/**
 * Arma los datos de las pantallas de Gerencia del Sistema Empresarial.
 *
 * Devuelve los últimos 180 días: así el frontend puede mostrar 7, 30 o 90 días y compararlos con el período
 * anterior de igual duración sin volver a llamar al backend. Las sumas las hace el frontend.
 */
@Service
public class DashboardComercialServicio {

    /** 90 días (el período más largo) + otros 90 para compararlos. */
    static final int DIAS_DE_HISTORIA = 180;
    /** Una salida tiene baja venta si vendió menos de este porcentaje de sus asientos. */
    static final int PORCENTAJE_BAJA_VENTA = 40;
    /** Cuántas horas hacia adelante se revisan las próximas salidas. */
    static final int HORAS_PROXIMAS_SALIDAS = 72;
    /** Cuántas salidas con baja venta se envían como ejemplo (el total se envía aparte). */
    static final int SALIDAS_A_MOSTRAR = 3;

    private final DashboardComercialRepositorio repositorio;
    private final Clock reloj;

    public DashboardComercialServicio(DashboardComercialRepositorio repositorio, Clock relojNegocio) {
        this.repositorio = repositorio;
        this.reloj = relojNegocio;
    }

    @Transactional(readOnly = true)
    public DatosComercialDto obtener(String entorno) {
        String entornoValido = entornoValido(entorno);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        LocalDate hoy = ahora.toLocalDate();
        LocalDate desde = hoy.minusDays(DIAS_DE_HISTORIA - 1);

        // Las incidencias vienen de varias tablas; se juntan y se ordenan por fecha.
        List<IncidenciaDto> incidencias = new ArrayList<>(repositorio.postergaciones(entornoValido, desde, hoy));
        incidencias.addAll(repositorio.pagosConProblema(entornoValido, desde, hoy));
        incidencias.addAll(repositorio.cobrosRechazadosEnAgencia(entornoValido, desde, hoy));
        incidencias.sort(Comparator.comparing(IncidenciaDto::fecha));

        List<SalidaRiesgoDto> enRiesgo = repositorio.salidasConBajaVenta(entornoValido, ahora,
                ahora.plusHours(HORAS_PROXIMAS_SALIDAS), PORCENTAJE_BAJA_VENTA);

        return new DatosComercialDto(
                hoy,
                desde,
                entornoValido,
                repositorio.pasajes(entornoValido, desde, hoy),
                incidencias,
                repositorio.ocupacionRed(entornoValido, desde, ahora),
                repositorio.ocupacionRutas(entornoValido, desde, ahora),
                enRiesgo.subList(0, Math.min(SALIDAS_A_MOSTRAR, enRiesgo.size())),
                enRiesgo.size(),
                repositorio.ciudades());
    }

    /** SANDBOX (ventas de prueba) o PRODUCTION (ventas reales). Si no se indica, se usa PRODUCTION. */
    private static String entornoValido(String entorno) {
        if (entorno == null || entorno.isBlank()) {
            return EntornoPago.PRODUCTION.name();
        }
        EntornoPago valor = EntornoPago.desde(entorno);
        if (valor == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El entorno debe ser SANDBOX o PRODUCTION.");
        }
        return valor.name();
    }
}
