import { useEffect } from 'react'
import { createPortal } from 'react-dom'
import { ArrowRight, Check, Lock, ShieldCheck, X } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Avatar } from '@/components/ui/Avatar'
import { cn } from '@/utils/cn'

export interface CambioPerfil {
  etiqueta: string
  antes: string
  despues: string
}

interface ConfirmarCambiosModalProps {
  open: boolean
  cambios: CambioPerfil[]
  nombre: string
  correo: string
  guardando: boolean
  onConfirmar: () => void
  onCancelar: () => void
  /** Texto del recuadro de advertencia (cambia según lo que se confirma). */
  aviso?: string
}

const AVISO_POR_DEFECTO = 'Este cambio se aplicará de inmediato. Si no lo reconoces, cancela y cambia tu contraseña desde esta misma sección.'

const legible = (valor: string) => valor || 'Sin registrar'

export function ConfirmarCambiosModal({ open, cambios, nombre, correo, guardando, onConfirmar, onCancelar, aviso = AVISO_POR_DEFECTO }: ConfirmarCambiosModalProps) {
  useEffect(() => {
    if (!open) return
    document.body.style.overflow = 'hidden'
    const alTeclear = (evento: KeyboardEvent) => {
      if (evento.key !== 'Escape' || guardando) return
      evento.stopPropagation()
      onCancelar()
    }
    window.addEventListener('keydown', alTeclear, true)
    return () => {
      document.body.style.overflow = ''
      window.removeEventListener('keydown', alTeclear, true)
    }
  }, [open, guardando, onCancelar])

  if (!open) return null

  return createPortal(
    <div className="fixed inset-0 z-[100] flex items-center justify-center p-4">
      <div className="animate-fade-in absolute inset-0 bg-scrim backdrop-blur-sm" onClick={guardando ? undefined : onCancelar} aria-hidden="true" />
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="confirmar-cambios-titulo"
        aria-describedby="confirmar-cambios-descripcion"
        className="animate-scale-in relative w-full max-w-md overflow-hidden rounded-3xl border border-border bg-surface-card shadow-flyout"
      >
        <div
          className="relative overflow-hidden px-7 pb-12 pt-8"
          style={{ backgroundImage: 'linear-gradient(135deg, color-mix(in srgb, var(--color-accent-500) 38%, transparent), color-mix(in srgb, var(--color-accent-400) 10%, transparent) 55%, transparent)' }}
        >
          <div
            className="pointer-events-none absolute -right-10 -top-12 h-40 w-40 rounded-full opacity-60 blur-2xl"
            style={{ background: 'radial-gradient(circle, color-mix(in srgb, var(--color-accent-400) 55%, transparent), transparent 70%)' }}
          />
          <div
            className="pointer-events-none absolute -left-8 bottom-0 h-24 w-24 rounded-full opacity-40 blur-2xl"
            style={{ background: 'radial-gradient(circle, color-mix(in srgb, var(--color-accent-500) 50%, transparent), transparent 70%)' }}
          />
          <button
            type="button"
            onClick={onCancelar}
            disabled={guardando}
            aria-label="Cerrar"
            className="absolute right-4 top-4 rounded-full p-1.5 text-text-500 transition-colors hover:bg-surface-card/60 hover:text-text-900 disabled:pointer-events-none disabled:opacity-40"
          >
            <X className="h-4 w-4" />
          </button>
          <div className="relative inline-flex h-14 w-14 items-center justify-center rounded-2xl bg-surface-card shadow-panel ring-1 ring-border">
            <span className="absolute inset-0 rounded-2xl opacity-25" style={{ background: 'linear-gradient(135deg, var(--color-accent-400), var(--color-accent-500))' }} />
            <ShieldCheck className="relative h-7 w-7 text-accent-text" aria-hidden="true" />
          </div>
          <p className="relative mt-5 text-[11px] font-bold uppercase tracking-[0.18em] text-accent-text">Verificación de seguridad</p>
          <h2 id="confirmar-cambios-titulo" className="relative mt-1.5 font-display text-2xl font-bold tracking-tight text-text-900">
            Confirma tus cambios
          </h2>
          <p id="confirmar-cambios-descripcion" className="relative mt-1.5 text-sm text-text-500">
            Revisa la información antes de guardarla en tu cuenta.
          </p>
        </div>

        <div className="-mt-6 space-y-4 px-7 pb-7">
          <div className="rounded-2xl border border-border bg-surface-card p-4 shadow-sm">
            <div className="flex items-center gap-3">
              <Avatar name={nombre} size="md" />
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold text-text-900">{nombre}</p>
                <p className="truncate text-xs text-text-500">{correo}</p>
              </div>
              <span className="ml-auto inline-flex shrink-0 items-center gap-1 rounded-full bg-surface-sunken px-2.5 py-1 text-[11px] font-semibold text-text-700">
                <Lock className="h-3 w-3" aria-hidden="true" />
                Sesión activa
              </span>
            </div>

            <ul className="mt-4 space-y-3 border-t border-border pt-4">
              {cambios.map((cambio) => (
                <li key={cambio.etiqueta}>
                  <p className="text-[11px] font-bold uppercase tracking-[0.14em] text-text-500">{cambio.etiqueta}</p>
                  <div className="mt-1.5 flex items-center gap-2">
                    <span className={cn('min-w-0 flex-1 truncate rounded-lg bg-surface-sunken px-3 py-2 text-sm text-text-500', cambio.antes && 'line-through')}>
                      {legible(cambio.antes)}
                    </span>
                    <ArrowRight className="h-4 w-4 shrink-0 text-text-400" aria-hidden="true" />
                    <span
                      className="min-w-0 flex-1 truncate rounded-lg px-3 py-2 text-sm font-semibold text-accent-text"
                      style={{
                        background: 'color-mix(in srgb, var(--color-accent-500) 12%, transparent)',
                        boxShadow: 'inset 0 0 0 1px color-mix(in srgb, var(--color-accent-500) 35%, transparent)',
                      }}
                    >
                      {legible(cambio.despues)}
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          </div>

          <div
            className="flex items-start gap-3 rounded-2xl px-4 py-3 text-xs leading-relaxed text-text-700"
            style={{ background: 'color-mix(in srgb, var(--color-warning-500) 12%, transparent)' }}
          >
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-warning-500" aria-hidden="true" />
            <p>{aviso}</p>
          </div>

          <div className="flex flex-col-reverse gap-2 pt-1 sm:flex-row sm:justify-end">
            <Button type="button" variant="outline" size="lg" disabled={guardando} onClick={onCancelar}>
              Revisar de nuevo
            </Button>
            <Button type="button" variant="accent" size="lg" loading={guardando} onClick={onConfirmar} iconLeft={<Check size={16} />}>
              Confirmar y guardar
            </Button>
          </div>
        </div>
      </div>
    </div>,
    document.body,
  )
}
