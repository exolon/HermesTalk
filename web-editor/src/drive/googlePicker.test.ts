import { describe, expect, it, vi } from 'vitest';
import type { GooglePickerResponse, GoogleWindowGlobals } from './driveTypes';
import { DRIVE_PICKER_MIME_TYPES, pickDriveBoardFile } from './googlePicker';

function createMockPickerWindow(emitResponse: (cb: (data: GooglePickerResponse) => void) => void) {
  const viewsCreated: Array<{
    viewId: string;
    includeFolders?: boolean;
    mimeTypes?: string;
    ownedByMe?: boolean;
  }> = [];
  const builderCalls: Record<string, unknown> = { views: [] as unknown[] };
  const setVisibleSpy = vi.fn();

  class FakeDocsView {
    private record: (typeof viewsCreated)[number];
    constructor(viewId: string) {
      this.record = { viewId };
      viewsCreated.push(this.record);
    }
    setIncludeFolders(include: boolean) {
      this.record.includeFolders = include;
      return this;
    }
    setMimeTypes(mimeTypes: string) {
      this.record.mimeTypes = mimeTypes;
      return this;
    }
    setOwnedByMe(ownedByMe: boolean) {
      this.record.ownedByMe = ownedByMe;
      return this;
    }
  }

  class FakePickerBuilder {
    private callback: ((data: GooglePickerResponse) => void) | null = null;
    addView(view: unknown) {
      (builderCalls.views as unknown[]).push(view);
      return this;
    }
    setOAuthToken(token: string) {
      builderCalls.oauthToken = token;
      return this;
    }
    setDeveloperKey(key: string) {
      builderCalls.developerKey = key;
      return this;
    }
    setAppId(appId: string) {
      builderCalls.appId = appId;
      return this;
    }
    setOrigin(origin: string) {
      builderCalls.origin = origin;
      return this;
    }
    setLocale(locale: string) {
      builderCalls.locale = locale;
      return this;
    }
    setCallback(cb: (data: GooglePickerResponse) => void) {
      this.callback = cb;
      return this;
    }
    build() {
      return {
        setVisible: (visible: boolean) => {
          setVisibleSpy(visible);
          if (visible && this.callback) {
            emitResponse(this.callback);
          }
        },
      };
    }
  }

  const win: GoogleWindowGlobals = {
    location: { origin: 'https://editor.hermes-talk.gr' },
    google: {
      picker: {
        Action: { PICKED: 'picked', CANCEL: 'cancel' },
        ViewId: { DOCS: 'docs' },
        DocsView: FakeDocsView as never,
        PickerBuilder: FakePickerBuilder as never,
      },
    },
  };

  return { win, viewsCreated, builderCalls, setVisibleSpy };
}

describe('googlePicker', () => {
  it('configures My Drive + Shared with me DocsViews, MIME filters, and resolves picked file', async () => {
    const { win, viewsCreated, builderCalls, setVisibleSpy } = createMockPickerWindow((cb) => {
      cb({
        action: 'picked',
        docs: [{ id: 'file-123', name: 'MyBoard.obz', mimeType: 'application/zip' }],
      });
    });

    const picked = await pickDriveBoardFile({
      accessToken: 'tok-abc',
      apiKey: 'key-xyz',
      appId: '123456',
      locale: 'el',
      win,
    });

    expect(picked).toEqual({
      fileId: 'file-123',
      name: 'MyBoard.obz',
      mimeType: 'application/zip',
    });
    expect(setVisibleSpy).toHaveBeenCalledWith(true);

    // Two DocsView tabs: My Drive (ownedByMe=true) and Shared with me (ownedByMe=false)
    expect(viewsCreated).toEqual([
      {
        viewId: 'docs',
        includeFolders: true,
        mimeTypes: DRIVE_PICKER_MIME_TYPES,
        ownedByMe: true,
      },
      {
        viewId: 'docs',
        includeFolders: true,
        mimeTypes: DRIVE_PICKER_MIME_TYPES,
        ownedByMe: false,
      },
    ]);
    expect(builderCalls.oauthToken).toBe('tok-abc');
    expect(builderCalls.developerKey).toBe('key-xyz');
    expect(builderCalls.appId).toBe('123456');
    expect(builderCalls.origin).toBe('https://editor.hermes-talk.gr');
    expect(builderCalls.locale).toBe('el');
  });

  it('resolves null when the user cancels Google Picker', async () => {
    const { win } = createMockPickerWindow((cb) => {
      cb({ action: 'cancel' });
    });

    const picked = await pickDriveBoardFile({
      accessToken: 'tok-abc',
      apiKey: 'key-xyz',
      appId: '123456',
      locale: 'en',
      win,
    });

    expect(picked).toBeNull();
  });

  it('includes application/zip and OpenBoard .obz/.obf MIME types in DRIVE_PICKER_MIME_TYPES', () => {
    const mimeTypes = DRIVE_PICKER_MIME_TYPES.split(',');
    expect(mimeTypes).toContain('application/zip');
    expect(mimeTypes).toContain('application/vnd.openboard.obz');
    expect(mimeTypes).toContain('application/vnd.openboard.obf');
  });
});
