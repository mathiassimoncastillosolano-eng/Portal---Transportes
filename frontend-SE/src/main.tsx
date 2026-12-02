import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App } from './app/App' // trae la app
import { StartupGate } from './app/guards/StartupGate' //se verifica que el backend esté disponible
import './index.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode> {/* modo de react que avisa de errores mientras se programa*/}
    <StartupGate> {/* Revisa que el servidor esté encendido*/}
      <App /> 
    </StartupGate>
  </StrictMode>,
)
