import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// /api calls go to Spring Boot, so there are no CORS issues in dev (also from a phone on the same Wi-Fi).
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // API_TARGET lets a second copy point at another backend, e.g. API_TARGET=http://localhost:8081
    proxy: { '/api': process.env.API_TARGET || 'http://localhost:8080' },
  },
})
