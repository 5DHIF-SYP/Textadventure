import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // Lokale Entwicklung: /api-Aufrufe an das Spring-Boot-Backend weiterleiten
    proxy: {
      // SSE-Verbindungen müssen als laufender Stream durchgereicht werden.
      '/api/realtime': { target: 'http://localhost:8080', changeOrigin: true },
      '/api': 'http://localhost:8080',
    },
  },
})
