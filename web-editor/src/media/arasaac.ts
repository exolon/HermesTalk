import {
  encodeBlobAsTilePhoto,
  type EncodedTilePhoto,
} from './imagePipeline';

export const ARASAAC_API_ORIGIN = 'https://api.arasaac.org';
export const ARASAAC_STATIC_ORIGIN = 'https://static.arasaac.org';
export const ARASAAC_SITE_URL = 'https://arasaac.org';
export const ARASAAC_LICENSE_NAME = 'CC BY-NC-SA 4.0';
export const ARASAAC_MAX_RESULTS = 12;
export const ARASAAC_INITIAL_VISIBLE = 6;
export const ARASAAC_MAX_EMBED_DIMENSION_PX = 512;

export type ArasaacLocale = 'el' | 'en';

export interface ArasaacPictogramResult {
  id: number;
  label: string;
  previewUrl: string;
  downloadUrl: string;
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

export function buildArasaacImageUrl(id: number, size: 300 | 500 = 500): string {
  const safeId = Math.max(1, Math.floor(id));
  return `${ARASAAC_STATIC_ORIGIN}/pictograms/${safeId}/${safeId}_${size}.png`;
}

interface RawArasaacKeyword {
  keyword?: unknown;
}

interface RawArasaacItem {
  _id?: unknown;
  keywords?: unknown;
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

    results.push({
      id: rawId,
      label: extractPrimaryLabel(raw.keywords, rawId),
      previewUrl: buildArasaacImageUrl(rawId, 300),
      downloadUrl: buildArasaacImageUrl(rawId, 500),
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
    throw new ArasaacError('HTTP', `ARASAAC search failed with status ${response.status}.`, response.status);
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch {
    throw new ArasaacError('INVALID_RESPONSE', 'Failed to parse ARASAAC JSON response.');
  }

  return parseArasaacSearchResponse(payload, options.limit ?? ARASAAC_MAX_RESULTS);
}

/**
 * Fetches an ARASAAC pictogram PNG as a Blob using anonymous CORS so it can be decoded
 * and encoded into the local boardset without canvas tainting.
 */
export async function fetchArasaacPictogramBlob(
  id: number,
  options: Omit<ArasaacRequestOptions, 'limit'> = {},
): Promise<Blob> {
  const fetchFn = options.fetchImpl ?? globalThis.fetch;
  if (typeof fetchFn !== 'function') {
    throw new ArasaacError('NETWORK', 'Fetch API is unavailable.');
  }

  const url = buildArasaacImageUrl(id, 500);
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
    encodeBlob?: (blob: Blob, maxDimensionPx: number) => Promise<EncodedTilePhoto>;
  } = {},
): Promise<EncodedTilePhoto> {
  const blob = await fetchArasaacPictogramBlob(id, options);
  const encoder = options.encodeBlob ?? encodeBlobAsTilePhoto;
  return encoder(blob, ARASAAC_MAX_EMBED_DIMENSION_PX);
}
