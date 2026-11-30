import type { EstadoPagoVenta, ResultadoPagoVenta, SolicitudPagoVenta, SolicitudVenta, VentaRegistrada } from '@/types/venta'
import { solicitarApi } from './httpClient'

/** Fachada de la venta en agencia (HU-05): /api/ventas. Solo personal de agencia. */
export const ventaService = {
  registrar(solicitud: SolicitudVenta) {
    return solicitarApi<VentaRegistrada>('/api/ventas', { method: 'POST', body: solicitud })
  },

  registrarPago(idVenta: number, solicitud: SolicitudPagoVenta) {
    return solicitarApi<ResultadoPagoVenta>(`/api/ventas/${idVenta}/pagos`, { method: 'POST', body: solicitud })
  },

  estadoDePago(idVenta: number) {
    return solicitarApi<EstadoPagoVenta>(`/api/ventas/${idVenta}/pagos`)
  },
}