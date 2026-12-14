import { resolve } from 'node:path';

const apkPath = process.env.MEDKIT_APK?.trim();

export const configuredApk = apkPath ? resolve(apkPath) : null;
