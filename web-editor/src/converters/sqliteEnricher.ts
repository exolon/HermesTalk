import { Gunzip } from 'fflate';
import { MAX_UNCOMPRESSED_BYTES, ObzSecurityError } from '../codec/zipGuard';
import type { AacTreeLike } from './converterHelpers';

export interface SqlJsDatabaseLike {
  exec(sql: string): Array<{ columns: string[]; values: unknown[][] }>;
  close(): void;
}

export interface SqlJsStaticLike {
  Database: new (data: Uint8Array) => SqlJsDatabaseLike;
}

export function isGzipMagic(bytes: Uint8Array): boolean {
  return bytes.byteLength >= 2 && bytes[0] === 0x1f && bytes[1] === 0x8b;
}

/**
 * Streaming GZIP decompression enforcing `MAX_UNCOMPRESSED_BYTES` to block gzip bombs.
 */
export function safeGunzip(
  gzipBytes: Uint8Array,
  maxUncompressedBytes: number = MAX_UNCOMPRESSED_BYTES,
): Uint8Array {
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;
  let capturedError: ObzSecurityError | null = null;

  const gunzipper = new Gunzip((chunk) => {
    if (capturedError) return;
    if (chunk && chunk.byteLength > 0) {
      totalBytes += chunk.byteLength;
      if (totalBytes > maxUncompressedBytes) {
        capturedError = new ObzSecurityError(
          'TOO_LARGE',
          `Compressed file inflates beyond the ${maxUncompressedBytes}-byte safety limit.`,
        );
        return;
      }
      chunks.push(chunk);
    }
  });

  try {
    gunzipper.push(gzipBytes, true);
  } catch (err) {
    if (capturedError) throw capturedError;
    const msg = err instanceof Error ? err.message : String(err);
    throw new ObzSecurityError('INVALID_FORMAT', `Corrupt GZIP archive: ${msg}`);
  }

  if (capturedError) throw capturedError;
  if (chunks.length === 1 && chunks[0]) return chunks[0];

  const merged = new Uint8Array(totalBytes);
  let offset = 0;
  for (const part of chunks) {
    merged.set(part, offset);
    offset += part.byteLength;
  }
  return merged;
}

function queryRows(db: SqlJsDatabaseLike, sql: string): unknown[][] {
  try {
    return db.exec(sql)[0]?.values ?? [];
  } catch {
    return [];
  }
}

/**
 * Enriches a parsed TD Snap AACTree using the already-decompressed SQLite DB:
 * - Reads `PageSetProperties.Language` when `tree.metadata.locale` is missing.
 * - Flags buttons referencing proprietary `LibrarySymbolId` entries (PCS / Tobii)
 *   that do not carry an embedded `PageSetImageId` photo.
 */
export function enrichSnapTreeFromSqlite(
  tree: AacTreeLike,
  SQL: SqlJsStaticLike,
  sqliteBytes: Uint8Array,
): void {
  const db = new SQL.Database(sqliteBytes);
  try {
    if (!tree.metadata?.locale) {
      const langRow = queryRows(db, 'SELECT Language FROM PageSetProperties LIMIT 1')[0];
      const rawLang = typeof langRow?.[0] === 'string' ? langRow[0].trim() : '';
      if (rawLang) {
        tree.metadata = { ...(tree.metadata ?? {}), locale: rawLang.replace('_', '-') };
      }
    }

    const symRows = queryRows(
      db,
      'SELECT Id, LibrarySymbolId FROM Button WHERE LibrarySymbolId IS NOT NULL AND LibrarySymbolId != 0 AND (PageSetImageId IS NULL OR PageSetImageId = 0)',
    );
    if (symRows.length === 0) return;

    const symByButtonId = new Map<string, string>();
    for (const row of symRows) {
      const id = row[0] != null ? String(row[0]) : '';
      const libSymId = row[1] != null ? String(row[1]) : '';
      if (id && libSymId) symByButtonId.set(id, libSymId);
    }

    for (const page of Object.values(tree.pages ?? {})) {
      for (const btn of page.buttons ?? []) {
        if (btn.image || btn.resolvedImageEntry || btn.symbolLibrary) continue;
        const symId = btn.id != null ? symByButtonId.get(String(btn.id)) : undefined;
        if (symId) {
          btn.symbolLibrary = 'pcs';
          btn.symbolPath = `td-snap:${symId}`;
        }
      }
    }
  } finally {
    db.close();
  }
}

function inferTouchChatLibrary(c4vName: string | undefined): string {
  const lower = (c4vName ?? '').toLowerCase();
  if (/\bss\b|symbolstix/.test(lower)) return 'symbolstix';
  if (/\bpcs\b/.test(lower)) return 'pcs';
  return 'touchchat';
}

/**
 * Enriches a parsed TouchChat (`.ce`) AACTree using the `.c4v` and optional `.c4s` SQLite DBs:
 * - Reads `variables.Locale` when `tree.metadata.locale` is missing.
 * - Extracts any custom embedded image blobs stored in `Images.c4s` (`symbols` table).
 * - Flags buttons referencing proprietary `symbol_links` that do not have an embedded blob.
 */
export function enrichTouchChatTreeFromSqlite(
  tree: AacTreeLike,
  SQL: SqlJsStaticLike,
  c4vBytes: Uint8Array,
  c4vEntryName?: string,
  c4sBytes?: Uint8Array,
): void {
  const customImageByRid = new Map<string, Uint8Array>();
  if (c4sBytes && c4sBytes.byteLength > 0) {
    const c4sDb = new SQL.Database(c4sBytes);
    try {
      const imgRows = queryRows(
        c4sDb,
        'SELECT rid, data FROM symbols WHERE rid IS NOT NULL AND data IS NOT NULL',
      );
      for (const row of imgRows) {
        const rid = row[0] != null ? String(row[0]) : '';
        const data = row[1];
        if (rid && data instanceof Uint8Array && data.byteLength > 0) {
          customImageByRid.set(rid, data);
        }
      }
    } finally {
      c4sDb.close();
    }
  }

  const db = new SQL.Database(c4vBytes);
  try {
    if (!tree.metadata?.locale) {
      const localeRow = queryRows(
        db,
        "SELECT value FROM variables WHERE LOWER(name) = 'locale' LIMIT 1",
      )[0];
      const rawLocale = typeof localeRow?.[0] === 'string' ? localeRow[0].trim() : '';
      if (rawLocale) {
        tree.metadata = { ...(tree.metadata ?? {}), locale: rawLocale.replace('_', '-') };
      }
    }

    const linkRows = queryRows(
      db,
      'SELECT b.id, sl.rid, sl.feature FROM buttons b INNER JOIN symbol_links sl ON b.symbol_link_id = sl.id WHERE b.symbol_link_id IS NOT NULL AND b.symbol_link_id != 0',
    );
    if (linkRows.length === 0) return;

    const linkByButtonId = new Map<string, { rid: string; feature: number }>();
    for (const row of linkRows) {
      const id = row[0] != null ? String(row[0]) : '';
      const rid = row[1] != null ? String(row[1]) : '';
      const feature = typeof row[2] === 'number' ? row[2] : 0;
      if (id) linkByButtonId.set(id, { rid, feature });
    }

    const defaultLib = inferTouchChatLibrary(c4vEntryName);

    for (const page of Object.values(tree.pages ?? {})) {
      for (const btn of page.buttons ?? []) {
        if (btn.image || btn.resolvedImageEntry || btn.symbolLibrary) continue;
        const link = btn.id != null ? linkByButtonId.get(String(btn.id)) : undefined;
        if (!link) continue;

        const customBlob = link.rid ? customImageByRid.get(link.rid) : undefined;
        if (customBlob) {
          btn.parameters = { ...(btn.parameters ?? {}), imageData: customBlob };
        } else {
          btn.symbolLibrary = defaultLib;
          btn.symbolPath = link.rid ? `touchchat:${link.rid}` : `touchchat:feature-${link.feature}`;
        }
      }
    }
  } finally {
    db.close();
  }
}
