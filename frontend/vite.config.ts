import path from 'node:path'
import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const backendUrl = env.VITE_BACKEND_URL ?? 'http://localhost:8081'
  return {
    plugins: [
      react(),
      tailwindcss(),
      // PWA (docs UC #12): manifest + service worker offline shell, auto-update.
      VitePWA({
        registerType: 'autoUpdate',
        includeAssets: ['favicon.svg', 'logo.svg', 'pwa-icon.svg'],
        manifest: {
          name: 'NOVERA — Nền tảng hệ sinh thái sách số',
          short_name: 'NOVERA',
          description: 'Mua sách, quản trị tri thức và tư vấn thông minh bằng AI.',
          lang: 'vi',
          start_url: '/',
          scope: '/',
          display: 'standalone',
          background_color: '#0F172A',
          theme_color: '#0F172A',
          icons: [
            { src: 'pwa-icon.svg', sizes: '192x192', type: 'image/svg+xml', purpose: 'any' },
            { src: 'pwa-icon.svg', sizes: '512x512', type: 'image/svg+xml', purpose: 'any' },
            { src: 'pwa-icon.svg', sizes: '512x512', type: 'image/svg+xml', purpose: 'maskable' },
          ],
        },
        workbox: {
          globPatterns: ['**/*.{js,css,html,svg,woff2}'],
          navigateFallback: '/index.html',
          runtimeCaching: [
            {
              urlPattern: ({ url }) => url.pathname.startsWith('/api/'),
              handler: 'NetworkFirst',
              options: {
                cacheName: 'api-cache',
                networkTimeoutSeconds: 4,
                expiration: { maxEntries: 64, maxAgeSeconds: 60 * 30 },
              },
            },
          ],
        },
      }),
    ],
    resolve: {
      alias: {
        '@': path.resolve(import.meta.dirname, 'src'),
      },
    },
    server: {
      port: 5173,
      proxy: {
        // Docs 05 §5: FE gọi API qua relative path /api, proxy tới backend
        '/api': {
          target: backendUrl,
          changeOrigin: true,
        },
      },
    },
  }
})