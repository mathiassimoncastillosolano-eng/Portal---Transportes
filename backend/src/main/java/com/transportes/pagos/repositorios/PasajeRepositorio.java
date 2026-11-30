package com.transportes.pagos.repositorios;

import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import com.transportes.pagos.entidades.Pasaje;

/** Repositorio de la tabla pasaje (un pasaje por asiento vendido). */
public interface PasajeRepositorio extends JpaRepository<Pasaje, Integer> {

    List<Pasaje> findByIdVentaOrderByIdPasaje(Integer idVenta);

    /** Borra los pasajes provisionales de una venta pendiente cuando un pago es rechazado. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Pasaje p WHERE p.idVenta = :idVenta")
    int eliminarDeVenta(@Param("idVenta") Integer idVenta);

    boolean existsByIdViajeAsiento(Integer idViajeAsiento);
}
