package com.transportes.postergacion.servicios;

import java.time.format.DateTimeFormatter;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.postergacion.dto.ConstanciaCambioDto;
import com.transportes.postergacion.reglas.ComparacionTarifaCambio;
import com.transportes.postergacion.repositorios.ConstanciaCambioRepositorio;
import com.transportes.postergacion.repositorios.ConstanciaCambioRepositorio.FilaConstancia;

/** Arma los datos de la constancia del último cambio de viaje de un pasaje. */
@Service
public class ConstanciaCambioServicio {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final ConstanciaCambioRepositorio repositorio;

    public ConstanciaCambioServicio(ConstanciaCambioRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public ConstanciaCambioDto ultimoCambio(int idPasaje) {
        FilaConstancia fila = repositorio.ultimoCambio(idPasaje)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Este pasaje no tiene cambios de viaje."));

        // Mismo cálculo que se mostró al confirmar el cambio.
        ComparacionTarifaCambio.Resultado tarifa =
                ComparacionTarifaCambio.comparar(fila.importePagado(), fila.tarifaNueva());

        ConstanciaCambioDto.ViajeAnterior anterior = new ConstanciaCambioDto.ViajeAnterior(
                fila.origen(), fila.destino(), fila.fechaSalida(),
                fila.horaSalida() == null ? null : fila.horaSalida().format(HORA), fila.asiento(), fila.bus());

        return new ConstanciaCambioDto(anterior, tarifa.importePagado(), tarifa.tarifaNueva(),
                tarifa.escenario().name(), fila.importeAdicional(), tarifa.montoNoDevuelto(), fila.fechaCambio());
    }
}
