import { Info } from 'lucide-react'

export const TEXTO_CAMBIOS_VIAJE =
  'Cambios de viaje: se hacen en agencia hasta 6 horas antes de la salida. Debe acudir el pasajero con su DNI y su boleto, ' +
  'o un tercero con su DNI, copia del DNI del pasajero, el boleto y una carta poder simple firmada por el pasajero. ' +
  'Si el nuevo viaje cuesta más, se paga la diferencia; si cuesta menos, no hay devolución.'

export function AvisoCambiosViaje({ className }: { className?: string }) {
  return (
    <div className={`flex items-start gap-2.5 rounded-xl border border-border bg-surface-sunken px-4 py-3 text-xs text-text-500 ${className ?? ''}`} role="note">
      <Info className="mt-0.5 h-4 w-4 shrink-0 text-text-400" aria-hidden="true" />
      <p>{TEXTO_CAMBIOS_VIAJE}</p>
    </div>
  )
}