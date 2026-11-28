import type { ConstanciaCambio } from '@/types/cambioViaje'
import type { ViajeHistorial } from '@/types/cliente'
import type { DatosCambioPdf } from './pdfCambioViaje'

/**
 * Junta el pasaje (viaje actual, pasajero, boleto) con los datos de su último cambio
 * en el formato que espera el PDF de constancia de cambio.
 */
export function datosPdfCambio(pasaje: ViajeHistorial, cambio: ConstanciaCambio): DatosCambioPdf {
  return {
    numeroBoleto: pasaje.numeroBoleto,
    codigoCompra: pasaje.codigoCompra,
    pasajero: pasaje.pasajero,
    documento: pasaje.documento,
    moneda: pasaje.moneda,
    anterior: cambio.anterior,
    nuevo: {
      origen: pasaje.origen,
      destino: pasaje.destino,
      fechaSalida: pasaje.fechaSalida ?? '',
      horaSalida: pasaje.horaSalida?.slice(0, 5) ?? '',
      asiento: pasaje.asiento ?? '—',
      bus: pasaje.bus,
    },
    importePagado: cambio.importePagado,
    tarifaNueva: cambio.tarifaNueva,
    escenario: cambio.escenario,
    diferenciaCobrada: cambio.diferenciaCobrada,
    diferenciaNoDevuelta: cambio.diferenciaNoDevuelta,
    fechaCambio: cambio.fechaCambio,
  }
}
