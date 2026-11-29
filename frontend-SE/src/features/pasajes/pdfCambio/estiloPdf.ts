import logoClaro from '@/assets/logo/logo-claro.png'

// Colores y logo que comparten el PDF del boleto y la constancia de cambio de viaje.

export type Color = [number, number, number]

export const AZUL: Color = [10, 75, 91]
export const GRIS: Color = [83, 102, 112]
export const VERDE: Color = [16, 185, 129]
export const VERDE_OSCURO: Color = [21, 128, 61]

export async function cargarLogo(): Promise<string | null> {
  try {
    const blob = await (await fetch(logoClaro)).blob()
    return await new Promise<string>((resolver, rechazar) => {
      const lector = new FileReader()
      lector.onload = () => resolver(lector.result as string)
      lector.onerror = () => rechazar(lector.error)
      lector.readAsDataURL(blob)
    })
  } catch {
    return null // sin logo el PDF se genera igual
  }
}
