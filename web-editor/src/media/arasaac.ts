import {
  encodeBlobAsTilePhoto,
  type EncodedTilePhoto,
} from './imagePipeline';

export const ARASAAC_API_ORIGIN = 'https://api.arasaac.org';
export const ARASAAC_STATIC_ORIGIN = 'https://static.arasaac.org';
export const ARASAAC_SITE_URL = 'https://www.arasaac.org';
export const ARASAAC_LICENSE_NAME = 'CC BY-NC-SA 4.0';
export const ARASAAC_MAX_RESULTS = 12;
export const ARASAAC_INITIAL_VISIBLE = 6;
export const ARASAAC_MAX_EMBED_DIMENSION_PX = 512;
export const ARASAAC_APPEARANCE_STORAGE_KEY = 'hermestalk_arasaac_appearance';

export type ArasaacLocale = 'el' | 'en';

/**
 * Exact `skin` query enum values verified against `https://api.arasaac.org/arasaac_v1.json`.
 * Note upstream spelling `"assian"` (double `s`).
 */
export const ARASAAC_SKIN_VALUES = ['white', 'assian', 'mulatto', 'aztec', 'black'] as const;
export type ArasaacSkin = (typeof ARASAAC_SKIN_VALUES)[number];

/**
 * Exact `hair` query enum values verified against `https://api.arasaac.org/arasaac_v1.json`.
 */
export const ARASAAC_HAIR_VALUES = [
  'blonde',
  'red',
  'brown',
  'darkBrown',
  'black',
  'gray',
  'darkGray',
] as const;
export type ArasaacHair = (typeof ARASAAC_HAIR_VALUES)[number];

export interface ArasaacAppearancePrefs {
  skin: ArasaacSkin | null;
  hair: ArasaacHair | null;
}

export const DEFAULT_ARASAAC_APPEARANCE: ArasaacAppearancePrefs = {
  skin: null,
  hair: null,
};

export const ARASAAC_SKIN_SWATCHES: ReadonlyArray<{
  value: ArasaacSkin;
  color: string;
}> = [
  { value: 'white', color: '#f5d6b8' },
  { value: 'assian', color: '#ecc898' },
  { value: 'mulatto', color: '#c69265' },
  { value: 'aztec', color: '#b07b52' },
  { value: 'black', color: '#6b442a' },
];

export const ARASAAC_HAIR_SWATCHES: ReadonlyArray<{
  value: ArasaacHair;
  color: string;
}> = [
  { value: 'blonde', color: '#e6c15a' },
  { value: 'red', color: '#b95732' },
  { value: 'brown', color: '#7a4e2d' },
  { value: 'darkBrown', color: '#4a2e1b' },
  { value: 'black', color: '#1f1c19' },
  { value: 'gray', color: '#9e9e9a' },
  { value: 'darkGray', color: '#5c5c58' },
];

export interface ArasaacPictogramResult {
  id: number;
  label: string;
  previewUrl: string;
  downloadUrl: string;
  supportsSkin?: boolean;
  supportsHair?: boolean;
}

export type ArasaacErrorCode = 'NETWORK' | 'HTTP' | 'INVALID_RESPONSE' | 'ABORTED';

export class ArasaacError extends Error {
  readonly code: ArasaacErrorCode;
  readonly status?: number;

  constructor(code: ArasaacErrorCode, message: string, status?: number) {
    super(message);
    this.name = 'ArasaacError';
    this.code = code;
    this.status = status;
  }
}

export function isValidArasaacSkin(value: unknown): value is ArasaacSkin {
  return typeof value === 'string' && (ARASAAC_SKIN_VALUES as readonly string[]).includes(value);
}

export function isValidArasaacHair(value: unknown): value is ArasaacHair {
  return typeof value === 'string' && (ARASAAC_HAIR_VALUES as readonly string[]).includes(value);
}

export function normalizeArasaacAppearance(
  input: Partial<Record<'skin' | 'hair', unknown>> | null | undefined,
): ArasaacAppearancePrefs {
  return {
    skin: isValidArasaacSkin(input?.skin) ? input.skin : null,
    hair: isValidArasaacHair(input?.hair) ? input.hair : null,
  };
}

export function hasCustomArasaacAppearance(
  appearance: ArasaacAppearancePrefs | null | undefined,
): boolean {
  return Boolean(appearance?.skin || appearance?.hair);
}

export function readArasaacAppearancePrefs(
  storage?: Pick<Storage, 'getItem'> | null,
): ArasaacAppearancePrefs {
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : null);
    const raw = store?.getItem(ARASAAC_APPEARANCE_STORAGE_KEY);
    if (!raw) return DEFAULT_ARASAAC_APPEARANCE;
    const parsed = JSON.parse(raw) as Partial<Record<'skin' | 'hair', unknown>>;
    return normalizeArasaacAppearance(parsed);
  } catch {
    return DEFAULT_ARASAAC_APPEARANCE;
  }
}

export function saveArasaacAppearancePrefs(
  prefs: ArasaacAppearancePrefs,
  storage?: Pick<Storage, 'setItem' | 'removeItem'> | null,
): void {
  const normalized = normalizeArasaacAppearance(prefs);
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : null);
    if (!store) return;
    if (!normalized.skin && !normalized.hair) {
      store.removeItem(ARASAAC_APPEARANCE_STORAGE_KEY);
    } else {
      store.setItem(ARASAAC_APPEARANCE_STORAGE_KEY, JSON.stringify(normalized));
    }
  } catch {
    // Ignore storage restriction errors
  }
}

export function normalizeArasaacLocale(locale: string | null | undefined): ArasaacLocale {
  const normalized = (locale ?? '').trim().toLowerCase();
  if (normalized.startsWith('el') || normalized.startsWith('gr')) {
    return 'el';
  }
  return 'en';
}

export function buildArasaacSearchUrl(query: string, locale: ArasaacLocale): string {
  const trimmed = query.trim();
  const safeLocale = normalizeArasaacLocale(locale);
  return `${ARASAAC_API_ORIGIN}/v1/pictograms/${safeLocale}/search/${encodeURIComponent(trimmed)}`;
}

/**
 * Builds the image URL for an ARASAAC pictogram.
 * - Without `skin`/`hair` overrides, uses the cached static CDN asset (`300px` or `500px`).
 * - With `skin` and/or `hair`, uses `api.arasaac.org/v1/pictograms/{id}` with `resolution=500`
 *   (upstream only accepts `500` or `2500`) and `download=false`.
 */
export function buildArasaacImageUrl(
  id: number,
  size: 300 | 500 = 500,
  appearance?: ArasaacAppearancePrefs | null,
  capabilities?: { supportsSkin?: boolean; supportsHair?: boolean },
): string {
  const safeId = Math.max(1, Math.floor(id));
  const skin =
    isValidArasaacSkin(appearance?.skin) && capabilities?.supportsSkin !== false
      ? appearance.skin
      : null;
  const hair =
    isValidArasaacHair(appearance?.hair) && capabilities?.supportsHair !== false
      ? appearance.hair
      : null;

  if (!skin && !hair) {
    return `${ARASAAC_STATIC_ORIGIN}/pictograms/${safeId}/${safeId}_${size}.png`;
  }

  const params = new URLSearchParams();
  params.set('resolution', '500');
  params.set('download', 'false');
  if (skin) params.set('skin', skin);
  if (hair) params.set('hair', hair);
  return `${ARASAAC_API_ORIGIN}/v1/pictograms/${safeId}?${params.toString()}`;
}

export function resolveArasaacResultUrls(
  item: Pick<ArasaacPictogramResult, 'id' | 'supportsSkin' | 'supportsHair'>,
  appearance?: ArasaacAppearancePrefs | null,
): { previewUrl: string; downloadUrl: string } {
  const caps = {
    supportsSkin: item.supportsSkin,
    supportsHair: item.supportsHair,
  };
  return {
    previewUrl: buildArasaacImageUrl(item.id, 300, appearance, caps),
    downloadUrl: buildArasaacImageUrl(item.id, 500, appearance, caps),
  };
}

interface RawArasaacKeyword {
  keyword?: unknown;
}

interface RawArasaacItem {
  _id?: unknown;
  keywords?: unknown;
  skin?: unknown;
  hair?: unknown;
}

function extractPrimaryLabel(keywords: unknown, fallbackId: number): string {
  if (Array.isArray(keywords)) {
    for (const entry of keywords as RawArasaacKeyword[]) {
      if (entry && typeof entry.keyword === 'string') {
        const trimmed = entry.keyword.trim();
        if (trimmed.length > 0) return trimmed;
      }
    }
  }
  return `#${fallbackId}`;
}

export function parseArasaacSearchResponse(
  payload: unknown,
  limit: number = ARASAAC_MAX_RESULTS,
  appearance?: ArasaacAppearancePrefs | null,
): ArasaacPictogramResult[] {
  if (!Array.isArray(payload)) {
    throw new ArasaacError('INVALID_RESPONSE', 'Unexpected ARASAAC search response format.');
  }

  const maxCount = Math.max(1, Math.floor(limit));
  const seen = new Set<number>();
  const results: ArasaacPictogramResult[] = [];

  for (const raw of payload as RawArasaacItem[]) {
    if (!raw || typeof raw !== 'object') continue;
    const rawId = raw._id;
    if (typeof rawId !== 'number' || !Number.isInteger(rawId) || rawId <= 0) continue;
    if (seen.has(rawId)) continue;
    seen.add(rawId);

    const supportsSkin = typeof raw.skin === 'boolean' ? raw.skin : undefined;
    const supportsHair = typeof raw.hair === 'boolean' ? raw.hair : undefined;
    const urls = resolveArasaacResultUrls(
      { id: rawId, supportsSkin, supportsHair },
      appearance,
    );

    results.push({
      id: rawId,
      label: extractPrimaryLabel(raw.keywords, rawId),
      previewUrl: urls.previewUrl,
      downloadUrl: urls.downloadUrl,
      ...(supportsSkin !== undefined ? { supportsSkin } : {}),
      ...(supportsHair !== undefined ? { supportsHair } : {}),
    });

    if (results.length >= maxCount) break;
  }

  return results;
}

function isAbortError(error: unknown): boolean {
  return (
    (error instanceof DOMException && error.name === 'AbortError') ||
    (error instanceof Error && error.name === 'AbortError')
  );
}

export interface ArasaacRequestOptions {
  signal?: AbortSignal;
  fetchImpl?: typeof fetch;
  limit?: number;
  appearance?: ArasaacAppearancePrefs | null;
}

/**
 * Opt-in ARASAAC search query. Must only be invoked from explicit user action.
 * Treats HTTP 404 from ARASAAC (returned when zero pictograms match) as an empty array.
 */
export async function searchArasaacPictograms(
  query: string,
  locale: ArasaacLocale,
  options: ArasaacRequestOptions = {},
): Promise<ArasaacPictogramResult[]> {
  const trimmed = query.trim();
  if (!trimmed) return [];

  const fetchFn = options.fetchImpl ?? globalThis.fetch;
  if (typeof fetchFn !== 'function') {
    throw new ArasaacError('NETWORK', 'Fetch API is unavailable.');
  }

  const url = buildArasaacSearchUrl(trimmed, locale);
  let response: Response;
  try {
    response = await fetchFn(url, {
      method: 'GET',
      mode: 'cors',
      credentials: 'omit',
      referrerPolicy: 'no-referrer',
      signal: options.signal,
    });
  } catch (err) {
    if (isAbortError(err)) {
      throw new ArasaacError('ABORTED', 'ARASAAC search was cancelled.');
    }
    throw new ArasaacError(
      'NETWORK',
      err instanceof Error ? err.message : 'Network error while searching ARASAAC.',
    );
  }

  // ARASAAC returns HTTP 404 with `[]` when a search term has zero hits
  if (response.status === 404) {
    return [];
  }

  if (!response.ok) {
    throw new ArasaacError(
      'HTTP',
      `ARASAAC search failed with status ${response.status}.`,
      response.status,
    );
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch {
    throw new ArasaacError('INVALID_RESPONSE', 'Failed to parse ARASAAC JSON response.');
  }

  return parseArasaacSearchResponse(
    payload,
    options.limit ?? ARASAAC_MAX_RESULTS,
    options.appearance,
  );
}

/**
 * Fetches an ARASAAC pictogram PNG as a Blob using anonymous CORS so it can be decoded
 * and encoded into the local boardset without canvas tainting.
 */
export async function fetchArasaacPictogramBlob(
  id: number,
  options: Omit<ArasaacRequestOptions, 'limit'> & {
    supportsSkin?: boolean;
    supportsHair?: boolean;
  } = {},
): Promise<Blob> {
  const fetchFn = options.fetchImpl ?? globalThis.fetch;
  if (typeof fetchFn !== 'function') {
    throw new ArasaacError('NETWORK', 'Fetch API is unavailable.');
  }

  const url = buildArasaacImageUrl(id, 500, options.appearance, {
    supportsSkin: options.supportsSkin,
    supportsHair: options.supportsHair,
  });
  let response: Response;
  try {
    response = await fetchFn(url, {
      method: 'GET',
      mode: 'cors',
      credentials: 'omit',
      referrerPolicy: 'no-referrer',
      signal: options.signal,
    });
  } catch (err) {
    if (isAbortError(err)) {
      throw new ArasaacError('ABORTED', 'ARASAAC pictogram download was cancelled.');
    }
    throw new ArasaacError(
      'NETWORK',
      err instanceof Error ? err.message : 'Network error while downloading ARASAAC pictogram.',
    );
  }

  if (!response.ok) {
    throw new ArasaacError(
      'HTTP',
      `ARASAAC pictogram download failed with status ${response.status}.`,
      response.status,
    );
  }

  const blob = await response.blob();
  if (blob.size === 0) {
    throw new ArasaacError('INVALID_RESPONSE', 'Downloaded ARASAAC pictogram was empty.');
  }
  return blob;
}

export async function downloadAndEncodeArasaacPictogram(
  id: number,
  options: Omit<ArasaacRequestOptions, 'limit'> & {
    supportsSkin?: boolean;
    supportsHair?: boolean;
    encodeBlob?: (blob: Blob, maxDimensionPx: number) => Promise<EncodedTilePhoto>;
  } = {},
): Promise<EncodedTilePhoto> {
  const safeId = Math.max(1, Math.floor(id));
  const blob = await fetchArasaacPictogramBlob(safeId, options);
  const encoder = options.encodeBlob ?? encodeBlobAsTilePhoto;
  const encoded = await encoder(blob, ARASAAC_MAX_EMBED_DIMENSION_PX);
  return {
    ...encoded,
    imageSource: 'arasaac',
    arasaacId: safeId,
  };
}
