import { DRIVE_FILE_SCOPE, getDriveConfig, type DriveConfig } from './driveConfig';
import {
  DriveError,
  type GisErrorResponse,
  type GisTokenResponse,
  type GoogleWindowGlobals,
} from './driveTypes';

export const TOKEN_EXPIRY_BUFFER_MS = 60_000;

interface CachedToken {
  accessToken: string;
  expiresAt: number;
}

export interface GisAuthDeps {
  win?: GoogleWindowGlobals;
  config?: DriveConfig | null;
  now?: () => number;
}

// Strictly in-memory token cache — never written to localStorage, sessionStorage, IndexedDB, or cookies.
let cachedToken: CachedToken | null = null;

function getDefaultWindow(): GoogleWindowGlobals {
  return globalThis as unknown as GoogleWindowGlobals;
}

export function invalidateAccessToken(): void {
  cachedToken = null;
}

export function hasCachedAccessToken(now: () => number = Date.now): boolean {
  return cachedToken !== null && now() < cachedToken.expiresAt;
}

function mapGisError(resp: GisTokenResponse): DriveError {
  const err = (resp.error ?? '').toLowerCase();
  if (err === 'access_denied' || err === 'popup_closed' || err === 'popup_closed_by_user') {
    return new DriveError('AUTH_CANCELLED', resp.error_description || 'Google sign-in cancelled.');
  }
  return new DriveError('UNKNOWN', resp.error_description || resp.error || 'Google sign-in failed.');
}

function mapGisPopupError(err: GisErrorResponse): DriveError {
  if (err.type === 'popup_closed' || err.type === 'popup_failed_to_open') {
    return new DriveError('AUTH_CANCELLED', err.message || 'Google sign-in popup was closed.');
  }
  return new DriveError('UNKNOWN', err.message || 'Google sign-in error.');
}

export function getValidAccessToken(options?: {
  forcePrompt?: boolean;
  deps?: GisAuthDeps;
}): Promise<string> {
  const forcePrompt = options?.forcePrompt ?? false;
  const deps = options?.deps ?? {};
  const now = deps.now ?? Date.now;
  const win = deps.win ?? getDefaultWindow();
  const config = deps.config !== undefined ? deps.config : getDriveConfig();

  if (!config) {
    return Promise.reject(new DriveError('NOT_CONFIGURED', 'Google Drive is not configured.'));
  }

  if (!forcePrompt && cachedToken && now() < cachedToken.expiresAt) {
    return Promise.resolve(cachedToken.accessToken);
  }

  const oauth2 = win.google?.accounts?.oauth2;
  if (!oauth2) {
    return Promise.reject(
      new DriveError('SCRIPT_LOAD_FAILED', 'Google Identity Services is not loaded.'),
    );
  }

  return new Promise<string>((resolve, reject) => {
    const client = oauth2.initTokenClient({
      client_id: config.clientId,
      scope: DRIVE_FILE_SCOPE,
      callback: (resp: GisTokenResponse) => {
        if (resp.error) {
          reject(mapGisError(resp));
          return;
        }
        if (
          typeof oauth2.hasGrantedAllScopes === 'function' &&
          !oauth2.hasGrantedAllScopes(resp, DRIVE_FILE_SCOPE)
        ) {
          cachedToken = null;
          reject(
            new DriveError(
              'SCOPE_DENIED',
              'Google Drive file permission (drive.file) was not granted.',
            ),
          );
          return;
        }
        if (!resp.access_token) {
          reject(new DriveError('UNKNOWN', 'No access token returned by Google.'));
          return;
        }
        const expiresInSec = Number(resp.expires_in);
        const ttlMs = Number.isFinite(expiresInSec) && expiresInSec > 0 ? expiresInSec * 1000 : 3_600_000;
        cachedToken = {
          accessToken: resp.access_token,
          expiresAt: now() + Math.max(0, ttlMs - TOKEN_EXPIRY_BUFFER_MS),
        };
        resolve(resp.access_token);
      },
      error_callback: (err: GisErrorResponse) => {
        reject(mapGisPopupError(err));
      },
    });

    client.requestAccessToken({ prompt: forcePrompt ? 'consent' : '' });
  });
}

export async function withDriveAuthRetry<T>(
  operation: (accessToken: string) => Promise<T>,
  deps?: GisAuthDeps,
): Promise<T> {
  const token = await getValidAccessToken({ forcePrompt: false, deps });
  try {
    return await operation(token);
  } catch (err) {
    if (err instanceof DriveError && err.code === 'TOKEN_EXPIRED') {
      invalidateAccessToken();
      const freshToken = await getValidAccessToken({ forcePrompt: true, deps });
      return await operation(freshToken);
    }
    throw err;
  }
}

/**
 * Clears the in-memory token and revokes it via GIS.
 * Call ONLY from an explicit "Disconnect Google Drive" user action — never on closing a board.
 */
export async function clearDriveSession(deps: GisAuthDeps = {}): Promise<void> {
  const tokenToRevoke = cachedToken?.accessToken ?? null;
  cachedToken = null;

  if (!tokenToRevoke) return;
  const win = deps.win ?? getDefaultWindow();
  const revoke = win.google?.accounts?.oauth2?.revoke;
  if (typeof revoke !== 'function') return;

  await new Promise<void>((resolve) => {
    revoke(tokenToRevoke, () => resolve());
  });
}
