import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// O build vai direto para o Spring servir em http://localhost:8080
export default defineConfig({
  plugins: [react()],
  build: { outDir: '../backend/src/main/resources/static', emptyOutDir: true },
  server: { proxy: { '/api': 'http://localhost:8080' } },
})
