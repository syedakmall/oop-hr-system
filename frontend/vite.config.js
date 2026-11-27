import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The browser calls /api on the same origin; Vite forwards it to the Java backend.
// This lets the app work through a tunnel (e.g. https://oop.gelung.dev) without exposing port 8080.
const proxy = { '/api': { target: 'http://localhost:8080', changeOrigin: true } }
const allowedHosts = ['oop.gelung.dev']

// https://vite.dev/config/
export default defineConfig({
  devtools: {
    // Remove this `apply` property to enable devtools for build as well
    apply: 'serve',
  },
  plugins: [react()],
  server: { proxy, allowedHosts },
  preview: { port: 4173, strictPort: true, proxy, allowedHosts },
})
