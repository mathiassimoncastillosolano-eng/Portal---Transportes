import { Building2 } from 'lucide-react'
import type { DatosComercial } from '@/types/dashboardComercial'

/** Etiqueta junto al selector de período: de dónde salen las cifras. */
export function EtiquetaDatos({ modoEjemplo, entorno }: { modoEjemplo: boolean; entorno: DatosComercial['entorno'] }) {
  if (modoEjemplo) return <span className="rounded-full bg-warning-50 px-3 py-1.5 text-xs font-bold text-warning-text">Datos de ejemplo</span>
  if (entorno === 'SANDBOX') return <span className="rounded-full bg-surface-sunken px-3 py-1.5 text-xs font-bold text-text-700" title="Compras hechas con pagos de prueba (SANDBOX)">Compras de prueba</span>
  return null
}

/** Aviso mientras el Sistema Empresarial no registre ventas de mostrador. */
export function AvisoSinVentasAgencia() {
  return (
    <p className="flex items-start gap-2 rounded-xl border border-border bg-surface-sunken px-4 py-3 text-sm text-text-700">
      <Building2 size={18} className="mt-0.5 shrink-0" style={{ color: 'var(--canal-agencia)' }} aria-hidden="true" />
      <span>El canal <strong className="text-text-900">Agencia</strong> aparece en cero porque el Sistema Empresarial todavía no registra ventas de mostrador. Las cifras se llenarán solas cuando se habilite la venta en agencia.</span>
    </p>
  )
}
