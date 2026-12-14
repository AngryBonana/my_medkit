import { copyFile, mkdir, open } from 'node:fs/promises';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'vite';
import { apk } from './apk.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));

try {
  const file = await open(apk);
  try {
    const header = Buffer.alloc(4);
    await file.read(header);
    if (!header.equals(Buffer.from([0x50, 0x4b, 0x03, 0x04]))) {
      throw new Error('Файл не является APK-архивом.');
    }
  } finally {
    await file.close();
  }
} catch (error) {
  console.error(`Не удалось подготовить APK: ${apk}\n${error.message}`);
  console.error('Соберите :app:assembleDebug или передайте путь к APK через MEDKIT_APK.');
  process.exit(1);
}

await build({ root });
const downloads = resolve(root, 'dist/download');
await mkdir(downloads, { recursive: true });
await copyFile(apk, resolve(downloads, 'my-medkit.apk'));
