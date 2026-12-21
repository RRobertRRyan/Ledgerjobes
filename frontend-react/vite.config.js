import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Em desenvolvimento, /api é repassado ao Spring Boot (porta 8080).
// Se o backend estiver em outra porta, defina BACKEND_URL (ex.: BACKEND_URL=http://localhost:8081).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': process.env.BACKEND_URL ?? 'http://localhost:8080',
    },
  },
});
