import { ENTORNO_DASHBOARD } from '@/config/dashboard'
import type { DatosComercial } from '@/types/dashboardComercial'
import type { DashboardComercialService } from '../contracts'
import { ApiError, solicitarApi } from './httpClient'

/** Datos reales de las pantallas de Gerencia (GET /api/dashboard/comercial, solo rol GERENTE). */
export const dashboardComercialService: DashboardComercialService = {
  async obtener() {
    const datos = await solicitarApi<DatosComercial>(`/api/dashboard/comercial?entorno=${ENTORNO_DASHBOARD}`)
    if (!datos?.hoy || !Array.isArray(datos.pasajes) || !Array.isArray(datos.incidencias) || !Array.isArray(datos.ocupacionRed)) {
      throw new ApiError('El servidor devolvió datos de Gerencia no válidos.', 0)
    }
    // El backend envía los montos como número; se aseguran por si llegan como texto.
    return {
      ...datos,
      pasajes: datos.pasajes.map((pasaje) => ({ ...pasaje, precio: Number(pasaje.precio) })),
      incidencias: datos.incidencias.map((incidencia) => ({ ...incidencia, monto: Number(incidencia.monto) })),
      // Si el backend aún no envía las ciudades (versión anterior), los filtros usan solo las ciudades con ventas.
      ciudades: Array.isArray(datos.ciudades) ? datos.ciudades : [],
    }
  },
}
