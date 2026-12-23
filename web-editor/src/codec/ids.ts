import type { LoadBoardRef } from './types';

function defaultRandomHex12(): string {
  if (typeof globalThis.crypto !== 'undefined' && typeof globalThis.crypto.randomUUID === 'function') {
    return globalThis.crypto.randomUUID().replace(/-/g, '').slice(0, 12);
  }
  const bytes = new Uint8Array(6);
  if (typeof globalThis.crypto !== 'undefined' && typeof globalThis.crypto.getRandomValues === 'function') {
    globalThis.crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i += 1) {
      bytes[i] = Math.floor(Math.random() * 256);
    }
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * Generates a new HermesTalk button ID (`btn_<12char>`) matching Android's `BoardsetEditorEngine`.
 */
export function generateButtonId(randomHex12: () => string = defaultRandomHex12): string {
  const suffix = randomHex12().replace(/[^a-zA-Z0-9]/g, '').slice(0, 12).padEnd(12, '0');
  return `btn_${suffix}`;
}

/**
 * Generates a new HermesTalk board ID (`board_<12char>`) matching Android's `BoardsetEditorEngine`.
 */
export function generateBoardId(randomHex12: () => string = defaultRandomHex12): string {
  const suffix = randomHex12().replace(/[^a-zA-Z0-9]/g, '').slice(0, 12).padEnd(12, '0');
  return `board_${suffix}`;
}

export function sanitizeFileSegment(raw: string): string {
  const cleaned = raw.replace(/[^a-zA-Z0-9._-]/g, '_');
  return cleaned.length > 0 ? cleaned : 'item';
}

export function defaultBoardArchivePath(boardId: string): string {
  return `boards/${sanitizeFileSegment(boardId)}.obf`;
}

/**
 * Preserves an existing `load_board.path` verbatim on imported boards; only fills a fallback
 * path when `load_board.path` is absent/blank and `load_board.id` is present.
 */
export function normalizeLoadBoardPath(
  loadBoard: LoadBoardRef | null | undefined,
  boardPathsById: Record<string, string>,
): LoadBoardRef | null | undefined {
  if (!loadBoard) return loadBoard;
  const existingPath = typeof loadBoard.path === 'string' ? loadBoard.path.trim() : '';
  if (existingPath.length > 0) {
    return loadBoard;
  }
  const targetId = typeof loadBoard.id === 'string' ? loadBoard.id.trim() : '';
  if (targetId.length === 0) {
    return loadBoard;
  }
  const resolvedPath = boardPathsById[targetId] ?? defaultBoardArchivePath(targetId);
  return {
    ...loadBoard,
    path: resolvedPath,
  };
}
