import type { MetodoPagoAgencia, ResultadoPos } from './cambioViaje'

export interface PasajeroVentaSolicitud {
  idAsiento: number
  tipoDocumento: 'DNI'
  numeroDocumento: string
  nombres: string
  apellidos: string
  fechaNacimiento: string | null
  nroTelefono: string | null
}

export interface SolicitudVenta {
  idViaje: number
  tokenSesion: string
  claveIdempotencia: string
  pasajeros: PasajeroVentaSolicitud[]
}

export interface PasajeVenta {
  idPasaje: number
  idAsiento: number
  asiento: string
  pasajero: string
  documento: string
  precio: number
}

export interface VentaRegistrada {
  idVenta: number
  codigoVenta: string
  estadoVenta: string
  montoTotal: number
  yaRegistrada: boolean
  asientosReservados: boolean
  pasajes: PasajeVenta[]
}

export interface SolicitudPagoVenta {
  metodo: MetodoPagoAgencia
  resultado?: ResultadoPos
  numeroOperacion?: string
  claveIdempotencia: string
}

export interface ResultadoPagoVenta {
  pagada: boolean
  resultado: string
  metodo: string
  monto: number
  estadoVenta: string
  mensajeParaAgente: string
  asientosLiberados: boolean
}

export interface IntentoPagoVenta {
  numero: number
  metodo: string
  monto: number
  resultado: string
  numeroOperacion: string | null
  fecha: string
  idEmpleado: number | null
}

export interface EstadoPagoVenta {
  idVenta: number
  codigoVenta: string
  canal: string
  estadoVenta: string
  estadoPago: 'APROBADO' | 'RECHAZADO' | 'SIN_PAGO'
  montoTotal: number
  intentos: IntentoPagoVenta[]
}