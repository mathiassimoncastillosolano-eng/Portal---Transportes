// === ventas/excepciones/ManejadorVentas.java
package com.transportes.ventas.excepciones;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.transportes.configuracion.excepciones.RespuestaError;
import com.transportes.ventas.controladores.VentaAgenciaControlador;

import jakarta.servlet.http.HttpServletRequest;

/** Convierte el rechazo de una venta o pago de agencia en una respuesta con el código en "detalles". */
@RestControllerAdvice(assignableTypes = VentaAgenciaControlador.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ManejadorVentas {

    @ExceptionHandler(VentaRechazadaException.class)
    public ResponseEntity<RespuestaError> manejarRechazo(VentaRechazadaException excepcion, HttpServletRequest request) {
        HttpStatus estado = HttpStatus.valueOf(excepcion.getStatusCode().value());
        RespuestaError cuerpo = new RespuestaError(estado.value(), estado.getReasonPhrase(),
                excepcion.getReason(), request.getRequestURI(), List.of(excepcion.getCodigo()));
        return ResponseEntity.status(estado).body(cuerpo);
    }
}