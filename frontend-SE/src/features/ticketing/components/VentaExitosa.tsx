import { CircleCheck } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { formatearMoneda } from '@/utils/formato'
import type { ResultadoPagoVenta, VentaRegistrada } from '@/types/venta'
import { AvisoCambiosViaje } from './AvisoCambiosViaje'

interface VentaExitosaProps {
  venta: VentaRegistrada
  pago: ResultadoPagoVenta
  onNuevaVenta: () => void
}

export function VentaExitosa({ venta, pago, onNuevaVenta }: VentaExitosaProps) {
  return (
    <div className="mx-auto flex max-w-xl flex-col items-center py-4 text-center">
      <span className="animate-check-pop flex h-14 w-14 items-center justify-center rounded-full bg-status-ok/15 text-accent-text">
        <CircleCheck className="h-7 w-7" aria-hidden="true" />
      </span>
      <h3 className="mt-4 font-display text-2xl font-semibold text-text-900">Venta pagada</h3>
      <p className="mt-1 text-sm text-text-500">Código de venta {venta.codigoVenta} · {pago.metodo}</p>

      <ul className="mt-6 w-full divide-y divide-border-subtle rounded-2xl border border-border bg-surface-card px-5 text-left shadow-panel">
        {venta.pasajes.map((p) => (
          <li key={p.idPasaje} className="flex items-center justify-between gap-3 py-3 text-sm">
            <span className="min-w-0">
              <span className="block truncate font-medium text-text-900">{p.pasajero}</span>
              <span className="block text-xs tabular-nums text-text-500">DNI {p.documento} · Asiento {p.asiento}</span>
            </span>
            <span className="shrink-0 font-semibold tabular-nums text-text-900">{formatearMoneda(p.precio)}</span>
          </li>
        ))}
        <li className="flex items-center justify-between py-3 text-sm">
          <span className="font-semibold text-text-700">Total cobrado</span>
          <span className="font-display text-base font-semibold tabular-nums text-text-900">{formatearMoneda(venta.montoTotal)}</span>
        </li>
      </ul>

      <AvisoCambiosViaje className="mt-4 text-left" />

      <Button className="mt-6" variant="accent" onClick={onNuevaVenta}>
        Nueva venta
      </Button>
    </div>
  )
}