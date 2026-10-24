import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router-dom'
import './index.css'
import { AppProviders } from './app/providers/AppProviders.tsx'
import { router } from './app/router.tsx'

// Tối ưu PWA như app native: Chặn cử chỉ zoom 2 ngón tay (gesture) trên Safari iOS mà không ảnh hưởng tới cuộn (scroll)
if (typeof document !== 'undefined') {
  document.addEventListener('gesturestart', (e) => e.preventDefault())
  document.addEventListener('gesturechange', (e) => e.preventDefault())
  document.addEventListener('gestureend', (e) => e.preventDefault())
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>
  </StrictMode>,
)