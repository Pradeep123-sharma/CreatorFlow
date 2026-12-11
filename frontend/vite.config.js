import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'
import { cwd } from 'node:process'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, cwd(), '')
  const backendUrl = env.APP_BACKEND_URL || 'http://localhost:8080'

  return {
    devtools: {
      apply: 'serve',
    },
    plugins: [react(), tailwindcss()],
    server: {
      proxy: {
        '/api': {
          target: backendUrl,
          changeOrigin: true,
        },
        '/login': {
          target: backendUrl,
          changeOrigin: true,
          bypass(request) {
            if (request.method === 'GET') return '/index.html'
          },
        },
        '/logout': {
          target: backendUrl,
          changeOrigin: true,
        },
      },
    },
  }
})
