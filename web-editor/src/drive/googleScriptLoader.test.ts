import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DriveError, type GoogleWindowGlobals } from './driveTypes';
import {
  ensureGoogleApisLoaded,
  GAPI_SCRIPT_URL,
  GIS_SCRIPT_URL,
  loadGisScript,
  loadPickerApi,
  resetGoogleScriptLoaderForTests,
  type DocumentLike,
  type ScriptElementLike,
} from './googleScriptLoader';

function createFakeDom() {
  const appended: ScriptElementLike[] = [];
  const removed: ScriptElementLike[] = [];

  const doc: DocumentLike = {
    createElement: () => {
      const node: ScriptElementLike = {
        src: '',
        async: false,
        defer: false,
        onload: null,
        onerror: null,
        parentNode: null,
      };
      return node;
    },
    head: {
      appendChild: (node) => {
        appended.push(node);
        node.parentNode = {
          removeChild: (child) => {
            removed.push(child);
            const idx = appended.indexOf(child);
            if (idx >= 0) appended.splice(idx, 1);
            child.parentNode = null;
          },
        };
      },
    },
  };

  return { doc, appended, removed };
}

describe('googleScriptLoader', () => {
  beforeEach(() => {
    resetGoogleScriptLoaderForTests();
    vi.useRealTimers();
  });

  it('does not inject scripts until invoked and deduplicates concurrent loads', async () => {
    const { doc, appended } = createFakeDom();
    const win: GoogleWindowGlobals = {};
    expect(appended).toHaveLength(0);

    const p1 = ensureGoogleApisLoaded({ win, doc, timeoutMs: 2000 });
    const p2 = ensureGoogleApisLoaded({ win, doc, timeoutMs: 2000 });

    // Exactly one GIS script and one GAPI script injected
    expect(appended.map((s) => s.src)).toEqual([GIS_SCRIPT_URL, GAPI_SCRIPT_URL]);

    const gisScript = appended[0]!;
    const gapiScript = appended[1]!;

    win.google = {
      accounts: {
        oauth2: {
          initTokenClient: vi.fn(),
        },
      },
    };
    gisScript.onload?.();

    const gapiLoadSpy = vi.fn((lib: string, opts: { callback: () => void }) => {
      expect(lib).toBe('picker');
      win.google!.picker = {
        Action: { PICKED: 'picked', CANCEL: 'cancel' },
        ViewId: { DOCS: 'docs' },
        DocsView: vi.fn() as never,
        PickerBuilder: vi.fn() as never,
      };
      opts.callback();
    });
    win.gapi = { load: gapiLoadSpy as never };
    gapiScript.onload?.();

    await Promise.all([p1, p2]);
    expect(gapiLoadSpy).toHaveBeenCalledTimes(1);

    // Subsequent calls resolve immediately without injecting more scripts
    await ensureGoogleApisLoaded({ win, doc });
    expect(appended).toHaveLength(2);
  });

  it('removes failed script tag on error and allows clean retry', async () => {
    const { doc, appended, removed } = createFakeDom();
    const win: GoogleWindowGlobals = {};

    const firstAttempt = loadGisScript({ win, doc, timeoutMs: 2000 });
    expect(appended).toHaveLength(1);
    appended[0]!.onerror?.();

    await expect(firstAttempt).rejects.toMatchObject({
      name: 'DriveError',
      code: 'SCRIPT_LOAD_FAILED',
    });
    expect(removed).toHaveLength(1);
    expect(appended).toHaveLength(0);

    // Retry creates a fresh script tag and succeeds
    const retryAttempt = loadGisScript({ win, doc, timeoutMs: 2000 });
    expect(appended).toHaveLength(1);
    win.google = { accounts: { oauth2: { initTokenClient: vi.fn() } } };
    appended[0]!.onload?.();
    await expect(retryAttempt).resolves.toBeUndefined();
  });

  it('rejects with SCRIPT_LOAD_FAILED and cleans up script on timeout', async () => {
    vi.useFakeTimers();
    const { doc, appended, removed } = createFakeDom();
    const win: GoogleWindowGlobals = {};

    const pending = loadPickerApi({ win, doc, timeoutMs: 500 });
    expect(appended).toHaveLength(1);

    const assertion = expect(pending).rejects.toBeInstanceOf(DriveError);
    await vi.advanceTimersByTimeAsync(501);
    await assertion;

    expect(removed).toHaveLength(1);
    expect(appended).toHaveLength(0);
  });
});
