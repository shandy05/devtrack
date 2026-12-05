
import { StrictMode } from 'react'

import { createRoot } from 'react-dom/client'

import { BrowserRouter } from 'react-router'

import { AuthProvider } from './features/auth/AuthContext'

import App from './App'

import './index.css'

const rootElement = document.getElementById('root')

if (!rootElement) {
  throw new Error(
    'Unable to find the DevTrack root element',
  )
}

createRoot(rootElement).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <App />
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
)
