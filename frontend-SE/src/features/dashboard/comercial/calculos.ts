import type { CanalApi, DatosComercial, IncidenciaComercial, OcupacionDia, PasajeComercial } from '@/types/dashboardComercial'
import type {
  Canal, CambiosConDiferencia, DatosOperacion, FilaRanking, IncidenciasCanal, RutaOcupacion, Segmento, VentaDetalle, Vendedor, VentasDia,
} from './modelo'

/**
 * Cálculos de las pantallas de Gerencia a partir de los hechos que envía el backend.
 * Son funciones puras (reciben datos y devuelven datos): no llaman a la API ni guardan estado.
 */

export const CANAL_API: Record<Canal, CanalApi> = { web: 'WEB', agencia: 'AGENCIA' }

/** Día de un texto ISO ("2026-11-20T10:30:00" → "2026-11-20"). */
export const diaDe = (fechaIso: string) => fechaIso.slice(0, 10)

/** Suma (o resta) días a una fecha "AAAA-MM-DD" sin depender de la zona horaria del navegador. */
export function sumarDias(fecha: string, dias: number): string {
  const resultado = new Date(`${fecha}T12:00:00Z`)
  resultado.setUTCDate(resultado.getUTCDate() + dias)
  return resultado.toISOString().slice(0, 10)
}

/** Días entre dos fechas "AAAA-MM-DD" (fin - inicio). */
function diasEntre(inicio: string, fin: string): number {
  return Math.round((Date.parse(`${fin}T12:00:00Z`) - Date.parse(`${inicio}T12:00:00Z`)) / 86_400_000)
}

/**
 * Rango de un período que termina hoy. desplazamiento 1 = el período anterior de igual duración.
 * Ejemplo: hoy 28/11 y 7 días → del 22/11 al 28/11; el anterior, del 15/11 al 21/11.
 */
export function rangoPeriodo(hoy: string, periodo: number, desplazamiento = 0) {
  const hasta = sumarDias(hoy, -periodo * desplazamiento)
  return { desde: sumarDias(hasta, -(periodo - 1)), hasta }
}

function enRango(fecha: string, rango: { desde: string; hasta: string }): boolean {
  const dia = diaDe(fecha)
  return dia >= rango.desde && dia <= rango.hasta
}

/** Pasajes vendidos en el período (y, si se pide, solo de un canal). */
export function pasajesDelPeriodo(datos: DatosComercial, periodo: number, canal?: Canal, desplazamiento = 0): PasajeComercial[] {
  const rango = rangoPeriodo(datos.hoy, periodo, desplazamiento)
  return datos.pasajes.filter((pasaje) => enRango(pasaje.fechaVenta, rango) && (!canal || pasaje.canal === CANAL_API[canal]))
}

/** Incidencias del período (y, si se pide, solo de un canal). */
export function incidenciasDelPeriodo(datos: DatosComercial, periodo: number, canal?: Canal): IncidenciaComercial[] {
  const rango = rangoPeriodo(datos.hoy, periodo)
  return datos.incidencias.filter((incidencia) => enRango(incidencia.fecha, rango) && (!canal || incidencia.canal === CANAL_API[canal]))
}

/** Cuántas compras distintas hay en una lista de pasajes (una compra puede tener varios pasajes). */
export function contarCompras(pasajes: PasajeComercial[]): number {
  return new Set(pasajes.map((pasaje) => pasaje.idVenta)).size
}

/** Un registro por día, desde el primer día de los datos hasta hoy; los días sin ventas quedan en cero. */
export function ventasPorDia(datos: DatosComercial): VentasDia[] {
  const dias = new Map<string, VentasDia>()
  for (let i = 0; i <= diasEntre(datos.desde, datos.hoy); i++) {
    const fecha = sumarDias(datos.desde, i)
    dias.set(fecha, { fecha, webPasajes: 0, webCompras: 0, webIngresos: 0, agenciaPasajes: 0, agenciaCompras: 0, agenciaIngresos: 0 })
  }

  const comprasContadas = new Set<number>()
  for (const pasaje of datos.pasajes) {
    const dia = dias.get(diaDe(pasaje.fechaVenta))
    if (!dia) continue
    const nuevaCompra = !comprasContadas.has(pasaje.idVenta)
    comprasContadas.add(pasaje.idVenta)
    if (pasaje.canal === 'WEB') {
      dia.webPasajes += 1
      dia.webIngresos += pasaje.precio
      if (nuevaCompra) dia.webCompras += 1
    } else {
      dia.agenciaPasajes += 1
      dia.agenciaIngresos += pasaje.precio
      if (nuevaCompra) dia.agenciaCompras += 1
    }
  }
  return [...dias.values()]
}

/** Agrupa pasajes por una clave (ruta, servicio, ciudad...) y suma pasajes e ingresos de cada grupo. */
export function agruparPasajes(pasajes: PasajeComercial[], clave: (pasaje: PasajeComercial) => string): FilaRanking[] {
  const grupos = new Map<string, FilaRanking>()
  for (const pasaje of pasajes) {
    const nombre = clave(pasaje)
    const grupo = grupos.get(nombre) ?? { nombre, pasajes: 0, ingresos: 0 }
    grupo.pasajes += 1
    grupo.ingresos += pasaje.precio
    grupos.set(nombre, grupo)
  }
  return [...grupos.values()].sort((a, b) => b.ingresos - a.ingresos)
}

/**
 * Sede de un pasaje: en agencia, la ciudad de la agencia del empleado que vendió; en la web (o si el empleado no
 * tiene agencia), la ciudad de origen del viaje.
 */
export const sedeDe = (pasaje: PasajeComercial) => pasaje.sede ?? pasaje.origen

/**
 * Opciones del filtro de ciudad: todas las ciudades con las que trabaja la empresa (cada una es una agencia del
 * Sistema Empresarial), tengan ventas o no, para que el gerente vea también dónde no se vende. Se suman las
 * ciudades que aparecen en las ventas por si alguna ya no está en el catálogo (agencia cerrada). Sin repetir y en orden.
 */
export function ciudadesDelFiltro(catalogo: string[], pasajes: PasajeComercial[]): string[] {
  const ciudades = new Set([...catalogo, ...pasajes.map(sedeDe)])
  return [...ciudades].sort((a, b) => a.localeCompare(b, 'es'))
}

/** Ranking de vendedores de agencia: pasajes e ingresos por empleado, de mayor a menor ingreso. */
export function vendedores(pasajes: PasajeComercial[]): Vendedor[] {
  const grupos = new Map<number, Vendedor>()
  for (const pasaje of pasajes) {
    if (pasaje.idEmpleado === null) continue
    const grupo = grupos.get(pasaje.idEmpleado) ?? {
      idEmpleado: pasaje.idEmpleado, nombre: pasaje.vendedor ?? `Empleado ${pasaje.idEmpleado}`, sede: sedeDe(pasaje), pasajes: 0, ingresos: 0,
    }
    grupo.pasajes += 1
    grupo.ingresos += pasaje.precio
    grupos.set(pasaje.idEmpleado, grupo)
  }
  return [...grupos.values()].sort((a, b) => b.ingresos - a.ingresos)
}

export const nombreRuta = (pasaje: { origen: string; destino: string }) => `${pasaje.origen} → ${pasaje.destino}`

/** Filas por ruta y servicio, con cuántas salidas distintas tuvieron ventas. */
export function detallePorRuta(pasajes: PasajeComercial[]): VentaDetalle[] {
  const grupos = new Map<string, VentaDetalle & { salidas: Set<number> }>()
  for (const pasaje of pasajes) {
    const clave = `${nombreRuta(pasaje)}|${pasaje.servicio}`
    const grupo = grupos.get(clave) ?? {
      ruta: nombreRuta(pasaje), ciudadSalida: sedeDe(pasaje), servicio: pasaje.servicio, pasajes: 0, ingresos: 0, viajes: 0, salidas: new Set<number>(),
    }
    grupo.pasajes += 1
    grupo.ingresos += pasaje.precio
    grupo.salidas.add(pasaje.idViaje)
    grupo.viajes = grupo.salidas.size
    grupos.set(clave, grupo)
  }
  return [...grupos.values()].map(({ salidas: _salidas, ...fila }) => fila)
}

const tramosAnticipacion = ['Mismo día', '1–2 días', '3–7 días', '8 días o más']

/** ¿Con cuántos días de anticipación se compró cada pasaje? (día de salida - día de compra). */
export function anticipacion(pasajes: PasajeComercial[]): Segmento[] {
  const filas = tramosAnticipacion.map((nombre) => ({ nombre, pasajes: 0, ingresos: 0 }))
  for (const pasaje of pasajes) {
    const dias = diasEntre(diaDe(pasaje.fechaVenta), diaDe(pasaje.salida))
    const tramo = dias <= 0 ? 0 : dias <= 2 ? 1 : dias <= 7 ? 2 : 3
    filas[tramo].pasajes += 1
    filas[tramo].ingresos += pasaje.precio
  }
  return filas
}

export function metodosPago(pasajes: PasajeComercial[]): Segmento[] {
  return agruparPasajes(pasajes, (pasaje) => pasaje.metodoPago)
}

export const diasSemana = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom']
export const franjasHorarias = ['00–06 h', '06–12 h', '12–18 h', '18–24 h']

/** Pasajes por día de la semana (filas, lunes primero) y franja horaria de compra (columnas). */
export function comprasPorHorario(pasajes: PasajeComercial[]): number[][] {
  const tabla = diasSemana.map(() => franjasHorarias.map(() => 0))
  for (const pasaje of pasajes) {
    const domingoEsCero = new Date(`${diaDe(pasaje.fechaVenta)}T12:00:00Z`).getUTCDay()
    const fila = (domingoEsCero + 6) % 7
    const hora = Number(pasaje.fechaVenta.slice(11, 13))
    tabla[fila][Math.min(3, Math.floor(hora / 6))] += 1
  }
  return tabla
}

const contar = (incidencias: IncidenciaComercial[], tipo: IncidenciaComercial['tipo']) =>
  incidencias.filter((incidencia) => incidencia.tipo === tipo).length

export function resumenIncidencias(incidencias: IncidenciaComercial[]): IncidenciasCanal {
  return {
    postergaciones: contar(incidencias, 'POSTERGACION'),
    reembolsos: contar(incidencias, 'REEMBOLSO'),
    pagosFallidos: contar(incidencias, 'PAGO_FALLIDO'),
  }
}

/** Cambios de fecha y cuántos se cobraron por diferencia de tarifa. */
export function cambiosConDiferencia(incidencias: IncidenciaComercial[]): CambiosConDiferencia {
  const cambios = incidencias.filter((incidencia) => incidencia.tipo === 'POSTERGACION')
  const conCobro = cambios.filter((cambio) => cambio.monto > 0)
  return { cambios: cambios.length, conCobro: conCobro.length, montoCobrado: conCobro.reduce((suma, cambio) => suma + cambio.monto, 0) }
}

function sumarOcupacion(filas: OcupacionDia[]) {
  return filas.reduce((total, fila) => ({ vendidos: total.vendidos + fila.vendidos, capacidad: total.capacidad + fila.capacidad }), { vendidos: 0, capacidad: 0 })
}

/** Rutas con más pasajes vendidos para sus salidas del período: asientos vendidos ÷ capacidad de los buses. */
function ocupacionPorRuta(filas: OcupacionDia[], cantidad: number): RutaOcupacion[] {
  const rutas = new Map<string, RutaOcupacion>()
  for (const fila of filas) {
    const nombre = nombreRuta({ origen: fila.origen ?? '', destino: fila.destino ?? '' })
    const ruta = rutas.get(nombre) ?? { nombre, vendidos: 0, capacidad: 0 }
    ruta.vendidos += fila.vendidos
    ruta.capacidad += fila.capacidad
    rutas.set(nombre, ruta)
  }
  return [...rutas.values()].filter((ruta) => ruta.vendidos > 0).sort((a, b) => b.vendidos - a.vendidos).slice(0, cantidad)
}

const formatoSalida = new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC' })

/** "2026-11-23T08:30:00" → "23 nov. · 08:30" */
export function salidaVisible(fechaIso: string): string {
  return `${formatoSalida.format(new Date(`${diaDe(fechaIso)}T12:00:00Z`))} · ${fechaIso.slice(11, 16)}`
}

/** Datos de "Rutas y ocupación" y de las alertas del resumen, para el período elegido (ambos canales). */
export function datosOperacion(datos: DatosComercial, periodo: number): DatosOperacion {
  const pasajes = pasajesDelPeriodo(datos, periodo)
  const actual = rangoPeriodo(datos.hoy, periodo)
  const anterior = rangoPeriodo(datos.hoy, periodo, 1)
  const incidencias = resumenIncidencias(incidenciasDelPeriodo(datos, periodo))

  return {
    servicios: agruparPasajes(pasajes, (pasaje) => pasaje.servicio),
    rutasPorIngreso: agruparPasajes(pasajes, nombreRuta),
    ocupacion: sumarOcupacion(datos.ocupacionRed.filter((fila) => enRango(fila.fecha, actual))),
    ocupacionAnterior: sumarOcupacion(datos.ocupacionRed.filter((fila) => enRango(fila.fecha, anterior))),
    ocupacionPorRuta: ocupacionPorRuta(datos.ocupacionRutas.filter((fila) => enRango(fila.fecha, actual)), 4),
    salidasEnRiesgo: datos.salidasEnRiesgo.map((salida) => ({
      ruta: nombreRuta(salida), salida: salidaVisible(salida.salida), vendidos: salida.vendidos, capacidad: salida.capacidad,
    })),
    totalSalidasEnRiesgo: datos.totalSalidasEnRiesgo,
    incidencias: { devoluciones: incidencias.reembolsos, cambiosFecha: incidencias.postergaciones, pagosFallidos: incidencias.pagosFallidos },
  }
}

/** Porcentaje de ocupación (0 si no hubo salidas). */
export function porcentajeOcupacion({ vendidos, capacidad }: { vendidos: number; capacidad: number }): number {
  return capacidad === 0 ? 0 : (vendidos / capacidad) * 100
}
