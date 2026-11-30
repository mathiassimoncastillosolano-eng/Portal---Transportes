package com.transportes.ventas.servicios;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.pagos.entidades.AuditoriaPago;
import com.transportes.pagos.entidades.MetodoPago;
import com.transportes.pagos.entidades.Pago;
import com.transportes.pagos.entidades.Venta;
import com.transportes.pagos.repositorios.AuditoriaPagoRepositorio;
import com.transportes.pagos.repositorios.MetodoPagoRepositorio;
import com.transportes.pagos.repositorios.PagoRepositorio;
import com.transportes.pagos.repositorios.VentaRepositorio;
import com.transportes.postergacion.reglas.MetodoPagoAgencia;
import com.transportes.ventas.dto.EstadoPagoVentaDto;
import com.transportes.ventas.dto.IntentoPagoVentaDto;
import com.transportes.ventas.dto.RegistrarPagoVentaRequest;
import com.transportes.ventas.dto.ResultadoPagoVentaDto;
import com.transportes.ventas.excepciones.VentaRechazadaException;
import com.transportes.viajes.repositorios.ViajeAsientoRepositorio;

/**
 * Pago de una venta de agencia (HU-05). Cada intento queda en auditoria_pago (concepto VENTA).
 * Solo el intento aprobado crea el registro en pago y deja la venta PAGADA. Un rechazo libera los asientos.
 */
@Service
public class PagoVentaAgenciaServicio {

    private final VentaAgenciaServicio ventasServicio;
    private final VentaRepositorio ventas;
    private final PagoRepositorio pagos;
    private final AuditoriaPagoRepositorio auditoria;
    private final MetodoPagoRepositorio metodos;
    private final ViajeAsientoRepositorio asientos;
    private final Clock reloj;

    public PagoVentaAgenciaServicio(VentaAgenciaServicio ventasServicio, VentaRepositorio ventas,
                                    PagoRepositorio pagos, AuditoriaPagoRepositorio auditoria,
                                    MetodoPagoRepositorio metodos, ViajeAsientoRepositorio asientos,
                                    Clock relojNegocio) {
        this.ventasServicio = ventasServicio;
        this.ventas = ventas;
        this.pagos = pagos;
        this.auditoria = auditoria;
        this.metodos = metodos;
        this.asientos = asientos;
        this.reloj = relojNegocio;
    }

    @Transactional
    public ResultadoPagoVentaDto registrarPago(int idUsuarioAgente, int idVenta, RegistrarPagoVentaRequest solicitud) {
        int idEmpleado = ventasServicio.idEmpleadoActivo(idUsuarioAgente);
        asientos.bloquearSesion("venta-pago:" + idVenta); // un pago a la vez por venta

        // Mismo intento reenviado (doble clic): se responde lo ya registrado, sin cobrar otra vez.
        Optional<AuditoriaPago> repetido = auditoria.findByClaveIdempotencia(solicitud.claveIdempotencia());
        if (repetido.isPresent()) {
            if (!repetido.get().getIdVenta().equals(idVenta)) {
                throw new VentaRechazadaException(VentaRechazadaException.CLAVE_REUTILIZADA,
                        "Esa clave de intento ya se usó en otra venta.");
            }
            return respuestaDe(repetido.get(), ventaDe(idVenta));
        }

        Venta venta = ventaDe(idVenta);
        if (Venta.ESTADO_PAGADA.equals(venta.getEstadoVenta())) {
            throw new VentaRechazadaException(VentaRechazadaException.VENTA_YA_PAGADA,
                    "Esta venta ya está pagada. No se puede registrar otro pago.");
        }
        if (!Venta.ESTADO_PENDIENTE_PAGO.equals(venta.getEstadoVenta())) {
            throw new VentaRechazadaException(VentaRechazadaException.VENTA_NO_PAGABLE,
                    "Solo se puede registrar un pago sobre una venta pendiente de pago.");
        }

        MetodoPagoAgencia metodo = MetodoPagoAgencia.valueOf(solicitud.metodo());
        String resultado = resultadoDelPago(metodo, solicitud.resultado());
        String codigoPos = codigoDelPos(metodo, resultado, solicitud.numeroOperacion());
        BigDecimal monto = venta.getMontoTotal(); // lo fija el servidor, nunca el navegador
        LocalDateTime ahora = LocalDateTime.now(reloj);

        AuditoriaPago intento = new AuditoriaPago();
        intento.setIdVenta(idVenta);
        intento.setConcepto(AuditoriaPago.CONCEPTO_VENTA);
        intento.setIdMetodoPago(idMetodoEnCatalogo(metodo));
        intento.setMonto(monto);
        intento.setResultado(resultado);
        intento.setNumeroOperacion(codigoPos);
        intento.setClaveIdempotencia(solicitud.claveIdempotencia());
        intento.setIdEmpleado(idEmpleado);
        intento.setFechaIntento(ahora);

        if (!intento.estaAprobado()) {
            auditoria.save(intento);
            boolean liberados = ventasServicio.liberarAsientos(venta);
            return new ResultadoPagoVentaDto(false, resultado, metodo.name(), monto, venta.getEstadoVenta(),
                    "El pago con " + metodo.nombreEnCatalogo() + " fue rechazado. La venta sigue pendiente de pago "
                    + "y los asientos quedaron liberados. Puede registrar un nuevo intento si siguen disponibles.",
                    liberados);
        }

        // Aprobado: si un rechazo liberó los asientos, se vuelven a ocupar. Todo o nada.
        ventasServicio.reocuparAsientos(venta);

        Pago pago = new Pago();
        pago.setIdVenta(idVenta);
        pago.setIdMetodoPago(intento.getIdMetodoPago());
        pago.setMonto(monto);
        pago.setFechaPago(ahora);
        pago.setFechaCreacion(ahora);
        pago.setEstadoPago(Pago.ESTADO_APROBADO);
        pagos.saveAndFlush(pago);

        venta.setEstadoVenta(Venta.ESTADO_PAGADA);
        venta.setDatosPasajeros(null); // ya quedaron en pasajero y pasaje
        ventas.saveAndFlush(venta);
        auditoria.save(intento);

        return new ResultadoPagoVentaDto(true, resultado, metodo.name(), monto, Venta.ESTADO_PAGADA,
                "Pago aprobado. La venta quedó pagada: entregue los boletos al cliente.", false);
    }

    /** Estado de pago e intentos de una venta, del SE o del Portal. */
    @Transactional(readOnly = true)
    public EstadoPagoVentaDto estadoDePago(int idVenta) {
        Venta venta = ventaDe(idVenta);
        List<AuditoriaPago> filas =
                auditoria.findByIdVentaAndConceptoOrderByIdAuditoriaPago(idVenta, AuditoriaPago.CONCEPTO_VENTA);
        List<IntentoPagoVentaDto> intentos = new ArrayList<>();
        int numero = 1;
        for (AuditoriaPago f : filas) {
            intentos.add(new IntentoPagoVentaDto(numero++, nombreDelMetodo(f.getIdMetodoPago()), f.getMonto(),
                    f.getResultado(), f.getNumeroOperacion(), f.getFechaIntento(), f.getIdEmpleado()));
        }
        Optional<Pago> pago = pagos.findByIdVenta(idVenta);
        // Ventas del Portal: su pago aprobado está en la tabla pago, no en auditoria_pago.
        if (filas.isEmpty() && pago.isPresent()) {
            Pago p = pago.get();
            intentos.add(new IntentoPagoVentaDto(1, nombreDelMetodo(p.getIdMetodoPago()), p.getMonto(),
                    p.getEstadoPago(), null, p.getFechaPago(), null));
        }
        String estadoPago = pago.isPresent() ? Pago.ESTADO_APROBADO
                : filas.isEmpty() ? "SIN_PAGO" : filas.get(filas.size() - 1).getResultado();
        return new EstadoPagoVentaDto(idVenta, VentaAgenciaServicio.codigoDe(idVenta), venta.getCanal(),
                venta.getEstadoVenta(), estadoPago, venta.getMontoTotal(), intentos);
    }

    private Venta ventaDe(int idVenta) {
        return ventas.findById(idVenta).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la venta indicada."));
    }

    private String resultadoDelPago(MetodoPagoAgencia metodo, String resultadoDelPos) {
        if (metodo.siempreAprobado()) {
            return AuditoriaPago.RESULTADO_APROBADO; // el efectivo se recibe en mano
        }
        if (resultadoDelPos == null) {
            throw new VentaRechazadaException(VentaRechazadaException.FALTA_RESULTADO,
                    "Indique si el pago con " + metodo.nombreEnCatalogo() + " fue aprobado o rechazado.");
        }
        return resultadoDelPos;
    }

    // Yape y tarjeta pasan por el POS: siempre se guarda su código (de operación si se aprobó, de error si no).
    private String codigoDelPos(MetodoPagoAgencia metodo, String resultado, String codigoIngresado) {
        if (metodo == MetodoPagoAgencia.EFECTIVO) {
            return null;
        }
        String codigo = codigoIngresado == null || codigoIngresado.isBlank() ? null : codigoIngresado.trim();
        if (codigo == null) {
            String cual = AuditoriaPago.RESULTADO_APROBADO.equals(resultado) ? "de operación" : "de error";
            throw new VentaRechazadaException(VentaRechazadaException.FALTA_CODIGO_POS,
                    "Ingrese el código " + cual + " que muestra el POS.");
        }
        return codigo;
    }

    private int idMetodoEnCatalogo(MetodoPagoAgencia metodo) {
        return metodos.findByNombreMetodoAndActivoTrue(metodo.nombreEnCatalogo())
                .map(MetodoPago::getIdMetodoPago)
                .orElseThrow(() -> new VentaRechazadaException(VentaRechazadaException.METODO_NO_HABILITADO,
                        "El método " + metodo.nombreEnCatalogo() + " no está habilitado. Use otro método."));
    }

    private String nombreDelMetodo(Integer idMetodoPago) {
        return metodos.findById(idMetodoPago).map(MetodoPago::getNombreMetodo).orElse("Desconocido");
    }

    private ResultadoPagoVentaDto respuestaDe(AuditoriaPago intento, Venta venta) {
        String metodo = nombreDelMetodo(intento.getIdMetodoPago());
        if (intento.estaAprobado()) {
            return new ResultadoPagoVentaDto(true, intento.getResultado(), metodo, intento.getMonto(),
                    venta.getEstadoVenta(), "Este pago ya se había registrado. No se cobró otra vez.", false);
        }
        return new ResultadoPagoVentaDto(false, intento.getResultado(), metodo, intento.getMonto(),
                venta.getEstadoVenta(),
                "Este intento ya se había registrado como rechazado. Para reintentar, registre un nuevo intento.", false);
    }
}