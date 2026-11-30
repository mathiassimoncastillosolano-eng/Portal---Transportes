package com.transportes.pagos.repositorios;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.transportes.pagos.entidades.Venta;

/** Repositorio de la tabla venta (la compra). */
public interface VentaRepositorio extends JpaRepository<Venta, Integer> {

    /** Venta ya registrada con esa clave (doble confirmación). */
    Optional<Venta> findByClaveIdempotencia(String claveIdempotencia);
}