import { lazy, Suspense } from 'react'
import { LoadingState } from '@/components/feedback/LoadingState'
import type { SeccionComercial } from '@/features/dashboard/comercial/estadoComercial'

// El Dashboard arrastra la librería de gráficos: se carga bajo demanda.
const DashboardSection = lazy(() =>
  import('./DashboardSection').then((m) => ({ default: m.DashboardSection })),
)

export function DashboardLazy({ seccion = 'resumen' }: { seccion?: SeccionComercial }) {
  return (
    <Suspense fallback={<LoadingState label="Cargando dashboard…" />}>
      <DashboardSection seccion={seccion} />
    </Suspense>
  )
}
