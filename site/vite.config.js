import { createReadStream, statSync } from 'node:fs';
import { stat } from 'node:fs/promises';
import { pipeline } from 'node:stream/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';
import { configuredApk } from './scripts/apk.mjs';
import config from './config/game.json' with { type: 'json' };
import { validateGameConfig } from './src/features/game/validate-config.js';

const textures = fileURLToPath(new URL('./src/assets/game-textures/', import.meta.url));
validateGameConfig(config, (src) => statSync(join(textures, src), { throwIfNoEntry: false })?.isFile());

const pages = ['index.html', 'features/index.html', 'play/index.html', 'download/index.html'];

export default defineConfig({
  base: './',
  plugins: [{
    name: 'local-medkit-apk',
    apply: 'serve',
    configureServer(server) {
      const apk = configuredApk ?? fileURLToPath(new URL('../app/build/outputs/apk/debug/app-debug.apk', import.meta.url));
      server.middlewares.use('/download/my-medkit.apk', async (request, response, next) => {
        if (request.method !== 'GET' && request.method !== 'HEAD') return next();

        let file;
        try {
          file = await stat(apk);
          if (!file.isFile()) return next();
        } catch {
          response.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
          response.end('Соберите :app:assembleDebug или передайте путь к APK через MEDKIT_APK.');
          return;
        }

        response.writeHead(200, {
          'Content-Type': 'application/vnd.android.package-archive',
          'Content-Disposition': 'attachment; filename="my-medkit.apk"',
          'Content-Length': file.size,
        });
        if (request.method === 'HEAD') return response.end();
        await pipeline(createReadStream(apk), response).catch(() => response.destroy());
      });
    },
  }],
  build: {
    rollupOptions: {
      input: pages.map((page) => fileURLToPath(new URL(page, import.meta.url))),
    },
  },
});
