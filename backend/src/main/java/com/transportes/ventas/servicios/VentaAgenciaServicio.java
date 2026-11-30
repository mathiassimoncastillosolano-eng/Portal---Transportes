package com.transportes.ventas.servicios;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.buses.servicios.AsientoServicio;
import com.transportes.empleados.entidades.Empleado;
import com.transportes.empleados.servicios.EmpleadoService;
import com.transportes.pagos.configuracion.CredencialesCulqi;
import com.transportes.pagos.entidades.Pasaje;
import com.transportes.pagos.entidades.Venta;
import com.transportes.pagos.repositorios.PasajeRepositorio;
import com.transportes.pagos.repositorios.VentaRepositorio;
import com.transportes.pagos.servicios.DatosPasajerosJson;
import com.transportes.ventas.dto.CrearVentaRequest;
import com.transportes.ventas.dto.PasajeVentaDto;
import com.transportes.ventas.dto.VentaRegistradaDto;
import com.transportes.ventas.excepciones.VentaRechazadaException;
import com.transportes.viajes.dto.PasajeroAsientoRequest;
import com.transportes.viajes.entidades.Pasajero;
import com.transportes.viajes.entidades.ViajeAsiento;
import com.transportes.viajes.eventos.AsientoCambiadoEvento;
import com.transportes.viajes.excepciones.SesionExpiradaException;
import com.transportes.viajes.excepciones.SesionInvalidaException;
import com.transportes.viajes.repositorios.PasajeroRepositorio;
import com.transportes.viajes.repositorios.ViajeAsientoRepositorio;
import com.transportes.viajes.servicios.TokenSesionServicio;
import com.transportes.viajes.servicios.TokenSesionServicio.SesionReserva;
import com.transportes.viajes.servicios.ValidadorPasajero;
import com.transportes.viajes.servicios.ValidadorReservaViaje;
import com.transportes.viajes.servicios.ViajeAsientoServicio;
import com.transportes.viajes.servicios.ViajeAsientoServicio.AsientoOcupado;

/**
 * Venta de pasajes desde el Sistema Empresarial (HU-05). Registra en una sola transacción la venta
 * PENDIENTE_PAGO con un pasaje por asiento y ocupa los asientos. También libera y vuelve a ocupar
 * los asientos de una venta cuando un pago se rechaza o se reintenta.
 */
@Service
public class VentaAgenciaServicio {

    private static final Logger log = LoggerFactory.getLogger(VentaAgenciaServicio.class);

    private final VentaRepositorio ventas;
    private final PasajeRepositorio pasajes;
    private final PasajeroRepositorio pasajeros;
    private final ViajeAsientoRepositorio asientos;
    private final ViajeAsientoServicio asientosServicio;
    private final AsientoServicio fisicos;
    private final TokenSesionServicio tokens;
    private final ValidadorReservaViaje validadorReserva;
    private final EmpleadoService empleados;
    private final DatosPasajerosJson datosJson;
    private final CredencialesCulqi credenciales;
    private final ApplicationEventPublisher publicador;
    private final Clock reloj;

    public VentaAgenciaServicio(VentaRepositorio ventas, PasajeRepositorio pasajes, PasajeroRepositorio pasajeros,
                                ViajeAsientoRepositorio asientos, ViajeAsientoServicio asientosServicio,
                                AsientoServicio fisicos, TokenSesionServicio tokens,
                                ValidadorReservaViaje validadorReserva, EmpleadoService empleados,
                                DatosPasajerosJson datosJson, CredencialesCulqi credenciales,
                                ApplicationEventPublisher publicador, Clock relojNegocio) {
        this.ventas = ventas;
        this.pasajes = pasajes;
        this.pasajeros = pasajeros;
        this.asientos = asientos;
        this.asientosServicio = asientosServicio;
        this.fisicos = fisicos;
        this.tokens = tokens;
        this.validadorReserva = validadorReserva;
        this.empleados = empleados;
        this.datosJson = datosJson;
        this.credenciales = credenciales;
        this.publicador = publicador;
        this.reloj = relojNegocio;
    }

    /** Todo o nada: si algo falla, no quedan venta, pasajes ni asientos ocupados. */
    @Transactional
    public VentaRegistradaDto registrar(int idUsuarioAgente, CrearVentaRequest solicitud) {
        int idEmpleado = idEmpleadoActivo(idUsuarioAgente);

        // Doble clic: mismo candado y misma clave, entonces se devuelve la venta ya registrada.
        asientos.bloquearSesion("venta-se:" + solicitud.claveIdempotencia());
        Optional<Venta> previa = ventas.findByClaveIdempotencia(solicitud.claveIdempotencia());
        if (previa.isPresent()) {
            return resumen(previa.get(), true);
        }

        SesionReserva sesion = validarSesion(solicitud.tokenSesion(), solicitud.idViaje());
        validadorReserva.exigirReservable(solicitud.idViaje()); // no salió y faltan 20 min o más

        List<PasajeroAsientoRequest> lista = solicitud.pasajeros().stream()
                .filter(Objects::nonNull).map(ValidadorPasajero::normalizar).toList();
        validarPasajeros(lista);
        // Vuelve a verificar que los asientos sigan reservados por esta sesión; si no, avisa cuáles.
        exigirAsientosReservados(solicitud.idViaje(), sesion.idSesion(), lista);

        List<AsientoOcupado> ocupados =
                asientosServicio.ocuparAsientosDeSesion(solicitud.idViaje(), sesion.idSesion(), lista);
        BigDecimal total = ocupados.stream().map(AsientoOcupado::precio).reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime ahora = LocalDateTime.now(reloj);
        Venta venta = new Venta();
        venta.setIdUsuario(null); // el comprador no es un usuario del Portal
        venta.setFechaVenta(ahora);
        venta.setFechaCreacion(ahora);
        venta.setMontoTotal(total);
        venta.setEstadoVenta(Venta.ESTADO_PENDIENTE_PAGO);
        venta.setEntorno(credenciales.entorno());
        venta.setCanal(Venta.CANAL_SE);
        venta.setIdEmpleado(idEmpleado);
        venta.setClaveIdempotencia(solicitud.claveIdempotencia());
        venta.setIdViaje(solicitud.idViaje());
        venta.setDatosPasajeros(datosJson.escribir(lista));
        venta = ventas.saveAndFlush(venta);

        for (AsientoOcupado o : ocupados) {
            Pasaje pasaje = new Pasaje();
            pasaje.setIdVenta(venta.getIdVenta());
            pasaje.setIdPasajero(o.idPasajero());
            pasaje.setIdViajeAsiento(o.idViajeAsiento());
            pasaje.setPrecio(o.precio());
            pasaje.setFechaCreacion(ahora);
            pasajes.save(pasaje);
        }
        pasajes.flush();

        log.info("Venta de agencia registrada: venta={}, empleado={}, viaje={}, pasajes={}, total={}",
                venta.getIdVenta(), idEmpleado, solicitud.idViaje(), ocupados.size(), total);
        return resumen(venta, false);
    }

    /** Rechazo de un pago: los asientos vuelven a DISPONIBLE y se borran los pasajes provisionales. */
    public boolean liberarAsientos(Venta venta) {
        List<Pasaje> actuales = pasajes.findByIdVentaOrderByIdPasaje(venta.getIdVenta());
        if (actuales.isEmpty()) {
            return false;
        }
        List<ViajeAsiento> afectados = actuales.stream()
                .map(p -> asientos.findById(p.getIdViajeAsiento()).orElseThrow()).toList();
        pasajes.eliminarDeVenta(venta.getIdVenta());
        asientos.liberarOcupados(afectados.stream().map(ViajeAsiento::getIdViajeAsiento).toList());
        afectados.forEach(va -> publicador.publishEvent(
                new AsientoCambiadoEvento(va.getIdViaje().longValue(), va.getIdAsiento(), "disponible")));
        log.info("Asientos liberados por pago rechazado: venta={}, asientos={}", venta.getIdVenta(), afectados.size());
        return true;
    }

    /**
     * Pago aprobado en un reintento: si un rechazo previo liberó los asientos, se vuelven a ocupar.
     * Si alguno ya se vendió, se lanza el error (el llamador revierte todo) y se indica cuáles.
     */
    public void reocuparAsientos(Venta venta) {
        if (!pasajes.findByIdVentaOrderByIdPasaje(venta.getIdVenta()).isEmpty()) {
            return; // siguen ocupados: es el primer intento
        }
        List<PasajeroAsientoRequest> lista = datosJson.leer(venta.getDatosPasajeros());
        if (lista.isEmpty() || venta.getIdViaje() == null) {
            throw new VentaRechazadaException(VentaRechazadaException.ASIENTOS_NO_DISPONIBLES,
                    "La venta ya no conserva sus asientos. Registre la venta otra vez.");
        }
        validadorReserva.exigirReservable(venta.getIdViaje());
        int idViaje = Math.toIntExact(venta.getIdViaje());
        LocalDateTime ahora = LocalDateTime.now(reloj);

        List<String> perdidos = new ArrayList<>();
        List<ViajeAsiento> tomados = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (PasajeroAsientoRequest p : lista) {
            ViajeAsiento va = asientos.findByIdViajeAndIdAsiento(idViaje, p.idAsiento()).orElse(null);
            Pasajero pasajero = pasajeros
                    .findByTipoDocumentoAndNumeroDocumento(p.tipoDocumento(), p.numeroDocumento()).orElse(null);
            if (va == null || pasajero == null || asientos.ocuparSiDisponible(va.getIdViajeAsiento(),
                    pasajero.getIdPasajero()) == 0) {
                perdidos.add(numeroDe(p.idAsiento()));
                continue;
            }
            Pasaje pasaje = new Pasaje();
            pasaje.setIdVenta(venta.getIdVenta());
            pasaje.setIdPasajero(pasajero.getIdPasajero());
            pasaje.setIdViajeAsiento(va.getIdViajeAsiento());
            pasaje.setPrecio(va.getPrecio());
            pasaje.setFechaCreacion(ahora);
            pasajes.save(pasaje);
            tomados.add(va);
            total = total.add(va.getPrecio());
        }
        if (!perdidos.isEmpty()) {
            throw new VentaRechazadaException(VentaRechazadaException.ASIENTOS_NO_DISPONIBLES,
                    "Estos asientos ya no están disponibles: " + String.join(", ", perdidos)
                    + ". El pago no se registró: si ya cobró, devuelva el dinero al cliente.");
        }
        if (total.compareTo(venta.getMontoTotal()) != 0) {
            throw new VentaRechazadaException(VentaRechazadaException.PRECIO_CAMBIO,
                    "El precio de los asientos cambió desde que se registró la venta. Registre la venta otra vez.");
        }
        pasajes.flush();
        tomados.forEach(va -> publicador.publishEvent(
                new AsientoCambiadoEvento(va.getIdViaje().longValue(), va.getIdAsiento(), "ocupado")));
    }

    /** Resumen de la venta con sus pasajes (si los asientos fueron liberados, la lista va vacía). */
    @Transactional(readOnly = true)
    public VentaRegistradaDto resumen(Venta venta, boolean yaRegistrada) {
        List<PasajeVentaDto> items = pasajes.findByIdVentaOrderByIdPasaje(venta.getIdVenta()).stream().map(p -> {
            ViajeAsiento va = asientos.findById(p.getIdViajeAsiento()).orElseThrow();
            Pasajero pj = pasajeros.findById(p.getIdPasajero()).orElseThrow();
            return new PasajeVentaDto(p.getIdPasaje(), va.getIdAsiento(), numeroDe(va.getIdAsiento()),
                    (pj.getNombres() + " " + pj.getApellidos()).trim(), pj.getNumeroDocumento(), p.getPrecio());
        }).toList();
        return new VentaRegistradaDto(venta.getIdVenta(), codigoDe(venta.getIdVenta()), venta.getEstadoVenta(),
                venta.getMontoTotal(), yaRegistrada, !items.isEmpty(), items);
    }

    public int idEmpleadoActivo(int idUsuario) {
        return empleados.buscarEmpleadoActivo(idUsuario)
                .map(Empleado::getIdEmpleado)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Su cuenta no está registrada como personal de agencia activo."));
    }

    public static String codigoDe(int idVenta) {
        return String.format("RL-V-%06d", idVenta);
    }

    private SesionReserva validarSesion(String tokenSesion, Long idViaje) {
        try {
            return tokens.validar(tokenSesion, idViaje);
        } catch (SesionExpiradaException | SesionInvalidaException e) {
            throw new VentaRechazadaException(VentaRechazadaException.SESION_VENCIDA,
                    "La reserva temporal de los asientos venció. Vuelva a elegirlos; no se registró la venta.");
        }
    }

    private void validarPasajeros(List<PasajeroAsientoRequest> lista) {
        List<ValidadorPasajero.ErrorCampo> errores = ValidadorPasajero.validarLote(lista, LocalDate.now(reloj));
        if (!errores.isEmpty()) {
            throw new VentaRechazadaException(VentaRechazadaException.DATOS_PASAJEROS_INVALIDOS,
                    errores.get(0).mensaje(), HttpStatus.BAD_REQUEST);
        }
    }

    private void exigirAsientosReservados(Long idViaje, String idSesion, List<PasajeroAsientoRequest> lista) {
        Set<Integer> pedidos = new LinkedHashSet<>();
        for (PasajeroAsientoRequest p : lista) {
            if (p.idAsiento() == null || !pedidos.add(p.idAsiento())) {
                throw new VentaRechazadaException(VentaRechazadaException.DATOS_PASAJEROS_INVALIDOS,
                        "Cada asiento debe tener un solo pasajero.", HttpStatus.BAD_REQUEST);
            }
        }
        Set<Integer> propios = asientos.findByIdViajeAndTokenBloqueoAndEstadoViajeAsiento(
                        Math.toIntExact(idViaje), idSesion, "BLOQUEADO_TEMPORAL").stream()
                .map(ViajeAsiento::getIdAsiento).collect(Collectors.toSet());
        List<String> perdidos = pedidos.stream().filter(a -> !propios.contains(a)).map(this::numeroDe).toList();
        if (!perdidos.isEmpty()) {
            throw new VentaRechazadaException(VentaRechazadaException.ASIENTOS_NO_DISPONIBLES,
                    "Estos asientos ya no están disponibles: " + String.join(", ", perdidos)
                    + ". No se registró la venta; los datos ingresados se conservan.");
        }
        if (propios.size() != pedidos.size()) {
            throw new VentaRechazadaException(VentaRechazadaException.SELECCION_NO_COINCIDE,
                    "Los asientos reservados no coinciden con los pasajeros enviados.");
        }
    }

    private String numeroDe(Integer idAsiento) {
        try {
            return fisicos.obtenerPorId(idAsiento).numero();
        } catch (RuntimeException e) {
            return String.valueOf(idAsiento);
        }
    }
}