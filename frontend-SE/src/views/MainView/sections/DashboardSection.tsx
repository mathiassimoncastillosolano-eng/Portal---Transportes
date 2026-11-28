import { DashboardComercial } from '@/features/dashboard/comercial/DashboardComercial'
import { DATOS_EJEMPLO, FECHA_CORTE } from '@/features/dashboard/comercial/datosEjemplo'
import type { SeccionComercial } from '@/features/dashboard/comercial/estadoComercial'
import { useUIStore } from '@/stores/uiStore'

/** Ids del menú lateral (grupo Gerencia) para cada pantalla. */
const SECCION_MENU: Record<SeccionComercial, string> = {
  resumen: 'dashboard',
  canales: 'ventas-canal',
  rutas: 'rutas-ocupacion',
}

export function DashboardSection({ seccion }: { seccion: SeccionComercial }) {
  const setActiveSection = useUIStore((s) => s.setActiveSection)
  return (
    <DashboardComercial
      dias={DATOS_EJEMPLO}
      fechaCorte={FECHA_CORTE}
      modoEjemplo
      integrado
      seccion={seccion}
      onNavegar={(destino) => setActiveSection(SECCION_MENU[destino])}
    />
  )
}
