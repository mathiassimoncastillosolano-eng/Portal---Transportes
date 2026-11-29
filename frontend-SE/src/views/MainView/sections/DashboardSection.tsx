import { ErrorState } from '@/components/feedback/ErrorState'
import { LoadingState } from '@/components/feedback/LoadingState'
import { DashboardComercial } from '@/features/dashboard/comercial/DashboardComercial'
import type { SeccionComercial } from '@/features/dashboard/comercial/estadoComercial'
import { useAsyncResource } from '@/hooks/useAsyncResource'
import { dashboardComercialService } from '@/services'
import { useUIStore } from '@/stores/uiStore'

/** Ids del menú lateral (grupo Gerencia) para cada pantalla. */
const SECCION_MENU: Record<SeccionComercial, string> = {
  resumen: 'dashboard',
  canales: 'ventas-canal',
  rutas: 'rutas-ocupacion',
}

/** Pantallas de Gerencia con los datos reales del backend (GET /api/dashboard/comercial). */
export function DashboardSection({ seccion }: { seccion: SeccionComercial }) {
  const setActiveSection = useUIStore((s) => s.setActiveSection)
  // Una sola consulta trae los datos de las tres pantallas; el período y los filtros se calculan en el navegador.
  const { data, cargando, error, reintentar } = useAsyncResource('dashboard-comercial', () => dashboardComercialService.obtener())

  if (error) {
    return <ErrorState title="No pudimos cargar los datos de Gerencia" description="Revisa tu conexión e inténtalo de nuevo." onRetry={reintentar} />
  }
  if (cargando || !data) {
    return <LoadingState label="Cargando ventas…" />
  }
  return (
    <DashboardComercial
      datos={data}
      integrado
      seccion={seccion}
      onNavegar={(destino) => setActiveSection(SECCION_MENU[destino])}
    />
  )
}
