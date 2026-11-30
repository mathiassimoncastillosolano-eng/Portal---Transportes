package com.transportes.pagos.entidades;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Entidad JPA de la tabla venta (la compra). Solo se crea cuando el pago está aprobado y verificado. */
@Entity
@Table(name = "venta")
@Getter
@Setter
@NoArgsConstructor
public class Venta {

    public static final String ESTADO_PAGADA = "PAGADA";
    public static final String ESTADO_PENDIENTE_PAGO = "PENDIENTE_PAGO";
    public static final String CANAL_PORTAL = "PORTAL";
    public static final String CANAL_SE = "SE";

    // ... (campos existentes) ...

    /** De dónde salió la venta: PORTAL o SE. El Portal no lo toca y queda con el valor por defecto. */
    @Column(name = "canal", nullable = false, length = 10)
    private String canal = CANAL_PORTAL;

    /** Agente que vendió (solo ventas del SE). */
    @Column(name = "id_empleado")
    private Integer idEmpleado;

    /** Clave única del envío: evita ventas duplicadas al confirmar dos veces. */
    @Column(name = "clave_idempotencia", length = 64)
    private String claveIdempotencia;

    /** Viaje de una venta de agencia pendiente (sirve para reintentar tras un rechazo). */
    @Column(name = "id_viaje")
    private Long idViaje;

    /** Pasajeros (JSON) de una venta pendiente; se borra cuando la venta queda pagada. */
    @Column(name = "datos_pasajeros", length = 20000)
    private String datosPasajeros;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venta")
    private Integer idVenta;

    @Column(name = "id_usuario")
    private Integer idUsuario;

    @Column(name = "fecha_venta", nullable = false)
    private LocalDateTime fechaVenta;

    @Column(name = "monto_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal montoTotal;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "estado_venta", nullable = false, length = 30)
    private String estadoVenta;

    /** Indica si la venta fue de prueba (SANDBOX) o real (PRODUCTION). */
    @Enumerated(EnumType.STRING)
    @Column(name = "entorno", nullable = false, length = 12)
    private EntornoPago entorno;
}
