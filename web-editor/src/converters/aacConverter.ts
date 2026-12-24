import {
  configureSqlJs,
  GridsetProcessor,
  SnapProcessor,
  TouchChatProcessor,
} from '@willwade/aac-processors/browser';
import { isZipMagic } from '../codec/obzCodec';
import { ObzSecurityError, safeUnzipObz, type ZipGuardLimits } from '../codec/zipGuard';
import { encodeBlobAsTilePhoto, MAX_PHOTO_DIMENSION_PX } from '../media/imagePipeline';
import {
  detectBoardFileRoute,
  type ConversionResult,
  type ConvertibleFormat,
} from './formatRouter';
import {
  enrichSnapTreeFromSqlite,
  enrichTouchChatTreeFromSqlite,
  isGzipMagic,
  safeGunzip,
  type SqlJsStaticLike,
} from './sqliteEnricher';
import {
  normalizeAacTreeToObz,
  type AacTreeLike,
  type ConvertedBinaryImage,
} from './treeNormalizer';

interface BrowserSqlJsWindow extends Window {
  initSqlJs?: (config?: Record<string, unknown>) => Promise<SqlJsStaticLike>;
}

let sqlJsInstancePromise: Promise<SqlJsStaticLike> | null = null;

async function ensureBrowserSqlJs(): Promise<SqlJsStaticLike> {
  if (sqlJsInstancePromise) return sqlJsInstancePromise;
  if (typeof window === 'undefined') {
    throw new Error('SQLite-based AAC conversion requires a browser environment.');
  }
  const win = window as BrowserSqlJsWindow;
  if (typeof win.initSqlJs === 'function') {
    sqlJsInstancePromise = win.initSqlJs({});
    return sqlJsInstancePromise;
  }
  const [{ default: initSqlJs }, { default: wasmUrl }] = await Promise.all([
    import('sql.js/dist/sql-wasm-browser.js'),
    import('sql.js/dist/sql-wasm-browser.wasm?url'),
  ]);
  const typedInit = initSqlJs as (config?: Record<string, unknown>) => Promise<SqlJsStaticLike>;
  win.initSqlJs = typedInit;
  configureSqlJs({
    locateFile: () => wasmUrl,
  });
  sqlJsInstancePromise = typedInit({ locateFile: () => wasmUrl });
  return sqlJsInstancePromise;
}

function createGuardedZipAdapter(entries: Record<string, Uint8Array>) {
  const exactMap = new Map<string, Uint8Array>();
  const lowerMap = new Map<string, Uint8Array>();
  const names: string[] = [];

  for (const [entryPath, bytes] of Object.entries(entries)) {
    names.push(entryPath);
    exactMap.set(entryPath, bytes);
    lowerMap.set(entryPath.toLowerCase(), bytes);
  }

  return async () => ({
    listFiles: () => names,
    readFile: async (name: string) => {
      const normalized = name.replace(/\\/g, '/').replace(/^\/+/, '');
      const hit = exactMap.get(normalized) ?? lowerMap.get(normalized.toLowerCase());
      if (!hit) {
        throw new Error(`Zip entry not found: ${name}`);
      }
      return hit;
    },
    writeFiles: async () => {
      throw new Error('Write operation is not supported during read-only import.');
    },
  });
}

async function encodeBrowserTileImage(
  rawBytes: Uint8Array,
  mimeType: string,
): Promise<ConvertedBinaryImage | null> {
  if (typeof globalThis.createImageBitmap !== 'function' || typeof document === 'undefined') {
    return null;
  }
  try {
    const copy = new Uint8Array(rawBytes.byteLength);
    copy.set(rawBytes);
    const blob = new Blob([copy], { type: mimeType });
    const encoded = await encodeBlobAsTilePhoto(blob, MAX_PHOTO_DIMENSION_PX);
    return {
      path: encoded.path,
      contentType: encoded.contentType,
      bytes: encoded.bytes,
      width: encoded.width,
      height: encoded.height,
    };
  } catch {
    return null;
  }
}

async function runSilencedLog<T>(fn: () => Promise<T>): Promise<T> {
  const originalLog = console.log;
  const originalWarn = console.warn;
  console.log = () => undefined;
  console.warn = () => undefined;
  try {
    return await fn();
  } finally {
    console.log = originalLog;
    console.warn = originalWarn;
  }
}

async function parseWithProcessor(
  format: ConvertibleFormat,
  rawBytes: Uint8Array,
  limits: ZipGuardLimits,
): Promise<{ tree: AacTreeLike; archiveEntries?: Record<string, Uint8Array> }> {
  if (format === 'gridset') {
    if (!isZipMagic(rawBytes)) {
      throw new ObzSecurityError('INVALID_FORMAT', 'Selected .gridset file is not a valid ZIP archive.');
    }
    const entries = safeUnzipObz(rawBytes, limits);
    const zipAdapter = createGuardedZipAdapter(entries);
    const processor = new GridsetProcessor({ zipAdapter });
    const tree = await runSilencedLog(() => processor.loadIntoTree(rawBytes));
    return { tree: tree as unknown as AacTreeLike, archiveEntries: entries };
  }

  const SQL = await ensureBrowserSqlJs();

  if (format === 'snap') {
    let sqliteBytes = rawBytes;
    let archiveEntries: Record<string, Uint8Array> | undefined;
    if (isZipMagic(rawBytes)) {
      archiveEntries = safeUnzipObz(rawBytes, limits);
      const spsName = Object.keys(archiveEntries).find((name) =>
        name.toLowerCase().endsWith('.sps'),
      );
      if (!spsName || !archiveEntries[spsName]) {
        throw new ObzSecurityError('INVALID_FORMAT', 'No .sps database found inside Snap archive.');
      }
      sqliteBytes = archiveEntries[spsName]!;
    }
    if (isGzipMagic(sqliteBytes)) {
      sqliteBytes = safeGunzip(sqliteBytes, limits.maxUncompressedBytes);
    }
    const processor = new SnapProcessor();
    const rawTree = await runSilencedLog(() => processor.loadIntoTree(sqliteBytes));
    const tree = rawTree as unknown as AacTreeLike;
    enrichSnapTreeFromSqlite(tree, SQL, sqliteBytes);
    return { tree, archiveEntries };
  }

  // TouchChat (.ce)
  if (!isZipMagic(rawBytes)) {
    throw new ObzSecurityError('INVALID_FORMAT', 'Selected .ce file is not a valid ZIP archive.');
  }
  const entries = safeUnzipObz(rawBytes, limits);
  const zipAdapter = createGuardedZipAdapter(entries);
  const processor = new TouchChatProcessor({ zipAdapter });
  const rawTree = await runSilencedLog(() => processor.loadIntoTree(rawBytes));
  const tree = rawTree as unknown as AacTreeLike;
  const c4vName = Object.keys(entries).find((n) => n.toLowerCase().endsWith('.c4v'));
  const c4sName = Object.keys(entries).find((n) => n.toLowerCase().endsWith('.c4s'));
  if (c4vName && entries[c4vName]) {
    enrichTouchChatTreeFromSqlite(tree, SQL, entries[c4vName]!, c4vName, c4sName ? entries[c4sName] : undefined);
  }
  return { tree, archiveEntries: entries };
}

/**
 * Dynamically imported entry point for converting third-party AAC boardsets
 * (`.gridset`, `.sps`, `.spb`, `.ce`) into a HermesTalk `ObzDocument` + `ConversionReport`.
 * Never invoked for native `.obf` / `.obz` files.
 */
export async function convertExternalAacFile(
  rawBytes: Uint8Array,
  sourceFileName: string,
  limits: ZipGuardLimits = {},
): Promise<ConversionResult> {
  if (rawBytes.byteLength === 0) {
    throw new ObzSecurityError('INVALID_FORMAT', 'Selected file is empty.');
  }
  const route = detectBoardFileRoute(sourceFileName);
  if (route.route !== 'convert') {
    throw new ObzSecurityError(
      'INVALID_FORMAT',
      `File '${sourceFileName}' is not a supported external AAC format.`,
    );
  }

  const { tree, archiveEntries } = await parseWithProcessor(route.format, rawBytes, limits);

  return normalizeAacTreeToObz(tree, {
    sourceFileName,
    sourceFormat: route.format,
    formatDisplayName: route.displayName,
    experimental: route.experimental,
    archiveEntries,
    encodeImage: (bytes, mimeType) => encodeBrowserTileImage(bytes, mimeType),
  });
}
