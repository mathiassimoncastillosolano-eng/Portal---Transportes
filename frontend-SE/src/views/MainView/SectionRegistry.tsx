import { findNavContext } from '@/config/navigation'
import { ClientesSection } from './sections/ClientesSection'
import { PasajesSection } from './sections/PasajesSection'
import { DashboardLazy } from './sections/DashboardLazy'
import { RegistrarPasajeSection } from './sections/RegistrarPasajeSection'
import { SectionPlaceholder } from './sections/SectionPlaceholder'
import { PerfilView } from '@/features/perfil/PerfilView'

export function renderSection(sectionId: string) {
  if (sectionId === 'registrar-pasaje') return <RegistrarPasajeSection />
  if (sectionId === 'pasajes') return <PasajesSection />
  if (sectionId === 'clientes') return <ClientesSection />
  if (sectionId === 'dashboard') return <DashboardLazy seccion="resumen" />
  if (sectionId === 'ventas-canal') return <DashboardLazy seccion="canales" />
  if (sectionId === 'rutas-ocupacion') return <DashboardLazy seccion="rutas" />
  if (sectionId === 'perfil') return <PerfilView />

  const contexto = findNavContext(sectionId)
  if (contexto) {
    return (
      <SectionPlaceholder
        title={contexto.item.title}
        description={`${contexto.sectionLabel ?? 'Módulo'} · esta sección aún no está disponible en el MVP.`}
        icon={contexto.item.icon}
      />
    )
  }

  return (
    <SectionPlaceholder
      title="Sección no encontrada"
      description="Esta sección no está registrada en la Main View."
    />
  )
}
