import { MAX_UNCOMPRESSED_BYTES } from '../codec/zipGuard';
import {
  DriveError,
  type DriveFileMetadata,
  type DriveRevisionMetadata,
} from './driveTypes';

export const MAX_DRIVE_FILE_BYTES = MAX_UNCOMPRESSED_BYTES;
export const DRIVE_METADATA_FIELDS =
  'id,name,mimeType,size,modifiedTime,headRevisionId,md5Checksum,trashed';
export const DRIVE_REVISION_LIST_FIELDS =
  'revisions(id,modifiedTime,size,keepForever,lastModifyingUser(displayName),originalFilename)';

const DRIVE_FILES_API = 'https://www.googleapis.com/drive/v3/files';
const DRIVE_UPLOAD_API = 'https://www.googleapis.com/upload/drive/v3/files';

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

interface GoogleApiErrorBody {
  error?: {
    message?: string;
    errors?: Array<{ reason?: string; message?: string }>;
  };
}

function getDefaultFetch(): FetchLike {
  return globalThis.fetch.bind(globalThis);
}

async function safeFetch(
  fetchImpl: FetchLike,
  url: string,
  init: RequestInit,
): Promise<Response> {
  try {
    return await fetchImpl(url, init);
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Network error';
    throw new DriveError('NETWORK_ERROR', message);
  }
}

async function mapDriveHttpError(response: Response): Promise<DriveError> {
  let body: GoogleApiErrorBody | null = null;
  try {
    body = (await response.json()) as GoogleApiErrorBody;
  } catch {
    // Response body is not JSON
  }

  const reason = body?.error?.errors?.[0]?.reason ?? '';
  const detail = body?.error?.message || `Google Drive HTTP ${response.status}`;

  if (response.status === 401) {
    return new DriveError('TOKEN_EXPIRED', detail, 401);
  }
  if (response.status === 403) {
    if (reason === 'storageQuotaExceeded' || detail.toLowerCase().includes('storagequotaexceeded')) {
      return new DriveError('QUOTA_EXCEEDED', detail, 403);
    }
    return new DriveError('FORBIDDEN', detail, 403);
  }
  if (response.status === 404) {
    return new DriveError('NOT_FOUND', detail, 404);
  }
  return new DriveError('UNKNOWN', detail, response.status);
}

function generateMultipartBoundary(): string {
  const randomUuid =
    typeof globalThis.crypto?.randomUUID === 'function'
      ? globalThis.crypto.randomUUID().replace(/-/g, '')
      : `${Date.now().toString(16)}${Math.random().toString(16).slice(2, 14)}`;
  return `hermestalk_obz_${randomUuid}`;
}

export function buildMultipartRelatedBody(
  metadata: Record<string, unknown>,
  bytes: Uint8Array,
  mediaMimeType: string,
  boundary: string = generateMultipartBoundary(),
): { body: Blob; contentType: string; boundary: string } {
  const preamble =
    `--${boundary}\r\n` +
    'Content-Type: application/json; charset=UTF-8\r\n\r\n';
  const jsonPart = JSON.stringify(metadata);
  const midamble =
    `\r\n--${boundary}\r\n` +
    `Content-Type: ${mediaMimeType}\r\n\r\n`;
  const epilogue = `\r\n--${boundary}--`;

  // Copy into a plain Uint8Array<ArrayBuffer> so BlobPart satisfies strict TS types.
  const binaryCopy = new Uint8Array(bytes.byteLength);
  binaryCopy.set(bytes);

  const body = new Blob([preamble, jsonPart, midamble, binaryCopy, epilogue], {
    type: `multipart/related; boundary=${boundary}`,
  });

  return {
    body,
    contentType: `multipart/related; boundary=${boundary}`,
    boundary,
  };
}

export async function getFileMetadata(
  accessToken: string,
  fileId: string,
  fetchImpl: FetchLike = getDefaultFetch(),
): Promise<DriveFileMetadata> {
  const url =
    `${DRIVE_FILES_API}/${encodeURIComponent(fileId)}` +
    `?fields=${encodeURIComponent(DRIVE_METADATA_FIELDS)}&supportsAllDrives=true`;
  const response = await safeFetch(fetchImpl, url, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
    },
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }

  return (await response.json()) as DriveFileMetadata;
}

async function downloadBinaryUrl(
  accessToken: string,
  url: string,
  options?: {
    expectedSize?: number | string | null;
    fetchImpl?: FetchLike;
  },
): Promise<Uint8Array> {
  const fetchImpl = options?.fetchImpl ?? getDefaultFetch();
  const parsedExpected =
    options?.expectedSize !== undefined && options?.expectedSize !== null
      ? Number(options.expectedSize)
      : NaN;

  if (Number.isFinite(parsedExpected) && parsedExpected > MAX_DRIVE_FILE_BYTES) {
    throw new DriveError(
      'FILE_TOO_LARGE',
      `Drive file exceeds the ${MAX_DRIVE_FILE_BYTES} byte safety limit.`,
    );
  }

  const response = await safeFetch(fetchImpl, url, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
    },
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }

  const contentLength = Number(response.headers?.get('content-length') ?? NaN);
  if (Number.isFinite(contentLength) && contentLength > MAX_DRIVE_FILE_BYTES) {
    await response.body?.cancel?.().catch(() => undefined);
    throw new DriveError(
      'FILE_TOO_LARGE',
      `Drive download exceeds the ${MAX_DRIVE_FILE_BYTES} byte safety limit.`,
    );
  }

  const buffer = await response.arrayBuffer();
  if (buffer.byteLength > MAX_DRIVE_FILE_BYTES) {
    throw new DriveError(
      'FILE_TOO_LARGE',
      `Drive file exceeds the ${MAX_DRIVE_FILE_BYTES} byte safety limit.`,
    );
  }
  return new Uint8Array(buffer);
}

export async function downloadFileBytes(
  accessToken: string,
  fileId: string,
  options?: {
    expectedSize?: number | string | null;
    fetchImpl?: FetchLike;
  },
): Promise<Uint8Array> {
  const url =
    `${DRIVE_FILES_API}/${encodeURIComponent(fileId)}` +
    '?alt=media&supportsAllDrives=true';
  return downloadBinaryUrl(accessToken, url, options);
}

export async function listFileRevisions(
  accessToken: string,
  fileId: string,
  fetchImpl: FetchLike = getDefaultFetch(),
): Promise<DriveRevisionMetadata[]> {
  const url =
    `${DRIVE_FILES_API}/${encodeURIComponent(fileId)}/revisions` +
    `?fields=${encodeURIComponent(DRIVE_REVISION_LIST_FIELDS)}&pageSize=50`;
  const response = await safeFetch(fetchImpl, url, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
    },
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }

  const body = (await response.json()) as { revisions?: DriveRevisionMetadata[] };
  const revisions = Array.isArray(body.revisions) ? [...body.revisions] : [];
  revisions.sort((a, b) => {
    const tA = Date.parse(a.modifiedTime);
    const tB = Date.parse(b.modifiedTime);
    if (!Number.isNaN(tA) && !Number.isNaN(tB) && tB !== tA) {
      return tB - tA;
    }
    return b.id.localeCompare(a.id);
  });
  return revisions;
}

export async function pinRevisionKeepForever(
  accessToken: string,
  fileId: string,
  revisionId: string,
  fetchImpl: FetchLike = getDefaultFetch(),
): Promise<{ id: string; keepForever?: boolean }> {
  const url =
    `${DRIVE_FILES_API}/${encodeURIComponent(fileId)}/revisions/${encodeURIComponent(revisionId)}` +
    '?fields=id,keepForever';
  const response = await safeFetch(fetchImpl, url, {
    method: 'PATCH',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json; charset=UTF-8',
    },
    body: JSON.stringify({ keepForever: true }),
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }

  return (await response.json()) as { id: string; keepForever?: boolean };
}

export async function downloadRevisionBytes(
  accessToken: string,
  fileId: string,
  revisionId: string,
  options?: {
    expectedSize?: number | string | null;
    fetchImpl?: FetchLike;
  },
): Promise<Uint8Array> {
  const url =
    `${DRIVE_FILES_API}/${encodeURIComponent(fileId)}/revisions/${encodeURIComponent(revisionId)}` +
    '?alt=media';
  return downloadBinaryUrl(accessToken, url, options);
}

export async function createObzFile(
  accessToken: string,
  fileName: string,
  bytes: Uint8Array,
  fetchImpl: FetchLike = getDefaultFetch(),
): Promise<DriveFileMetadata> {
  const { body, contentType } = buildMultipartRelatedBody(
    { name: fileName, mimeType: 'application/zip' },
    bytes,
    'application/zip',
  );
  const url =
    `${DRIVE_UPLOAD_API}` +
    `?uploadType=multipart&supportsAllDrives=true&fields=${encodeURIComponent(DRIVE_METADATA_FIELDS)}`;

  const response = await safeFetch(fetchImpl, url, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': contentType,
    },
    body,
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }
  return (await response.json()) as DriveFileMetadata;
}

export async function updateObzFile(
  accessToken: string,
  fileId: string,
  fileName: string,
  bytes: Uint8Array,
  fetchImpl: FetchLike = getDefaultFetch(),
): Promise<DriveFileMetadata> {
  const { body, contentType } = buildMultipartRelatedBody(
    { name: fileName, mimeType: 'application/zip' },
    bytes,
    'application/zip',
  );
  const url =
    `${DRIVE_UPLOAD_API}/${encodeURIComponent(fileId)}` +
    `?uploadType=multipart&supportsAllDrives=true&fields=${encodeURIComponent(DRIVE_METADATA_FIELDS)}`;

  const response = await safeFetch(fetchImpl, url, {
    method: 'PATCH',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': contentType,
    },
    body,
  });

  if (!response.ok) {
    throw await mapDriveHttpError(response);
  }
  return (await response.json()) as DriveFileMetadata;
}
