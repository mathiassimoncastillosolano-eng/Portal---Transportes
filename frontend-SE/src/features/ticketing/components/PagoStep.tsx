import { useRef, useState } from 'react'
import { ArrowLeft, CircleAlert, Wallet } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { FormularioPago } from '@/features/pasajes/postergacion/components/FormularioPago'
import { nuevaClaveDeIntento, pagoListoParaRegistrar } from '@/features/pasajes/postergacion/reglas'
import type { DatosPago } from '@/features/pasajes/postergacion/useCambioViaje'
import { codigoDeError, mensajeDeError } from '@/services/api/cambioViajeService'
import { ventaService } from '@/services/api/ventaService'
import { useToastStore } from '@/stores/toastStore'
import type { ResultadoPagoVenta } from '@/types/venta'
import { formatearFechaCorta, formatearMoneda } from '@/utils/formato'
import { useTicketWizard } from '../hooks/useTicketWizard'
import { AvisoCambiosViaje } from './AvisoCambiosViaje'
import { VentaExitosa } from './VentaExitosa'

const MONEDA = 'PEN'
const CODIGOS_ASIENTO_PERDIDO = ['ASIENTOS_NO_DISPONIBLES', 'SESION_VENCIDA', 'SELECCION_NO_COINCIDE']

const pagoNuevo = (): DatosPago => ({ metodo: 'EFECTIVO', resultado: 'APROBADO', codigo: '', recibido: '', clave: nuevaClaveDeIntento() })

export function PagoStep() {
  const { viaje, sesion, asientos, pasajerosPorAsiento, total, irA, ventaRegistrada, setVentaRegistrada, cancelarRegistro } =
    useTicketWizard()
  const pushToast = useToastStore((s) => s.push)
  const [pago, setPago] = useState<DatosPago>(pagoNuevo)
  const [procesando, setProcesando] = useState(false)
  const [aviso, setAviso] = useState<string | null>(null)
  const [exito, setExito] = useState<ResultadoPagoVenta | null>(null)
  const claveVenta = useRef(nuevaClaveDeIntento()) // una por venta: si se confirma dos veces no se duplica

  // Con la venta pagada se muestra el resultado aunque la reserva temporal ya no exista.
  if (exito && ventaRegistrada) {
    return <VentaExitosa venta={ventaRegistrada} pago={exito} onNuevaVenta={cancelarRegistro} />
  }
  if (!viaje || asientos.length === 0) return null

  const esEfectivo = pago.metodo === 'EFECTIVO'
  const listo = pagoListoParaRegistrar(pago, total)

  async function confirmar() {
    if (!viaje || !sesion || procesando) return
    setProcesando(true)
    setAviso(null)
    try {
      let venta = ventaRegistrada
      if (!venta) {
        venta = await ventaService.registrar({
          idViaje: viaje.id,
          tokenSesion: sesion.tokenSesion,
          claveIdempotencia: claveVenta.current,
          pasajeros: asientos.map((a) => {
            const p = pasajerosPorAsiento[a.idAsiento]
            return {
              idAsiento: a.idAsiento,
              tipoDocumento: 'DNI' as const,
              numeroDocumento: p.dni,
              nombres: p.nombres,
              apellidos: p.apellidos,
              fechaNacimiento: p.fechaNacimiento || null,
              nroTelefono: p.celular || null,
            }
          }),
        })
        setVentaRegistrada(venta)
      }

      const resultado = await ventaService.registrarPago(venta.idVenta, {
        metodo: pago.metodo,
        resultado: esEfectivo ? undefined : pago.resultado,
        numeroOperacion: esEfectivo ? undefined : pago.codigo.trim(),
        claveIdempotencia: pago.clave,
      })

      if (resultado.pagada) {
        setExito(resultado)
        return
      }
      // Rechazado: los asientos quedaron liberados; el siguiente intento lleva clave nueva.
      setAviso(resultado.mensajeParaAgente)
      setPago((previo) => ({ ...previo, codigo: '', clave: nuevaClaveDeIntento() }))
      pushToast({ tone: 'danger', title: 'Pago rechazado', description: 'La venta sigue pendiente de pago.' })
    } catch (e) {
      const codigo = codigoDeError(e)
      pushToast({ tone: 'danger', title: 'No se pudo completar', description: mensajeDeError(e, 'Inténtalo de nuevo.') })
      if (!ventaRegistrada && codigo && CODIGOS_ASIENTO_PERDIDO.includes(codigo)) irA('asientos')
    } finally {
      setProcesando(false)
    }
  }

  return (
    <div className="flex min-w-0 flex-col gap-4">
      <div>
        <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-accent-text">Paso 4 de 4</p>
        <h3 className="mt-1 font-display text-xl font-semibold leading-tight text-text-900">Pago del registro</h3>
        <p className="mt-1 text-sm text-text-500">
          {viaje.origen} → {viaje.destino} · {formatearFechaCorta(viaje.fechaSalida)} · {viaje.horaSalida} h
        </p>
      </div>

      {ventaRegistrada && (
        <div className="flex items-start gap-2.5 rounded-xl border border-border bg-surface-sunken px-4 py-3 text-sm text-text-700" role="status">
          <CircleAlert className="mt-0.5 h-4 w-4 shrink-0 text-text-400" aria-hidden="true" />
          <p>
            Venta <strong>{ventaRegistrada.codigoVenta}</strong> registrada · Total {formatearMoneda(ventaRegistrada.montoTotal)} · Pendiente de pago.
            {aviso ? ` ${aviso}` : ''}
          </p>
        </div>
      )}

      <section aria-label="Pasajes a cobrar" className="rounded-2xl bg-surface-card p-4 shadow-panel ring-1 ring-border">
        <ul className="flex flex-col divide-y divide-border-subtle">
          {asientos.map((a, i) => {
            const p = pasajerosPorAsiento[a.idAsiento]
            return (
              <li key={a.idAsiento} className="flex items-center justify-between gap-3 py-2.5 text-sm first:pt-0">
                <span className="flex min-w-0 items-center gap-3">
                  <span className="flex h-7 shrink-0 items-center rounded-md bg-accent-line/12 px-2 text-xs font-semibold tabular-nums text-accent-text">
                    {a.numero}
                  </span>
                  <span className="min-w-0">
                    <span className="block truncate font-medium text-text-900">
                      {p ? `${p.nombres} ${p.apellidos}`.trim() : `Pasaje ${i + 1}`}
                    </span>
                    <span className="block text-xs tabular-nums text-text-500">DNI {p?.dni}</span>
                  </span>
                </span>
                <span className="shrink-0 font-semibold tabular-nums text-text-900">{formatearMoneda(a.precio)}</span>
              </li>
            )
          })}
        </ul>
        <div className="mt-3 flex items-center justify-between border-t border-border-subtle pt-3">
          <span className="text-sm font-semibold text-text-700">Total a cobrar</span>
          <span className="rounded-full bg-[image:var(--gradient-brand-deep)] px-3 py-1 font-display text-base font-semibold tabular-nums text-white">
            {formatearMoneda(total)}
          </span>
        </div>
      </section>

      <section aria-label="Cobro del pasaje" className="flex flex-col gap-4 rounded-2xl bg-surface-card p-4 shadow-panel ring-1 ring-border">
        <p className="text-sm font-semibold text-text-900">Forma de pago</p>
        <FormularioPago
          montoAPagar={total}
          moneda={MONEDA}
          pago={pago}
          onCambiar={(parcial) => setPago((previo) => ({ ...previo, ...parcial }))}
        />
      </section>

      <AvisoCambiosViaje />

      <div className="mt-2 flex flex-col-reverse items-stretch gap-3 border-t border-border-subtle pt-4 sm:flex-row sm:items-center sm:justify-between">
        <Button variant="outline" disabled={procesando || ventaRegistrada !== null} onClick={() => irA('pasajeros')} iconLeft={<ArrowLeft className="h-4 w-4" aria-hidden="true" />}>
          Atrás
        </Button>
        <Button variant="accent" disabled={!listo || procesando} onClick={() => void confirmar()} iconLeft={<Wallet className="h-4 w-4" aria-hidden="true" />}>
          {procesando ? 'Procesando…' : ventaRegistrada ? 'Registrar nuevo intento' : 'Registrar venta y cobrar'}
        </Button>
      </div>
    </div>
  )
}