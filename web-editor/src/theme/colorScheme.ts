export type StoredColorScheme = 'light' | 'dark' | null;
export type ResolvedColorScheme = 'light' | 'dark';

const STORAGE_KEY = 'hermestalk_color_scheme';

export function getSystemColorScheme(): ResolvedColorScheme {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return 'light';
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function readStoredColorScheme(): StoredColorScheme {
  try {
    const val = window.localStorage.getItem(STORAGE_KEY);
    if (val === 'light' || val === 'dark') return val;
  } catch {
    // Ignore restricted storage
  }
  return null;
}

export function applyColorSchemeToMeta(stored: StoredColorScheme): void {
  if (typeof document === 'undefined') return;
  const meta = document.querySelector<HTMLMetaElement>('meta[name="color-scheme"]');
  if (meta) {
    meta.content = stored ?? 'light dark';
  }
}

/**
 * Two-state system-aware toggle following Modern Web Guidance:
 * toggles to the opposite of what is currently rendered; removes storage when returning to system.
 */
export function toggleColorScheme(currentStored: StoredColorScheme): StoredColorScheme {
  const system = getSystemColorScheme();
  const currentlyRendered: ResolvedColorScheme = currentStored ?? system;
  const target: ResolvedColorScheme = currentlyRendered === 'dark' ? 'light' : 'dark';
  const nextStored: StoredColorScheme = target === system ? null : target;

  try {
    if (nextStored === null) {
      window.localStorage.removeItem(STORAGE_KEY);
    } else {
      window.localStorage.setItem(STORAGE_KEY, nextStored);
    }
  } catch {
    // Ignore storage errors; still update meta tag
  }

  applyColorSchemeToMeta(nextStored);
  return nextStored;
}
