export interface VentasDia {
  fecha: string
  webPasajes: number
  webCompras: number
  webIngresos: number
  agenciaPasajes: number
  agenciaCompras: number
  agenciaIngresos: number
}

export interface Totales {
  pasajes: number
  compras: number
  ingresos: number
}

export type Canal = 'web' | 'agencia'

const vacio = (): Totales => ({ pasajes: 0, compras: 0, ingresos: 0 })

/** Suma cada canal por separado para que el total siempre concilie con ambos. */
export function resumir(dias: VentasDia[]) {
  const web = vacio()
  const agencia = vacio()

  for (const dia of dias) {
    web.pasajes += dia.webPasajes
    web.compras += dia.webCompras
    web.ingresos += dia.webIngresos
    agencia.pasajes += dia.agenciaPasajes
    agencia.compras += dia.agenciaCompras
    agencia.ingresos += dia.agenciaIngresos
  }

  return {
    web,
    agencia,
    total: {
      pasajes: web.pasajes + agencia.pasajes,
      compras: web.compras + agencia.compras,
      ingresos: web.ingresos + agencia.ingresos,
    },
  }
}

/** null significa que el período anterior no permite calcular una variación. */
export function variacion(actual: number, anterior: number): number | null {
  return anterior === 0 ? null : ((actual - anterior) / anterior) * 100
}

export function participacion(valor: number, total: number): number {
  return total === 0 ? 0 : (valor / total) * 100
}

/** Una parte de un total (un método de pago, un tramo de anticipación...). */
export interface Segmento {
  nombre: string
  pasajes: number
  ingresos: number
}

/** Una fila de un ranking (ruta, servicio, ciudad). */
export type FilaRanking = Segmento

/** Ventas de una ruta y un servicio. */
export interface VentaDetalle {
  ruta: string
  ciudadSalida: string
  servicio: string
  pasajes: number
  ingresos: number
  /** Salidas distintas que tuvieron ventas. */
  viajes: number
}

/** Ventas de un empleado de agencia. */
export interface Vendedor {
  idEmpleado: number
  nombre: string
  sede: string
  pasajes: number
  ingresos: number
}

export interface IncidenciasCanal {
  postergaciones: number
  reembolsos: number
  pagosFallidos: number
}

export interface CambiosConDiferencia {
  cambios: number
  conCobro: number
  montoCobrado: number
}

export interface RutaOcupacion {
  nombre: string
  vendidos: number
  capacidad: number
}

export interface SalidaEnRiesgo {
  ruta: string
  salida: string
  vendidos: number
  capacidad: number
}

export interface Ocupacion {
  vendidos: number
  capacidad: number
}

/** Datos de "Rutas y ocupación" y de las alertas del resumen. */
export interface DatosOperacion {
  servicios: FilaRanking[]
  rutasPorIngreso: FilaRanking[]
  /** Toda la red, salidas del período que ya partieron. */
  ocupacion: Ocupacion
  ocupacionAnterior: Ocupacion
  ocupacionPorRuta: RutaOcupacion[]
  /** Algunas de las próximas salidas con baja venta (el total va aparte). */
  salidasEnRiesgo: SalidaEnRiesgo[]
  totalSalidasEnRiesgo: number
  incidencias: { devoluciones: number; cambiosFecha: number; pagosFallidos: number }
}
