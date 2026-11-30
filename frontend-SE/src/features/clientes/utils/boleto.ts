import type { EstadoPasaje, ViajeHistorial } from '@/types/cliente'
import { formatearFechaLarga, nombrePropio } from '@/utils/formato'
import { AZUL, cargarLogo, GRIS, VERDE, VERDE_OSCURO } from '@/features/pasajes/pdfCambio/estiloPdf'
import { TEXTO_CAMBIOS_VIAJE } from '@/features/ticketing/components/AvisoCambiosViaje'

export const ETIQUETA_ESTADO: Record<EstadoPasaje, string> = {
  CONFIRMADA: 'Confirmada',
  REEMBOLSADA: 'Reembolsada',
  SIN_CONFIRMAR: 'Sin confirmar',
}

export function formatearPrecio(valor: number | null, moneda: string): string {
  if (valor === null) return '—'
  try {
    return new Intl.NumberFormat('es-PE', { style: 'currency', currency: moneda || 'PEN', currencyDisplay: 'narrowSymbol' }).format(valor)
  } catch {
    return `${moneda} ${valor.toFixed(2)}`
  }
}

export function diasEntre(desde: string, hasta: string): number {
  const [ya, ma, da] = desde.slice(0, 10).split('-').map(Number)
  const [yb, mb, db] = hasta.slice(0, 10).split('-').map(Number)
  return Math.round((Date.UTC(yb, mb - 1, db) - Date.UTC(ya, ma - 1, da)) / 86_400_000)
}

export function textoLlegada(viaje: ViajeHistorial): string | null {
  if (!viaje.horaLlegada) return null
  const dias = viaje.fechaSalida && viaje.fechaLlegada ? diasEntre(viaje.fechaSalida, viaje.fechaLlegada) : 0
  return dias > 0 ? `${viaje.horaLlegada} (+${dias} ${dias === 1 ? 'día' : 'días'})` : viaje.horaLlegada
}

export function textoSalida(viaje: ViajeHistorial): string {
  if (!viaje.fechaSalida) return '—'
  return `${formatearFechaLarga(viaje.fechaSalida)}${viaje.horaSalida ? ` · ${viaje.horaSalida}` : ''}`
}

export function tituloDocumento(viaje: ViajeHistorial): string {
  return viaje.fase === 'PROXIMO' ? 'BOLETO ELECTRÓNICO' : 'CONSTANCIA DE COMPRA'
}

export function nombreArchivoPdf(viaje: ViajeHistorial): string {
  return `RutaLibre-${viaje.numeroBoleto.replace(/[^a-zA-Z0-9_-]/g, '_')}.pdf`
}

export function contenidoDocumento(viaje: ViajeHistorial) {
  if (!viaje.documentoDisponible) {
    throw new Error('El documento de este pasaje todavía no está disponible.')
  }
  const llegada = textoLlegada(viaje)
  return {
    titulo: tituloDocumento(viaje),
    ruta: `${viaje.origen} - ${viaje.destino}`,
    datos: [
      ['Compra', viaje.codigoCompra],
      ...(viaje.comprobante ? [['Comprobante', viaje.comprobante]] : []),
      ['Estado', ETIQUETA_ESTADO[viaje.estadoPasaje]],
      ['Salida', textoSalida(viaje)],
      ...(llegada ? [['Llegada estimada', llegada]] : []),
      ['Bus', viaje.bus ?? '—'],
    ] as [string, string][],
    boleto: {
      etiqueta: `Boleto · ${viaje.numeroBoleto}`,
      pasajero: viaje.pasajero ? nombrePropio(viaje.pasajero) : '—',
      documento: viaje.documento || '—',
      asiento: `Asiento ${viaje.asiento ?? '—'}${viaje.piso ? ` · Piso ${viaje.piso}` : ''}`,
      precio: formatearPrecio(viaje.precio, viaje.moneda),
    },
    nota: 'Documento generado a partir del pasaje registrado en RutaLibre. No incluye código QR de validación.',
  }
}

// Mismo encabezado, colores y tarjeta del pasajero que la constancia de cambio de viaje (pdfCambioViaje.ts).
export async function descargarPdfBoleto(viaje: ViajeHistorial) {
  const doc = contenidoDocumento(viaje)
  const { jsPDF } = await import('jspdf')
  const logo = await cargarLogo()
  const pdf = new jsPDF({ unit: 'mm', format: 'a4' })

  const partir = (texto: string, ancho: number, tamano: number, negrita: boolean): string[] => {
    pdf.setFont('helvetica', negrita ? 'bold' : 'normal')
    pdf.setFontSize(tamano)
    return pdf.splitTextToSize(texto, ancho) as string[]
  }

  // Encabezado
  pdf.setFillColor(...AZUL)
  pdf.rect(0, 0, 210, 34, 'F')
  pdf.setFillColor(...VERDE)
  pdf.rect(0, 34, 210, 1.2, 'F')
  if (logo) pdf.addImage(logo, 'PNG', 18, 9.5, 24.6, 15.6)
  pdf.setTextColor(255, 255, 255)
  pdf.setFont('helvetica', 'bold')
  pdf.setFontSize(17)
  pdf.text('RutaLibre', logo ? 47 : 18, 19.5)
  pdf.setFontSize(8.5)
  pdf.text(doc.titulo, 192, 15, { align: 'right' })
  pdf.setFontSize(13)
  pdf.text(`Boleto ${viaje.numeroBoleto}`, 192, 23, { align: 'right' })

  // Viaje
  const ruta = partir(doc.ruta, 174, 18, true)
  pdf.setTextColor(...VERDE_OSCURO)
  ruta.forEach((linea, i) => pdf.text(linea, 18, 52 + i * 8))
  let y = 52 + (ruta.length - 1) * 8 + 10

  for (const [etiqueta, valor] of doc.datos) {
    const lineas = partir(valor, 130, 10.5, true)
    pdf.setFont('helvetica', 'normal')
    pdf.setFontSize(10.5)
    pdf.setTextColor(...GRIS)
    pdf.text(etiqueta, 18, y)
    pdf.setFont('helvetica', 'bold')
    pdf.setTextColor(...AZUL)
    lineas.forEach((linea, i) => pdf.text(linea, 62, y + i * 5))
    y += Math.max(8, lineas.length * 5 + 3)
  }
  y += 5

  // Pasajero y asiento
  const nombre = partir(doc.boleto.pasajero, 120, 10, true)
  const altoPasajero = 14.5 + nombre.length * 5 + 3
  pdf.setFillColor(230, 244, 236)
  pdf.setDrawColor(...VERDE_OSCURO)
  pdf.setLineWidth(0.4)
  pdf.roundedRect(18, y, 174, altoPasajero, 2.5, 2.5, 'FD')
  pdf.setFont('helvetica', 'bold')
  pdf.setFontSize(8.5)
  pdf.setTextColor(...VERDE_OSCURO)
  pdf.text(`BOLETO ${viaje.numeroBoleto}`, 23, y + 7)
  pdf.text(doc.boleto.asiento, 187, y + 7, { align: 'right' })
  pdf.setFontSize(10)
  pdf.setTextColor(...AZUL)
  nombre.forEach((linea, i) => pdf.text(linea, 23, y + 14.5 + i * 5))
  pdf.setFont('helvetica', 'normal')
  pdf.setFontSize(8.5)
  pdf.setTextColor(...GRIS)
  pdf.text(doc.boleto.documento, 23, y + 14.5 + nombre.length * 5)
  y += altoPasajero + 9

  // Precio
  pdf.setDrawColor(205, 219, 224)
  pdf.setLineWidth(0.2)
  pdf.line(18, y, 192, y)
  y += 9
  pdf.setFont('helvetica', 'bold')
  pdf.setFontSize(11.5)
  pdf.setTextColor(...AZUL)
  pdf.text('Precio', 18, y)
  pdf.setFontSize(13)
  pdf.text(doc.boleto.precio, 192, y, { align: 'right' })

  // Aviso de cambios de viaje
  y += 12
  const aviso = partir(TEXTO_CAMBIOS_VIAJE, 170, 8, false)
  const altoAviso = aviso.length * 4 + 8
  pdf.setFillColor(243, 246, 248)
  pdf.setDrawColor(205, 219, 224)
  pdf.setLineWidth(0.2)
  pdf.roundedRect(18, y, 174, altoAviso, 2, 2, 'FD')
  pdf.setFont('helvetica', 'normal')
  pdf.setFontSize(8)
  pdf.setTextColor(...GRIS)
  aviso.forEach((linea, i) => pdf.text(linea, 23, y + 6 + i * 4))

  // Nota al pie
  const pie = partir(doc.nota, 170, 8, false)
  pdf.setTextColor(...GRIS)
  pie.forEach((linea, i) => pdf.text(linea, 105, 285 - (pie.length - 1 - i) * 4, { align: 'center' }))

  pdf.save(nombreArchivoPdf(viaje))
}
