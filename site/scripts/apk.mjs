import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const apk = process.env.MEDKIT_APK
  ? resolve(process.env.MEDKIT_APK)
  : fileURLToPath(new URL('../../app/build/outputs/apk/debug/app-debug.apk', import.meta.url));
