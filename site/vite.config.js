import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const here = fileURLToPath(new URL('.', import.meta.url));
const motionRoot = resolve(here, 'app/fluid/motion-src');

export default defineConfig({
  root: resolve(here, 'app'),
  base: '/folio/',
  publicDir: resolve(here, 'public'),
  plugins: [react()],
  resolve: {
    alias: [
      { find: /^@usefluid\/motion\/react$/, replacement: resolve(motionRoot, 'react.tsx') },
      { find: /^@usefluid\/motion$/, replacement: resolve(motionRoot, 'index.ts') },
    ],
  },
  build: {
    outDir: resolve(here, 'dist'),
    emptyOutDir: true,
    sourcemap: false,
  },
});
