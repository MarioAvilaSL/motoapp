import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // En desarrollo, /api se reenvía a la API: así no hace falta configurar CORS.
    proxy: { '/api': 'http://127.0.0.1:3000' },
  },
});
