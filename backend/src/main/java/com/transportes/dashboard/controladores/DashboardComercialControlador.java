package com.transportes.dashboard.controladores;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.transportes.dashboard.dto.DatosComercialDto;
import com.transportes.dashboard.servicios.DashboardComercialServicio;

/**
 * Datos de las pantallas de Gerencia (Resumen general, Ventas por canal y Rutas y ocupación).
 * Solo el rol GERENTE puede usarlo: está bajo /api/dashboard/** (regla en ConfiguracionSeguridad).
 */
@RestController
@RequestMapping("/api/dashboard/comercial")
public class DashboardComercialControlador {

    private final DashboardComercialServicio servicio;

    public DashboardComercialControlador(DashboardComercialServicio servicio) {
        this.servicio = servicio;
    }

    /** GET /api/dashboard/comercial?entorno=SANDBOX: los últimos 180 días (por defecto PRODUCTION). */
    @GetMapping
    public DatosComercialDto obtener(@RequestParam(required = false) String entorno) {
        return servicio.obtener(entorno);
    }
}
