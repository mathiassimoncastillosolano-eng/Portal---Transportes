package com.transportes.postergacion.controladores;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.transportes.postergacion.dto.ConstanciaCambioDto;
import com.transportes.postergacion.servicios.ConstanciaCambioServicio;

/**
 * Datos para descargar la constancia del cambio de viaje desde "Ver boleto".
 * Solo lectura: lo pueden usar AGENCIA y GERENTE (regla de /api/pasajes/** en ConfiguracionSeguridad).
 */
@RestController
public class ConstanciaCambioControlador {

    private final ConstanciaCambioServicio servicio;

    public ConstanciaCambioControlador(ConstanciaCambioServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/pasajes/{idPasaje}/constancia-cambio")
    public ConstanciaCambioDto constancia(@PathVariable int idPasaje) {
        return servicio.ultimoCambio(idPasaje);
    }
}
