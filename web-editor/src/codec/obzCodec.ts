import { strFromU8, strToU8, zipSync, type Zippable } from 'fflate';
import { isButtonHidden } from './hiddenState';
import { defaultBoardArchivePath, normalizeLoadBoardPath } from './ids';
import type {
  BoardManifest,
  BoardSummaryItem,
  BoardsetInspectionSummary,
  ObfBoard,
  ObzDocument,
  StyleCatalog,
} from './types';
import {
  assertSafeZipEntryPath,
  normalizeZipEntryPath,
  ObzSecurityError,
  safeUnzipObz,
  type ZipGuardLimits,
} from './zipGuard';

const IMAGE_EXTENSIONS = ['.webp', '.png', '.jpg', '.jpeg', '.svg', '.svgz'];
const SOUND_EXTENSIONS = ['.m4a', '.wav', '.mp3', '.ogg', '.aac'];
const PRECOMPRESSED_EXTENSIONS = ['.webp', '.png', '.jpg', '.jpeg', '.svgz', '.m4a', '.mp3', '.ogg', '.aac'];

export function isZipMagic(bytes: Uint8Array): boolean {
  return (
    bytes.byteLength >= 4 &&
    bytes[0] === 0x50 &&
    bytes[1] === 0x4b &&
    bytes[2] === 0x03 &&
    bytes[3] === 0x04
  );
}

export function isImageZipPath(path: string): boolean {
  const lower = path.toLowerCase();
  return lower.startsWith('images/') || IMAGE_EXTENSIONS.some((ext) => lower.endsWith(ext));
}

export function isSoundZipPath(path: string): boolean {
  const lower = path.toLowerCase();
  return lower.startsWith('sounds/') || SOUND_EXTENSIONS.some((ext) => lower.endsWith(ext));
}

export function isVirtualDrawablePath(path: string | null | undefined): boolean {
  return typeof path === 'string' && path.startsWith('drawable/');
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function parseJsonObject<T extends Record<string, unknown>>(
  bytes: Uint8Array,
  label: string,
): T {
  let parsed: unknown;
  try {
    parsed = JSON.parse(strFromU8(bytes));
  } catch (err) {
    const message = err instanceof Error ? err.message : String(err);
    throw new ObzSecurityError('INVALID_FORMAT', `Invalid JSON in '${label}': ${message}`);
  }
  if (!isPlainObject(parsed)) {
    throw new ObzSecurityError('INVALID_FORMAT', `Expected JSON object in '${label}'.`);
  }
  return parsed as T;
}

function validateObfBoardObject(raw: Record<string, unknown>, label: string): ObfBoard {
  if (typeof raw.id !== 'string' || raw.id.trim().length === 0) {
    throw new ObzSecurityError('INVALID_FORMAT', `OBF board '${label}' is missing a valid string 'id'.`);
  }
  if (raw.buttons !== undefined && !Array.isArray(raw.buttons)) {
    throw new ObzSecurityError('INVALID_FORMAT', `OBF board '${label}' has non-array 'buttons'.`);
  }
  if (raw.grid !== undefined && !isPlainObject(raw.grid)) {
    throw new ObzSecurityError('INVALID_FORMAT', `OBF board '${label}' has invalid 'grid' object.`);
  }
  return raw as ObfBoard;
}

export function decodeObzOrObf(
  rawBytes: Uint8Array,
  sourceFileName = 'boardset.obz',
  limits: ZipGuardLimits = {},
): ObzDocument {
  if (rawBytes.byteLength === 0) {
    throw new ObzSecurityError('INVALID_FORMAT', 'Selected file is empty.');
  }
  if (isZipMagic(rawBytes)) {
    return decodeObzArchive(rawBytes, sourceFileName, limits);
  }
  return decodeSingleObf(rawBytes, sourceFileName);
}

function decodeObzArchive(
  zipBytes: Uint8Array,
  sourceFileName: string,
  limits: ZipGuardLimits,
): ObzDocument {
  const entries = safeUnzipObz(zipBytes, limits);

  let parsedManifest: BoardManifest | null = null;
  const manifestBytes = entries['manifest.json'];
  if (manifestBytes) {
    const rawManifest = parseJsonObject<BoardManifest>(manifestBytes, 'manifest.json');
    if (typeof rawManifest.root === 'string' && rawManifest.root.trim().length > 0) {
      parsedManifest = rawManifest;
    }
  }

  let parsedStyles: StyleCatalog | null = null;
  const stylesBytes = entries['styles.json'];
  if (stylesBytes) {
    parsedStyles = parseJsonObject<StyleCatalog>(stylesBytes, 'styles.json');
  }

  const boardsById: Record<string, ObfBoard> = {};
  const boardPathsById: Record<string, string> = {};
  const binaryEntries: Record<string, Uint8Array> = {};

  const rootNormPath = parsedManifest?.root ? normalizeZipEntryPath(parsedManifest.root) : null;
  let resolvedRootId: string | null = null;

  for (const [entryPath, data] of Object.entries(entries)) {
    if (entryPath === 'manifest.json' || entryPath === 'styles.json') {
      continue;
    }
    if (entryPath.toLowerCase().endsWith('.obf')) {
      const rawBoard = parseJsonObject<Record<string, unknown>>(data, entryPath);
      const board = validateObfBoardObject(rawBoard, entryPath);
      boardsById[board.id] = board;
      boardPathsById[board.id] = entryPath;
      if (rootNormPath !== null && entryPath === rootNormPath) {
        resolvedRootId = board.id;
      }
      continue;
    }
    // Preserve every non-OBF entry (images/*, sounds/*, and arbitrary unknown files) byte-for-byte
    binaryEntries[entryPath] = data;
  }

  const boardIds = Object.keys(boardsById);
  if (boardIds.length === 0) {
    throw new ObzSecurityError('INVALID_FORMAT', 'No valid .obf boards found in .obz archive.');
  }
  const finalRootId = resolvedRootId ?? boardIds[0]!;
  const finalRootPath = boardPathsById[finalRootId] ?? defaultBoardArchivePath(finalRootId);

  const manifest: BoardManifest = parsedManifest ?? {
    format: 'open-board-manifest-0.1',
    root: finalRootPath,
    paths: {
      boards: { ...boardPathsById },
    },
  };

  return {
    sourceKind: 'obz',
    sourceFileName,
    manifest,
    hasManifestInSource: parsedManifest !== null,
    styles: parsedStyles,
    hasStylesInSource: parsedStyles !== null,
    boardsById,
    boardPathsById,
    rootBoardId: finalRootId,
    binaryEntries,
  };
}

function decodeSingleObf(rawBytes: Uint8Array, sourceFileName: string): ObzDocument {
  const rawBoard = parseJsonObject<Record<string, unknown>>(rawBytes, sourceFileName);
  const board = validateObfBoardObject(rawBoard, sourceFileName);
  const relPath = defaultBoardArchivePath(board.id);

  return {
    sourceKind: 'obf',
    sourceFileName,
    manifest: {
      format: 'open-board-manifest-0.1',
      root: relPath,
      paths: {
        boards: { [board.id]: relPath },
      },
    },
    hasManifestInSource: false,
    styles: null,
    hasStylesInSource: false,
    boardsById: { [board.id]: board },
    boardPathsById: { [board.id]: relPath },
    rootBoardId: board.id,
    binaryEntries: {},
  };
}

export function encodeSingleObf(board: ObfBoard): Uint8Array {
  return strToU8(`${JSON.stringify(board, null, 2)}\n`);
}

/**
 * Losslessly encodes an `ObzDocument` back to a valid `.obz` ZIP archive.
 * Preserves every unknown JSON key at manifest/styles/board/grid/button/image/sound levels
 * and passes every binary and unrecognized ZIP entry through byte-for-byte.
 */
export function encodeObz(doc: ObzDocument): Uint8Array {
  const zipFiles: Zippable = {};
  const boardPaths: Record<string, string> = {};

  for (const [boardId, board] of Object.entries(doc.boardsById)) {
    const rawPath = doc.boardPathsById[boardId] ?? defaultBoardArchivePath(boardId);
    const safePath = assertSafeZipEntryPath(rawPath);
    boardPaths[boardId] = safePath;

    const normalizedButtons = board.buttons?.map((btn) => {
      if (!btn.load_board) return btn;
      const nextLoadBoard = normalizeLoadBoardPath(btn.load_board, doc.boardPathsById);
      return nextLoadBoard === btn.load_board ? btn : { ...btn, load_board: nextLoadBoard };
    });

    const boardToWrite: ObfBoard =
      normalizedButtons && normalizedButtons !== board.buttons
        ? { ...board, buttons: normalizedButtons }
        : board;

    zipFiles[safePath] = [encodeSingleObf(boardToWrite), { level: 6 }];
  }

  const rootPath =
    boardPaths[doc.rootBoardId] ??
    Object.values(boardPaths)[0] ??
    defaultBoardArchivePath(doc.rootBoardId);

  const manifestPaths = {
    ...(doc.manifest.paths ?? {}),
    boards: {
      ...(doc.manifest.paths?.boards ?? {}),
      ...boardPaths,
    },
  };

  // Prune removed boards from manifest.paths.boards without touching images/sounds/unknown keys
  for (const existingBoardId of Object.keys(manifestPaths.boards)) {
    if (!(existingBoardId in doc.boardsById)) {
      delete manifestPaths.boards[existingBoardId];
    }
  }

  const outManifest: BoardManifest = {
    ...doc.manifest,
    format: doc.manifest.format || 'open-board-manifest-0.1',
    root: rootPath,
    paths: manifestPaths,
  };
  zipFiles['manifest.json'] = [strToU8(`${JSON.stringify(outManifest, null, 2)}\n`), { level: 6 }];

  if (doc.styles !== null && (doc.hasStylesInSource || Object.keys(doc.styles).length > 0)) {
    zipFiles['styles.json'] = [strToU8(`${JSON.stringify(doc.styles, null, 2)}\n`), { level: 6 }];
  }

  // Pass through every binary/image/sound/unknown ZIP entry byte-for-byte
  for (const [rawEntryPath, bytes] of Object.entries(doc.binaryEntries)) {
    const safePath = assertSafeZipEntryPath(rawEntryPath);
    // Never zip virtual Android drawable/* references
    if (isVirtualDrawablePath(safePath)) continue;
    const lower = safePath.toLowerCase();
    const isPrecompressed = PRECOMPRESSED_EXTENSIONS.some((ext) => lower.endsWith(ext));
    zipFiles[safePath] = [bytes, { level: isPrecompressed ? 0 : 6 }];
  }

  return zipSync(zipFiles);
}

function collectExtensionKeys(obj: Record<string, unknown>, target: Set<string>): void {
  for (const key of Object.keys(obj)) {
    if (key.startsWith('ext_')) {
      target.add(key);
    }
  }
}

export function inspectObzDocument(doc: ObzDocument): BoardsetInspectionSummary {
  const extKeys = new Set<string>();
  collectExtensionKeys(doc.manifest, extKeys);

  const pinnedCoreIds = new Set<string>();
  for (const board of Object.values(doc.boardsById)) {
    if (typeof board.ext_hermes_pinned_core_board_id === 'string' && board.ext_hermes_pinned_core_board_id) {
      pinnedCoreIds.add(board.ext_hermes_pinned_core_board_id);
    }
  }

  let totalTiles = 0;
  let totalHidden = 0;
  let totalFolders = 0;
  const virtualDrawables = new Set<string>();
  const boardItems: BoardSummaryItem[] = [];

  for (const [boardId, board] of Object.entries(doc.boardsById)) {
    collectExtensionKeys(board, extKeys);
    const buttons = board.buttons ?? [];
    let hiddenCount = 0;
    let folderCount = 0;

    for (const btn of buttons) {
      collectExtensionKeys(btn, extKeys);
      if (isButtonHidden(btn)) hiddenCount += 1;
      if (btn.load_board != null || btn.ext_hermes_behavior?.kind === 'folder') {
        folderCount += 1;
      }
      if (typeof btn.ext_hermestalk_icon_key === 'string' && btn.ext_hermestalk_icon_key.trim().length > 0) {
        virtualDrawables.add(`drawable/${btn.ext_hermestalk_icon_key.trim()}`);
      }
    }

    for (const img of board.images ?? []) {
      collectExtensionKeys(img, extKeys);
      if (isVirtualDrawablePath(img.path) && img.path) {
        virtualDrawables.add(img.path);
      }
    }
    for (const snd of board.sounds ?? []) {
      collectExtensionKeys(snd, extKeys);
    }

    totalTiles += buttons.length;
    totalHidden += hiddenCount;
    totalFolders += folderCount;

    const rows = board.grid?.rows ?? board.grid?.order?.length ?? 0;
    const columns = board.grid?.columns ?? board.grid?.order?.[0]?.length ?? 0;
    const pageRows = typeof board.ext_hermes_page_rows === 'number' ? board.ext_hermes_page_rows : null;

    boardItems.push({
      id: boardId,
      name: board.name?.trim() || boardId,
      path: doc.boardPathsById[boardId] ?? defaultBoardArchivePath(boardId),
      locale: board.locale || doc.manifest.ext_hermes_boardset?.default_locale || 'el',
      rows,
      columns,
      pageRows,
      tileCount: buttons.length,
      hiddenTileCount: hiddenCount,
      folderTileCount: folderCount,
      isRoot: boardId === doc.rootBoardId,
      isPinnedCore: pinnedCoreIds.has(boardId),
    });
  }

  let imageEntryCount = 0;
  let soundEntryCount = 0;
  let extraEntryCount = 0;
  for (const entryPath of Object.keys(doc.binaryEntries)) {
    if (isSoundZipPath(entryPath)) {
      soundEntryCount += 1;
    } else if (isImageZipPath(entryPath)) {
      imageEntryCount += 1;
    } else {
      extraEntryCount += 1;
    }
  }

  // Sort root first, then pinned core, then alphabetically
  boardItems.sort((a, b) => {
    if (a.isRoot !== b.isRoot) return a.isRoot ? -1 : 1;
    if (a.isPinnedCore !== b.isPinnedCore) return a.isPinnedCore ? -1 : 1;
    return a.name.localeCompare(b.name);
  });

  const rootBoard = doc.boardsById[doc.rootBoardId];
  const rootItem = boardItems.find((item) => item.isRoot) ?? boardItems[0];

  return {
    sourceKind: doc.sourceKind,
    sourceFileName: doc.sourceFileName,
    rootBoardId: doc.rootBoardId,
    rootBoardName: rootBoard?.name?.trim() || doc.rootBoardId,
    locale: rootItem?.locale || 'el',
    rows: rootItem?.rows ?? 0,
    columns: rootItem?.columns ?? 0,
    pageRows: rootItem?.pageRows ?? null,
    boardCount: boardItems.length,
    folderCount: totalFolders,
    tileCount: totalTiles,
    hiddenTileCount: totalHidden,
    imageEntryCount,
    soundEntryCount,
    extraEntryCount,
    virtualDrawableCount: virtualDrawables.size,
    extensionKeysDetected: Array.from(extKeys).sort(),
    boards: boardItems,
  };
}
