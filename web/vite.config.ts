import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  // GitHub Pages serves a project under its name, for example /LocalPulse/.
  base: process.env.BASE_PATH ?? '/',
  plugins: [react()],
  // Keeps the browser's host, or the API takes this page for another site and refuses to write.
  server: { proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } } },
});
