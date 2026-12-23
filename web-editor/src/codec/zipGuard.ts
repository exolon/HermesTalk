import { Unzip, UnzipInflate, UnzipPassThrough } from 'fflate';

export const MAX_ZIP_ENTRIES = 2_000;
export const MAX_UNCOMPRESSED_BYTES = 250 * 1024 * 1024;

export type ObzSecurityErrorReason =
  | 'ZIP_SLIP'
  | 'TOO_LARGE'
  | 'TOO_MANY_ENTRIES'
  | 'INVALID_FORMAT';

export class ObzSecurityError extends Error {
  readonly reason: ObzSecurityErrorReason;

  constructor(reason: ObzSecurityErrorReason, message: string) {
    super(message);
    this.name = 'ObzSecurityError';
    this.reason = reason;
  }
}

export interface ZipGuardLimits {
  maxEntries?: number;
  maxUncompressedBytes?: number;
}

export function normalizeZipEntryPath(rawName: string): string {
  return rawName.replace(/\\/g, '/').replace(/^\/+/, '');
}

/**
 * Validates a ZIP entry path mirroring Android's `ZipSecurityGuard.kt`.
 * Rejects blank paths, null bytes, C0 control characters, unpaired UTF-16 surrogates,
 * leading slashes/backslashes, drive qualifiers (`:`), and `..` traversal segments.
 */
export function assertSafeZipEntryPath(rawName: string): string {
  if (!rawName || rawName.trim().length === 0) {
    throw new ObzSecurityError('ZIP_SLIP', 'Blank ZIP entry name rejected.');
  }
  if (rawName.includes('\u0000')) {
    throw new ObzSecurityError('ZIP_SLIP', `Null-byte ZIP entry rejected: ${rawName}`);
  }
  for (let i = 0; i < rawName.length; i += 1) {
    const code = rawName.charCodeAt(i);
    if (code < 0x20 || code === 0x7f) {
      throw new ObzSecurityError('ZIP_SLIP', `Control character in ZIP entry rejected: ${rawName}`);
    }
    // Reject unpaired UTF-16 surrogates (invalid UTF-8 sequences)
    if (code >= 0xd800 && code <= 0xdbff) {
      const next = rawName.charCodeAt(i + 1);
      if (Number.isNaN(next) || next < 0xdc00 || next > 0xdfff) {
        throw new ObzSecurityError('ZIP_SLIP', `Invalid UTF-8 filename in ZIP entry: ${rawName}`);
      }
      i += 1;
    } else if (code >= 0xdc00 && code <= 0xdfff) {
      throw new ObzSecurityError('ZIP_SLIP', `Invalid UTF-8 filename in ZIP entry: ${rawName}`);
    }
  }
  if (rawName.startsWith('/') || rawName.startsWith('\\')) {
    throw new ObzSecurityError('ZIP_SLIP', `Absolute path ZIP entry rejected: ${rawName}`);
  }
  const normalized = rawName.replace(/\\/g, '/');
  if (normalized.includes(':')) {
    throw new ObzSecurityError('ZIP_SLIP', `Drive-qualified ZIP entry rejected: ${rawName}`);
  }
  const isDirectory = normalized.endsWith('/');
  const trimmed = isDirectory ? normalized.slice(0, -1) : normalized;
  const segments = trimmed.split('/');
  if (segments.some((seg) => seg === '..' || seg === '.')) {
    throw new ObzSecurityError('ZIP_SLIP', `Parent-traversal ZIP entry rejected: ${rawName}`);
  }
  if (!isDirectory && segments.some((seg) => seg.length === 0)) {
    throw new ObzSecurityError('ZIP_SLIP', `Malformed empty path segment in ZIP entry: ${rawName}`);
  }
  return normalized;
}

export function isSafeZipEntryPath(rawName: string): boolean {
  try {
    assertSafeZipEntryPath(rawName);
    return true;
  } catch {
    return false;
  }
}

/**
 * Safely unpacks a `.obz` ZIP archive via `fflate.Unzip`, enforcing entry count,
 * path-traversal checks, and declared uncompressed size BEFORE inflating each entry,
 * and verifying actual inflated byte counts during streaming to block spoofed ZIP bombs.
 */
export function safeUnzipObz(
  zipBytes: Uint8Array,
  limits: ZipGuardLimits = {},
): Record<string, Uint8Array> {
  const maxEntries = limits.maxEntries ?? MAX_ZIP_ENTRIES;
  const maxUncompressedBytes = limits.maxUncompressedBytes ?? MAX_UNCOMPRESSED_BYTES;

  const entries: Record<string, Uint8Array> = {};
  let entryCount = 0;
  let declaredTotalBytes = 0;
  let actualTotalBytes = 0;
  let capturedError: ObzSecurityError | null = null;

  const unzipper = new Unzip((file) => {
    if (capturedError) return;

    entryCount += 1;
    if (entryCount > maxEntries) {
      capturedError = new ObzSecurityError(
        'TOO_MANY_ENTRIES',
        `Archive exceeds maximum of ${maxEntries} entries.`,
      );
      return;
    }

    let safePath: string;
    try {
      safePath = assertSafeZipEntryPath(file.name);
    } catch (err) {
      capturedError =
        err instanceof ObzSecurityError
          ? err
          : new ObzSecurityError('ZIP_SLIP', `Unsafe ZIP entry: ${file.name}`);
      return;
    }

    // Directory entries are counted and path-checked, then skipped before inflate
    if (safePath.endsWith('/')) {
      return;
    }

    const declaredSize = typeof file.originalSize === 'number' && file.originalSize >= 0
      ? file.originalSize
      : 0;
    declaredTotalBytes += declaredSize;
    if (declaredTotalBytes > maxUncompressedBytes) {
      capturedError = new ObzSecurityError(
        'TOO_LARGE',
        `Archive exceeds maximum uncompressed limit of ${maxUncompressedBytes} bytes.`,
      );
      return;
    }

    const chunks: Uint8Array[] = [];
    let fileBytes = 0;
    file.ondata = (err, chunk, final) => {
      if (capturedError) return;
      if (err) {
        capturedError = new ObzSecurityError(
          'INVALID_FORMAT',
          `Corrupt ZIP entry '${safePath}': ${err.message}`,
        );
        return;
      }
      if (chunk && chunk.byteLength > 0) {
        actualTotalBytes += chunk.byteLength;
        fileBytes += chunk.byteLength;
        if (actualTotalBytes > maxUncompressedBytes) {
          capturedError = new ObzSecurityError(
            'TOO_LARGE',
            `Archive inflated beyond maximum limit of ${maxUncompressedBytes} bytes.`,
          );
          return;
        }
        chunks.push(chunk);
      }
      if (final) {
        if (chunks.length === 1 && chunks[0]) {
          entries[safePath] = chunks[0];
        } else {
          const merged = new Uint8Array(fileBytes);
          let offset = 0;
          for (const part of chunks) {
            merged.set(part, offset);
            offset += part.byteLength;
          }
          entries[safePath] = merged;
        }
      }
    };

    file.start();
  });

  unzipper.register(UnzipInflate);
  unzipper.register(UnzipPassThrough);

  try {
    unzipper.push(zipBytes, true);
  } catch (err) {
    if (capturedError) throw capturedError;
    if (err instanceof ObzSecurityError) throw err;
    const message = err instanceof Error ? err.message : String(err);
    throw new ObzSecurityError('INVALID_FORMAT', `Corrupt ZIP archive: ${message}`);
  }

  if (capturedError) {
    throw capturedError;
  }
  return entries;
}
