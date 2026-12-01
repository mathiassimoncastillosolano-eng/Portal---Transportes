import type { CanalApi, DatosComercial, IncidenciaComercial, OcupacionDia, PasajeComercial } from '@/types/dashboardComercial'
import { sumarDias } from './calculos'

/**
 * Datos inventados y deterministas (siempre los mismos), solo para la vista suelta dashboard-comercial.html.
 * Tienen la misma forma que la respuesta de GET /api/dashboard/comercial, así la pantalla usa el mismo código.
 */
const HOY = '2026-11-21'
const DIAS = 180

const rutas = [
  ['Trujillo', 'Lima'], ['Lima', 'Trujillo'], ['Chiclayo', 'Lima'], ['Piura', 'Trujillo'], ['Lima', 'Pacasmayo'],
  ['Trujillo', 'Cajamarca'], ['Chiclayo', 'Máncora'], ['Pacasmayo', 'Chiclayo'], ['Piura', 'Máncora'], ['Cusco', 'Lima'],
]
/** Las 15 ciudades con agencia (como devuelve el backend); algunas no tienen ventas en estos datos. */
const CIUDADES = [
  'Cajamarca', 'Chepén', 'Chiclayo', 'Chimbote', 'Huaraz', 'Jaén', 'Lima', 'Máncora', 'Pacasmayo', 'Paita', 'Piura',
  'Sullana', 'Talara', 'Trujillo', 'Tumbes',
]
const servicios = [
  { nombre: 'Semi Cama', precio: 70 }, { nombre: 'Estándar', precio: 55 }, { nombre: 'Bus Cama', precio: 90 }, { nombre: 'Prime', precio: 120 },
]
const metodos: Record<CanalApi, string[]> = { WEB: ['Tarjeta', 'Tarjeta', 'Yape'], AGENCIA: ['Efectivo', 'Efectivo', 'Tarjeta', 'Yape'] }
/** Días de anticipación típicos: la web compra antes; la agencia, cerca de la salida. */
const anticipacion: Record<CanalApi, number[]> = { WEB: [0, 1, 3, 5, 9, 12], AGENCIA: [0, 0, 0, 1, 2, 4] }
const vendedoresEjemplo = [
  { idEmpleado: 104, nombre: 'Lucía Ramos', sede: 'Trujillo' },
  { idEmpleado: 117, nombre: 'Jorge Paredes', sede: 'Lima' },
  { idEmpleado: 109, nombre: 'Rosa Medina', sede: 'Chiclayo' },
  { idEmpleado: 126, nombre: 'Ana Quispe', sede: 'Piura' },
]

function pasajesDelDia(fecha: string, indiceDia: number, canal: CanalApi, cantidad: number, idInicial: number): PasajeComercial[] {
  return Array.from({ length: cantidad }, (_, i) => {
    const semilla = indiceDia * 31 + i * 7 + (canal === 'WEB' ? 0 : 3)
    const [origen, destino] = rutas[(semilla * 3) % rutas.length]
    const servicio = servicios[semilla % servicios.length]
    const vendedor = canal === 'AGENCIA' ? vendedoresEjemplo[semilla % vendedoresEjemplo.length] : null
    const hora = String(canal === 'WEB' ? (semilla * 5) % 24 : 7 + (semilla % 12)).padStart(2, '0')
    return {
      idVenta: idInicial + Math.floor(i / 2),
      canal,
      fechaVenta: `${fecha}T${hora}:15:00`,
      precio: servicio.precio + (semilla % 4) * 5,
      origen,
      destino,
      servicio: servicio.nombre,
      metodoPago: metodos[canal][semilla % metodos[canal].length],
      salida: `${sumarDias(fecha, anticipacion[canal][semilla % 6])}T21:00:00`,
      idViaje: indiceDia * 100 + (semilla % 10),
      idEmpleado: vendedor?.idEmpleado ?? null,
      vendedor: vendedor?.nombre ?? null,
      sede: vendedor?.sede ?? null,
    }
  })
}

function generar(): DatosComercial {
  const desde = sumarDias(HOY, -(DIAS - 1))
  const pasajes: PasajeComercial[] = []
  const incidencias: IncidenciaComercial[] = []
  const ocupacionRed: OcupacionDia[] = []
  let idVenta = 1

  for (let dia = 0; dia < DIAS; dia++) {
    const fecha = sumarDias(desde, dia)
    const finDeSemana = [5, 6].includes(new Date(`${fecha}T12:00:00Z`).getUTCDay())
    const web = 7 + (dia * 2) % 7 + (dia >= 90 ? 2 : 0) + (finDeSemana ? 3 : 0)
    const agencia = 6 + (dia * 3) % 5 + (finDeSemana ? 2 : 0)
    pasajes.push(...pasajesDelDia(fecha, dia, 'WEB', web, idVenta))
    idVenta += web
    pasajes.push(...pasajesDelDia(fecha, dia, 'AGENCIA', agencia, idVenta))
    idVenta += agencia

    if (dia % 4 === 0) incidencias.push({ tipo: 'PAGO_FALLIDO', canal: 'WEB', fecha, monto: 70 })
    if (dia % 9 === 0) incidencias.push({ tipo: 'POSTERGACION', canal: 'WEB', fecha, monto: 0 })
    if (dia % 7 === 0) incidencias.push({ tipo: 'POSTERGACION', canal: 'AGENCIA', fecha, monto: dia % 14 === 0 ? 18 : 0 })
    if (dia % 25 === 0) incidencias.push({ tipo: 'REEMBOLSO', canal: 'WEB', fecha, monto: 70 })
    ocupacionRed.push({ fecha, origen: null, destino: null, capacidad: 800, vendidos: 480 + (dia * 13) % 200 })
  }

  const ocupacionRutas: OcupacionDia[] = ocupacionRed.flatMap((fila, dia) => rutas.slice(0, 5).map(([origen, destino], i) => ({
    fecha: fila.fecha, origen, destino, capacidad: 80, vendidos: 40 + ((dia + i * 11) * 7) % 35,
  })))

  return {
    hoy: HOY,
    desde,
    entorno: 'SANDBOX',
    pasajes,
    incidencias,
    ocupacionRed,
    ocupacionRutas,
    salidasEnRiesgo: [
      { origen: 'Trujillo', destino: 'Piura', salida: '2026-11-23T08:30:00', vendidos: 9, capacidad: 42 },
      { origen: 'Chiclayo', destino: 'Lima', salida: '2026-11-24T21:00:00', vendidos: 13, capacidad: 46 },
      { origen: 'Piura', destino: 'Trujillo', salida: '2026-11-25T07:15:00', vendidos: 15, capacidad: 44 },
    ],
    totalSalidasEnRiesgo: 3,
    ciudades: CIUDADES,
  }
}

export const DATOS_EJEMPLO: DatosComercial = generar()
