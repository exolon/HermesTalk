import { describe, expect, it } from 'vitest';
import { DRIVE_FILE_SCOPE, getDriveConfig, isDriveConfigured } from './driveConfig';

describe('driveConfig', () => {
  it('uses strictly the narrow drive.file OAuth scope', () => {
    expect(DRIVE_FILE_SCOPE).toBe('https://www.googleapis.com/auth/drive.file');
  });

  it('returns null / disabled when env vars are missing, empty, or partial', () => {
    expect(isDriveConfigured({})).toBe(false);
    expect(getDriveConfig({})).toBeNull();

    expect(
      isDriveConfigured({
        VITE_GOOGLE_CLIENT_ID: '   ',
        VITE_GOOGLE_PICKER_API_KEY: '   ',
      }),
    ).toBe(false);

    expect(
      isDriveConfigured({
        VITE_GOOGLE_CLIENT_ID: '1234567890-abc.example.invalid',
      }),
    ).toBe(false);

    expect(
      isDriveConfigured({
        VITE_GOOGLE_PICKER_API_KEY: 'fake-key-only',
      }),
    ).toBe(false);
  });

  it('derives numeric appId from clientId prefix when VITE_GOOGLE_APP_ID is unset', () => {
    const config = getDriveConfig({
      VITE_GOOGLE_CLIENT_ID: ' 987654321098-testclient.example.invalid ',
      VITE_GOOGLE_PICKER_API_KEY: ' fake-picker-api-key ',
    });

    expect(isDriveConfigured({
      VITE_GOOGLE_CLIENT_ID: '987654321098-testclient.example.invalid',
      VITE_GOOGLE_PICKER_API_KEY: 'fake-picker-api-key',
    })).toBe(true);
    expect(config).toEqual({
      clientId: '987654321098-testclient.example.invalid',
      apiKey: 'fake-picker-api-key',
      appId: '987654321098',
    });
  });

  it('prefers explicit VITE_GOOGLE_APP_ID when provided', () => {
    const config = getDriveConfig({
      VITE_GOOGLE_CLIENT_ID: '11111-client.example.invalid',
      VITE_GOOGLE_PICKER_API_KEY: 'fake-picker-api-key',
      VITE_GOOGLE_APP_ID: ' 22222 ',
    });

    expect(config?.appId).toBe('22222');
  });
});
