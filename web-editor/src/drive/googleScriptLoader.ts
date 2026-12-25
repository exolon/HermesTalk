import { DriveError, type GoogleWindowGlobals } from './driveTypes';

export const GIS_SCRIPT_URL = 'https://accounts.google.com/gsi/client';
export const GAPI_SCRIPT_URL = 'https://apis.google.com/js/api.js';
export const DEFAULT_SCRIPT_TIMEOUT_MS = 15_000;

export interface ScriptElementLike {
  src: string;
  async: boolean;
  defer: boolean;
  onload: (() => void) | null;
  onerror: (() => void) | null;
  parentNode: { removeChild: (node: ScriptElementLike) => void } | null;
}

export interface DocumentLike {
  createElement: (tag: 'script') => ScriptElementLike;
  head: { appendChild: (node: ScriptElementLike) => void } | null;
}

export interface ScriptLoaderDeps {
  win?: GoogleWindowGlobals;
  doc?: DocumentLike;
  timeoutMs?: number;
}

let gisLoadPromise: Promise<void> | null = null;
let gapiLoadPromise: Promise<void> | null = null;
let pickerLoadPromise: Promise<void> | null = null;

function getDefaultWindow(): GoogleWindowGlobals {
  return globalThis as unknown as GoogleWindowGlobals;
}

function getDefaultDocument(): DocumentLike | undefined {
  return (globalThis as unknown as { document?: DocumentLike }).document;
}

function injectExternalScript(
  url: string,
  deps: ScriptLoaderDeps,
): Promise<void> {
  const doc = deps.doc ?? getDefaultDocument();
  if (!doc || !doc.head) {
    return Promise.reject(
      new DriveError('SCRIPT_LOAD_FAILED', `Document head unavailable while loading ${url}`),
    );
  }
  const timeoutMs = deps.timeoutMs ?? DEFAULT_SCRIPT_TIMEOUT_MS;

  return new Promise<void>((resolve, reject) => {
    const script = doc.createElement('script');
    script.src = url;
    script.async = true;
    script.defer = true;

    let settled = false;
    const timer = setTimeout(() => {
      if (settled) return;
      settled = true;
      script.onload = null;
      script.onerror = null;
      script.parentNode?.removeChild(script);
      reject(new DriveError('SCRIPT_LOAD_FAILED', `Timed out loading ${url}`));
    }, timeoutMs);

    script.onload = () => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      resolve();
    };

    script.onerror = () => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      script.onload = null;
      script.onerror = null;
      script.parentNode?.removeChild(script);
      reject(new DriveError('SCRIPT_LOAD_FAILED', `Failed to load ${url}`));
    };

    doc.head!.appendChild(script);
  });
}

export function loadGisScript(deps: ScriptLoaderDeps = {}): Promise<void> {
  const win = deps.win ?? getDefaultWindow();
  if (win.google?.accounts?.oauth2) {
    return Promise.resolve();
  }
  if (!gisLoadPromise) {
    gisLoadPromise = injectExternalScript(GIS_SCRIPT_URL, deps)
      .then(() => {
        if (!win.google?.accounts?.oauth2) {
          throw new DriveError('SCRIPT_LOAD_FAILED', 'GIS script loaded without oauth2 namespace.');
        }
      })
      .catch((err) => {
        gisLoadPromise = null;
        throw err;
      });
  }
  return gisLoadPromise;
}

function loadGapiScript(deps: ScriptLoaderDeps): Promise<void> {
  const win = deps.win ?? getDefaultWindow();
  if (win.gapi?.load) {
    return Promise.resolve();
  }
  if (!gapiLoadPromise) {
    gapiLoadPromise = injectExternalScript(GAPI_SCRIPT_URL, deps)
      .then(() => {
        if (!win.gapi?.load) {
          throw new DriveError('SCRIPT_LOAD_FAILED', 'GAPI script loaded without gapi.load.');
        }
      })
      .catch((err) => {
        gapiLoadPromise = null;
        throw err;
      });
  }
  return gapiLoadPromise;
}

export function loadPickerApi(deps: ScriptLoaderDeps = {}): Promise<void> {
  const win = deps.win ?? getDefaultWindow();
  if (win.google?.picker) {
    return Promise.resolve();
  }
  if (!pickerLoadPromise) {
    const timeoutMs = deps.timeoutMs ?? DEFAULT_SCRIPT_TIMEOUT_MS;
    pickerLoadPromise = loadGapiScript(deps)
      .then(
        () =>
          new Promise<void>((resolve, reject) => {
            const gapi = win.gapi;
            if (!gapi?.load) {
              reject(new DriveError('SCRIPT_LOAD_FAILED', 'Google API loader unavailable.'));
              return;
            }
            gapi.load('picker', {
              callback: () => {
                if (!win.google?.picker) {
                  reject(new DriveError('SCRIPT_LOAD_FAILED', 'Picker loaded without namespace.'));
                  return;
                }
                resolve();
              },
              onerror: () =>
                reject(new DriveError('SCRIPT_LOAD_FAILED', 'Failed to initialize Google Picker.')),
              timeout: timeoutMs,
              ontimeout: () =>
                reject(new DriveError('SCRIPT_LOAD_FAILED', 'Timed out initializing Google Picker.')),
            });
          }),
      )
      .catch((err) => {
        pickerLoadPromise = null;
        throw err;
      });
  }
  return pickerLoadPromise;
}

export async function ensureGoogleApisLoaded(deps: ScriptLoaderDeps = {}): Promise<void> {
  await Promise.all([loadGisScript(deps), loadPickerApi(deps)]);
}

export function resetGoogleScriptLoaderForTests(): void {
  gisLoadPromise = null;
  gapiLoadPromise = null;
  pickerLoadPromise = null;
}
