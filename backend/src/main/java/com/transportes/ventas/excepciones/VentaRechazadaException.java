// === ventas/excepciones/VentaRechazadaException.java
package com.transportes.ventas.excepciones;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Rechazo de una operación de venta o pago de agencia. Lleva un código en "detalles" para el frontend. */
public class VentaRechazadaException extends ResponseStatusException {

    public static final String ASIENTOS_NO_DISPONIBLES = "ASIENTOS_NO_DISPONIBLES";
    public static final String SELECCION_NO_COINCIDE = "SELECCION_NO_COINCIDE";
    public static final String SESION_VENCIDA = "SESION_VENCIDA";
    public static final String DATOS_PASAJEROS_INVALIDOS = "DATOS_PASAJEROS_INVALIDOS";
    public static final String VENTA_YA_PAGADA = "VENTA_YA_PAGADA";
    public static final String VENTA_NO_PAGABLE = "VENTA_NO_PAGABLE";
    public static final String CLAVE_REUTILIZADA = "CLAVE_REUTILIZADA";
    public static final String METODO_NO_HABILITADO = "METODO_NO_HABILITADO";
    public static final String FALTA_RESULTADO = "FALTA_RESULTADO";
    public static final String FALTA_CODIGO_POS = "FALTA_CODIGO_POS";
    public static final String PRECIO_CAMBIO = "PRECIO_CAMBIO";

    private final String codigo;

    public VentaRechazadaException(String codigo, String motivo) {
        this(codigo, motivo, HttpStatus.CONFLICT);
    }

    public VentaRechazadaException(String codigo, String motivo, HttpStatus estado) {
        super(estado, motivo);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}