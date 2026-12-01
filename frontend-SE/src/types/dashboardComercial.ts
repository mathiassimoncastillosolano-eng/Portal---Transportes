/** Respuesta de GET /api/dashboard/comercial (pantallas de Gerencia). Las fechas llegan como texto ISO. */

/** WEB = Portal; AGENCIA = mostrador del Sistema Empresarial. */
export type CanalApi = 'WEB' | 'AGENCIA'

export interface PasajeComercial {
  idVenta: number
  canal: CanalApi
  /** Día y hora de la compra (hora de Perú), p. ej. "2026-11-20T10:30:00". */
  fechaVenta: string
  precio: number
  origen: string
  destino: string
  servicio: string
  metodoPago: string
  /** Día y hora de salida del viaje. */
  salida: string
  idViaje: number
  /** Solo en agencia: el empleado que cobró, su nombre y la ciudad de su agencia. En la web vienen en null. */
  idEmpleado: number | null
  vendedor: string | null
  sede: string | null
}

export interface IncidenciaComercial {
  tipo: 'POSTERGACION' | 'REEMBOLSO' | 'PAGO_FALLIDO'
  canal: CanalApi
  fecha: string
  /** En una postergación, la diferencia cobrada (0 si no se cobró). */
  monto: number
}

/** Ocupación de un día. origen y destino vienen en null en el total de la red. */
export interface OcupacionDia {
  fecha: string
  origen: string | null
  destino: string | null
  capacidad: number
  vendidos: number
}

export interface SalidaRiesgo {
  origen: string
  destino: string
  salida: string
  capacidad: number
  vendidos: number
}

export interface DatosComercial {
  hoy: string
  desde: string
  entorno: 'SANDBOX' | 'PRODUCTION'
  pasajes: PasajeComercial[]
  incidencias: IncidenciaComercial[]
  ocupacionRed: OcupacionDia[]
  ocupacionRutas: OcupacionDia[]
  salidasEnRiesgo: SalidaRiesgo[]
  totalSalidasEnRiesgo: number
  /** Ciudades con agencia activa (las opciones de los filtros "Ciudad de origen" y "Sede"), en orden alfabético. */
  ciudades: string[]
}
