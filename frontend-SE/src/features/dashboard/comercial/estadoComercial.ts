import { create } from 'zustand'
import type { Canal } from './modelo'

export type Periodo = 7 | 30 | 90
/** Pantallas de la sección Gerencia del menú lateral. */
export type SeccionComercial = 'resumen' | 'canales' | 'rutas'

interface EstadoComercial {
  periodo: Periodo
  setPeriodo: (periodo: Periodo) => void
  /** Pestaña abierta en "Ventas por canal". */
  canal: Canal
  setCanal: (canal: Canal) => void
}

/**
 * Estado compartido entre Resumen general, Ventas por canal y Rutas y ocupación:
 * el período elegido se mantiene al cambiar de pantalla desde el menú lateral.
 */
export const useEstadoComercial = create<EstadoComercial>()((set) => ({
  periodo: 30,
  setPeriodo: (periodo) => set({ periodo }),
  canal: 'web',
  setCanal: (canal) => set({ canal }),
}))
