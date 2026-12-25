export const DRIVE_FILE_SCOPE = 'https://www.googleapis.com/auth/drive.file';

export interface DriveConfig {
  clientId: string;
  apiKey: string;
  appId: string;
}

export interface DriveEnvLike {
  VITE_GOOGLE_CLIENT_ID?: string;
  VITE_GOOGLE_PICKER_API_KEY?: string;
  VITE_GOOGLE_APP_ID?: string;
}

function readDefaultEnv(): DriveEnvLike {
  return {
    VITE_GOOGLE_CLIENT_ID: import.meta.env.VITE_GOOGLE_CLIENT_ID,
    VITE_GOOGLE_PICKER_API_KEY: import.meta.env.VITE_GOOGLE_PICKER_API_KEY,
    VITE_GOOGLE_APP_ID: import.meta.env.VITE_GOOGLE_APP_ID,
  };
}

function deriveAppIdFromClientId(clientId: string): string {
  const match = /^(\d+)-/.exec(clientId);
  return match?.[1] ?? '';
}

export function getDriveConfig(env: DriveEnvLike = readDefaultEnv()): DriveConfig | null {
  const clientId = (env.VITE_GOOGLE_CLIENT_ID ?? '').trim();
  const apiKey = (env.VITE_GOOGLE_PICKER_API_KEY ?? '').trim();
  if (!clientId || !apiKey) {
    return null;
  }
  const explicitAppId = (env.VITE_GOOGLE_APP_ID ?? '').trim();
  const appId = explicitAppId || deriveAppIdFromClientId(clientId);
  return { clientId, apiKey, appId };
}

export function isDriveConfigured(env?: DriveEnvLike): boolean {
  return getDriveConfig(env) !== null;
}
