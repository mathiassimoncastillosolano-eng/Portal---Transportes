package com.transportes.ventas.controladores;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.security.servicios.UsuarioAutenticado;
import com.transportes.ventas.dto.CrearVentaRequest;
import com.transportes.ventas.dto.EstadoPagoVentaDto;
import com.transportes.ventas.dto.RegistrarPagoVentaRequest;
import com.transportes.ventas.dto.ResultadoPagoVentaDto;
import com.transportes.ventas.dto.VentaRegistradaDto;
import com.transportes.ventas.servicios.PagoVentaAgenciaServicio;
import com.transportes.ventas.servicios.VentaAgenciaServicio;

import jakarta.validation.Valid;

/** Venta y pago de pasajes en agencia (HU-05). La regla de seguridad exige rol AGENCIA en /api/ventas/**. */
@RestController
@RequestMapping("/api/ventas")
public class VentaAgenciaControlador {

    private final VentaAgenciaServicio ventas;
    private final PagoVentaAgenciaServicio pagos;

    public VentaAgenciaControlador(VentaAgenciaServicio ventas, PagoVentaAgenciaServicio pagos) {
        this.ventas = ventas;
        this.pagos = pagos;
    }

    /** 201 la primera vez; 200 si es el mismo envío repetido (no se duplica la venta). */
    @PostMapping
    public ResponseEntity<VentaRegistradaDto> registrar(@AuthenticationPrincipal UsuarioAutenticado agente,
                                                        @Valid @RequestBody CrearVentaRequest solicitud) {
        VentaRegistradaDto venta = ventas.registrar(idUsuarioDe(agente), solicitud);
        return ResponseEntity.status(venta.yaRegistrada() ? HttpStatus.OK : HttpStatus.CREATED).body(venta);
    }

    @PostMapping("/{idVenta}/pagos")
    public ResultadoPagoVentaDto registrarPago(@AuthenticationPrincipal UsuarioAutenticado agente,
                                               @PathVariable int idVenta,
                                               @Valid @RequestBody RegistrarPagoVentaRequest solicitud) {
        return pagos.registrarPago(idUsuarioDe(agente), idVenta, solicitud);
    }

    @GetMapping("/{idVenta}/pagos")
    public EstadoPagoVentaDto estadoDePago(@PathVariable int idVenta) {
        return pagos.estadoDePago(idVenta);
    }

    private static int idUsuarioDe(UsuarioAutenticado agente) {
        if (agente == null || agente.idUsuario() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Su sesión terminó. Inicie sesión nuevamente.");
        }
        return agente.idUsuario();
    }
}