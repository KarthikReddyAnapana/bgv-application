import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  if (env.VERCEL) {
    let url
    try { url = new URL(env.VITE_API_BASE) } catch { throw new Error('VITE_API_BASE must be an HTTPS API origin') }
    if (url.protocol !== 'https:' || url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
      throw new Error('VITE_API_BASE must be an HTTPS API origin without a path')
    }
  }
  return {
  plugins: [react()],
  server: {
    port: 5173,
    host: 'localhost',
    proxy: {
      '/api': 'http://localhost:8080'
    }
  }
  }
})
