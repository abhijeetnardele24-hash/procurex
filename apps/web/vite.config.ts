import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// ---------------------------------------------------------------------------
// ngrok support: accept an optional NGROK_HOST env-var so the Vite dev/preview
// server allows the public tunnel hostname without opening allowedHosts: true.
// Accepts either a bare hostname  (example.ngrok-free.app)
//          or a full URL          (https://example.ngrok-free.app)
// ---------------------------------------------------------------------------
const ngrokHost = process.env.NGROK_HOST
  ?.replace(/^https?:\/\//, '')
  .split('/')[0]
  .trim() || undefined;

const proxyConfig = {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    secure: false,
  },
  '/actuator': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    secure: false,
  },
};

export default defineConfig({
  plugins: [react()],
  css: {
    preprocessorOptions: {
      scss: {
        silenceDeprecations: ['legacy-js-api', 'import', 'global-builtin', 'color-functions', 'if-function'],
      },
    },
  },
  server: {
    port: 5173,
    // allowedHosts is intentionally a specific list — never set to true/all.
    // localhost is always permitted; the ngrok hostname is added only when
    // NGROK_HOST is provided at startup.
    allowedHosts: ngrokHost ? ['localhost', '127.0.0.1', ngrokHost] : ['localhost', '127.0.0.1'],
    proxy: proxyConfig,
  },
  preview: {
    port: 5173,
    allowedHosts: ngrokHost ? ['localhost', '127.0.0.1', ngrokHost] : ['localhost', '127.0.0.1'],
    proxy: proxyConfig,
  },
  build: {
    outDir: 'dist',
    sourcemap: true,
  },
  test: {
    environment: 'jsdom',
    globals: true,
    include: ['src/**/*.test.{ts,tsx}'],
    exclude: ['node_modules', 'dist', 'e2e'],
  },
});
