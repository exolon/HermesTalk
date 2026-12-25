import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVE_FILE_SCOPE, type DriveConfig } from './driveConfig';
import { DriveError, type GisTokenResponse, type GoogleWindowGlobals } from './driveTypes';
import {
  clearDriveSession,
  getValidAccessToken,
  hasCachedAccessToken,
  invalidateAccessToken,
  TOKEN_EXPIRY_BUFFER_MS,
  withDriveAuthRetry,
} from './gisAuth';

const TEST_CONFIG: DriveConfig = {
  clientId: '1234567890-test.example.invalid',
  apiKey: 'test-api-key',
  appId: '1234567890',
};

function createMockGisWindow(handler: (prompt: string) => GisTokenResponse | 'popup_closed') {
  const revokeSpy = vi.fn((_token: string, done?: () => void) => done?.());
  const hasGrantedSpy = vi.fn(() => true);
  const requestPrompts: string[] = [];

  const win: GoogleWindowGlobals = {
    google: {
      accounts: {
        oauth2: {
          initTokenClient: vi.fn(({ scope, callback, error_callback }) => {
            expect(scope).toBe(DRIVE_FILE_SCOPE);
            return {
              requestAccessToken: (override?: { prompt?: string }) => {
                const prompt = override?.prompt ?? '';
                requestPrompts.push(prompt);
                const result = handler(prompt);
                if (result === 'popup_closed') {
                  error_callback?.({ type: 'popup_closed' });
                } else {
                  callback(result);
                }
              },
            };
          }),
          hasGrantedAllScopes: hasGrantedSpy,
          revoke: revokeSpy,
        },
      },
    },
  };

  return { win, revokeSpy, hasGrantedSpy, requestPrompts };
}

describe('gisAuth', () => {
  beforeEach(() => {
    invalidateAccessToken();
  });

  it('caches token strictly in memory, respects 60s expiry buffer, and writes zero browser storage', async () => {
    let clock = 1_000_000;
    let issued = 0;
    const { win, requestPrompts } = createMockGisWindow(() => ({
      access_token: `tok-${++issued}`,
      expires_in: 3600,
    }));

    const storageSetSpy = vi.fn();
    const prevLocal = (globalThis as Record<string, unknown>).localStorage;
    const prevSession = (globalThis as Record<string, unknown>).sessionStorage;
    (globalThis as Record<string, unknown>).localStorage = { setItem: storageSetSpy };
    (globalThis as Record<string, unknown>).sessionStorage = { setItem: storageSetSpy };

    try {
      const deps = { win, config: TEST_CONFIG, now: () => clock };
      const t1 = await getValidAccessToken({ deps });
      expect(t1).toBe('tok-1');
      expect(hasCachedAccessToken(() => clock)).toBe(true);

      // Still valid before the 60s expiry skew buffer
      clock += 3_600_000 - TOKEN_EXPIRY_BUFFER_MS - 1_000;
      const t2 = await getValidAccessToken({ deps });
      expect(t2).toBe('tok-1');
      expect(requestPrompts).toHaveLength(1);

      // Inside 60s buffer -> automatically requests a fresh token
      clock += 2_000;
      expect(hasCachedAccessToken(() => clock)).toBe(false);
      const t3 = await getValidAccessToken({ deps });
      expect(t3).toBe('tok-2');
      expect(requestPrompts).toHaveLength(2);
      expect(storageSetSpy).not.toHaveBeenCalled();
    } finally {
      (globalThis as Record<string, unknown>).localStorage = prevLocal;
      (globalThis as Record<string, unknown>).sessionStorage = prevSession;
    }
  });

  it('throws SCOPE_DENIED when user unchecks drive.file permission', async () => {
    const { win, hasGrantedSpy } = createMockGisWindow(() => ({
      access_token: 'tok-unscoped',
      expires_in: 3600,
    }));
    hasGrantedSpy.mockReturnValue(false);

    await expect(
      getValidAccessToken({ deps: { win, config: TEST_CONFIG } }),
    ).rejects.toMatchObject({
      name: 'DriveError',
      code: 'SCOPE_DENIED',
    });
    expect(hasCachedAccessToken()).toBe(false);
  });

  it('maps popup_closed and access_denied to AUTH_CANCELLED', async () => {
    const closed = createMockGisWindow(() => 'popup_closed');
    await expect(
      getValidAccessToken({ deps: { win: closed.win, config: TEST_CONFIG } }),
    ).rejects.toMatchObject({ code: 'AUTH_CANCELLED' });

    const denied = createMockGisWindow(() => ({ error: 'access_denied' }));
    await expect(
      getValidAccessToken({ deps: { win: denied.win, config: TEST_CONFIG } }),
    ).rejects.toMatchObject({ code: 'AUTH_CANCELLED' });
  });

  it('retries once on 401 TOKEN_EXPIRED and does not infinite-loop if retry also fails with 401', async () => {
    let issued = 0;
    const { win, requestPrompts } = createMockGisWindow(() => ({
      access_token: `tok-${++issued}`,
      expires_in: 3600,
    }));
    const deps = { win, config: TEST_CONFIG };

    let attempts = 0;
    const result = await withDriveAuthRetry(async (token) => {
      attempts++;
      if (attempts === 1) {
        expect(token).toBe('tok-1');
        throw new DriveError('TOKEN_EXPIRED', 'Unauthorized', 401);
      }
      expect(token).toBe('tok-2');
      return 'ok';
    }, deps);

    expect(result).toBe('ok');
    expect(attempts).toBe(2);
    expect(requestPrompts).toEqual(['', 'consent']);

    // Persistent 401 should fail after exactly 1 retry (no infinite loop)
    let persistentAttempts = 0;
    await expect(
      withDriveAuthRetry(async () => {
        persistentAttempts++;
        throw new DriveError('TOKEN_EXPIRED', 'Still expired', 401);
      }, deps),
    ).rejects.toMatchObject({ code: 'TOKEN_EXPIRED' });
    expect(persistentAttempts).toBe(2);
  });

  it('calls google.accounts.oauth2.revoke only on explicit clearDriveSession()', async () => {
    const { win, revokeSpy } = createMockGisWindow(() => ({
      access_token: 'tok-active',
      expires_in: 3600,
    }));
    const deps = { win, config: TEST_CONFIG };

    await getValidAccessToken({ deps });
    expect(revokeSpy).not.toHaveBeenCalled();

    // Local invalidation does NOT call revoke
    invalidateAccessToken();
    expect(revokeSpy).not.toHaveBeenCalled();

    // Re-acquire and explicitly disconnect -> calls revoke once
    await getValidAccessToken({ deps });
    await clearDriveSession(deps);
    expect(revokeSpy).toHaveBeenCalledTimes(1);
    expect(revokeSpy).toHaveBeenCalledWith('tok-active', expect.any(Function));
    expect(hasCachedAccessToken()).toBe(false);
  });
});
