import type { ObfBoard, ObfButton, ObfImage, ObfSound, ObzDocument } from '../codec/types';
import { generateButtonId } from '../codec/ids';
import { FITZGERALD_STYLE_IDS } from '../theme/fitzgerald';
import {
  createFolderBoardInDoc,
  updateBoardInDoc,
} from './docOps';
import {
  collectProtectedBoardIds,
  createEmptyButton,
  findFirstOpenSlotPreferringPage,
  normalizeGridMatrix,
  type GridCellCoord,
} from './gridOps';

export interface TileClipboardPayload {
  button: ObfButton;
  imageDef: ObfImage | null;
  soundDef: ObfSound | null;
}

export interface AutoLinkedFolderResult {
  doc: ObzDocument;
  folderId: string;
  placedTile: boolean;
  linkedBoardId: string | null;
  linkedCell: GridCellCoord | null;
  linkedPageIndex: number | null;
}

export interface PlaceFolderTileResult {
  doc: ObzDocument;
  placed: boolean;
  reason?: 'MISSING_BOARD' | 'TARGET_FULL';
  targetBoardId?: string;
  destination?: GridCellCoord;
  destinationPageIndex?: number;
}

export interface PasteTileResult {
  doc: ObzDocument;
  pasted: boolean;
  newButtonId?: string;
}

/**
 * Resolves where a new folder link tile should be placed when creating a folder from the sidebar:
 * if currently viewing a pinned Core Words board, place it on the Home board instead.
 */
export function resolveFolderPlacementBoardId(
  doc: ObzDocument,
  activeBoardId: string | null | undefined,
): string {
  const pinnedCoreIds = new Set<string>();
  for (const board of Object.values(doc.boardsById)) {
    if (board.ext_hermes_pinned_core_board_id) {
      pinnedCoreIds.add(board.ext_hermes_pinned_core_board_id);
    }
  }
  if (activeBoardId && doc.boardsById[activeBoardId] && !pinnedCoreIds.has(activeBoardId)) {
    return activeBoardId;
  }
  return doc.rootBoardId;
}

/**
 * Computes the set of folder board IDs (excluding root and pinned core boards)
 * that are not referenced by any tile's `load_board.id` anywhere in the boardset.
 */
export function collectUnlinkedFolderIds(doc: ObzDocument): Set<string> {
  const protectedIds = collectProtectedBoardIds(doc);
  const referenced = new Set<string>();

  for (const board of Object.values(doc.boardsById)) {
    for (const btn of board.buttons ?? []) {
      const targetId = btn.load_board?.id;
      if (targetId) {
        referenced.add(targetId);
      }
    }
  }

  const unlinked = new Set<string>();
  for (const boardId of Object.keys(doc.boardsById)) {
    if (!protectedIds.has(boardId) && !referenced.has(boardId)) {
      unlinked.add(boardId);
    }
  }
  return unlinked;
}

function buildLinkedFolderButton(
  folderName: string,
  folderId: string,
  folderPath: string,
  randomHex12?: () => string,
): ObfButton {
  const base = createEmptyButton(folderName, FITZGERALD_STYLE_IDS.FOLDER, randomHex12);
  return {
    ...base,
    load_board: {
      id: folderId,
      path: folderPath,
      name: folderName,
    },
    ext_hermes_behavior: {
      kind: 'folder',
      speak_on_tap: false,
    },
  };
}

/**
 * Creates a new 5x3 folder board AND places a linked `fitzgerald_folder` tile into:
 * - `preferredCell` (when right-clicking an empty cell -> "Add folder here"), OR
 * - the first empty slot of the active board (or Home board if viewing Core Words).
 * If the target board is full, still creates the folder and returns `placedTile: false`.
 */
export function createAutoLinkedFolderInDoc(
  doc: ObzDocument,
  name: string,
  activeBoardId: string | null | undefined,
  preferredCell?: { boardId: string; row: number; col: number },
  randomHex12?: () => string,
  preferredPageIndex: number = 0,
): AutoLinkedFolderResult {
  const templateBoardId = preferredCell?.boardId ?? activeBoardId ?? doc.rootBoardId;
  const { doc: docWithFolder, folderId } = createFolderBoardInDoc(doc, name, templateBoardId);
  const folderBoard = docWithFolder.boardsById[folderId]!;
  const folderPath = docWithFolder.boardPathsById[folderId]!;
  const folderName = folderBoard.name?.trim() || name.trim() || 'Νέος φάκελος';

  const targetBoardId = preferredCell
    ? preferredCell.boardId
    : resolveFolderPlacementBoardId(docWithFolder, activeBoardId);
  const targetBoard = docWithFolder.boardsById[targetBoardId];
  if (!targetBoard) {
    return {
      doc: docWithFolder,
      folderId,
      placedTile: false,
      linkedBoardId: null,
      linkedCell: null,
      linkedPageIndex: null,
    };
  }

  const grid = normalizeGridMatrix(targetBoard);
  let targetSlot: GridCellCoord | null = null;
  let targetPageIndex: number | null = null;

  if (preferredCell) {
    const inBounds =
      preferredCell.row >= 0 &&
      preferredCell.row < grid.rows &&
      preferredCell.col >= 0 &&
      preferredCell.col < grid.columns;
    if (inBounds && grid.order[preferredCell.row]?.[preferredCell.col] === null) {
      targetSlot = { row: preferredCell.row, col: preferredCell.col };
      const pageRows =
        typeof targetBoard.ext_hermes_page_rows === 'number' && targetBoard.ext_hermes_page_rows > 0
          ? Math.floor(targetBoard.ext_hermes_page_rows)
          : grid.rows;
      targetPageIndex = Math.floor(preferredCell.row / Math.max(1, pageRows));
    }
  } else {
    const startPage = targetBoardId === activeBoardId ? preferredPageIndex : 0;
    const match = findFirstOpenSlotPreferringPage(targetBoard, startPage);
    if (match) {
      targetSlot = match.coord;
      targetPageIndex = match.pageIndex;
    }
  }

  if (!targetSlot) {
    return {
      doc: docWithFolder,
      folderId,
      placedTile: false,
      linkedBoardId: null,
      linkedCell: null,
      linkedPageIndex: null,
    };
  }

  const folderTile = buildLinkedFolderButton(folderName, folderId, folderPath, randomHex12);
  const nextOrder = grid.order.map((r, rIdx) =>
    rIdx === targetSlot!.row
      ? r.map((c, cIdx) => (cIdx === targetSlot!.col ? folderTile.id : c))
      : r,
  );

  const nextDoc = updateBoardInDoc(docWithFolder, targetBoardId, (board) => ({
    ...board,
    buttons: [...(board.buttons ?? []), folderTile],
    grid: { ...(board.grid ?? {}), rows: grid.rows, columns: grid.columns, order: nextOrder },
  }));

  return {
    doc: nextDoc,
    folderId,
    placedTile: true,
    linkedBoardId: targetBoardId,
    linkedCell: targetSlot,
    linkedPageIndex: targetPageIndex,
  };
}

/**
 * Places a linked `fitzgerald_folder` tile for an existing folder board into the
 * first open slot of `activeBoardId` (searching `preferredPageIndex` first, then
 * remaining pages; falling back to Home board if viewing Core Words or the folder itself).
 */
export function placeFolderTileOnBoardInDoc(
  doc: ObzDocument,
  folderBoardId: string,
  activeBoardId: string | null | undefined,
  randomHex12?: () => string,
  preferredPageIndex: number = 0,
): PlaceFolderTileResult {
  const folderBoard = doc.boardsById[folderBoardId];
  const folderPath = doc.boardPathsById[folderBoardId];
  if (!folderBoard || !folderPath) {
    return { doc, placed: false, reason: 'MISSING_BOARD' };
  }

  const candidateId =
    activeBoardId === folderBoardId
      ? doc.rootBoardId
      : resolveFolderPlacementBoardId(doc, activeBoardId);
  const targetBoard = doc.boardsById[candidateId];
  if (!targetBoard) {
    return { doc, placed: false, reason: 'MISSING_BOARD' };
  }

  const startPage = candidateId === activeBoardId ? preferredPageIndex : 0;
  const openMatch = findFirstOpenSlotPreferringPage(targetBoard, startPage);
  if (!openMatch) {
    return { doc, placed: false, reason: 'TARGET_FULL', targetBoardId: candidateId };
  }

  const grid = normalizeGridMatrix(targetBoard);
  const folderName = folderBoard.name?.trim() || folderBoardId;
  const folderTile = buildLinkedFolderButton(folderName, folderBoardId, folderPath, randomHex12);
  const nextOrder = grid.order.map((r, rIdx) =>
    rIdx === openMatch.coord.row
      ? r.map((c, cIdx) => (cIdx === openMatch.coord.col ? folderTile.id : c))
      : r,
  );

  const nextDoc = updateBoardInDoc(doc, candidateId, (board) => ({
    ...board,
    buttons: [...(board.buttons ?? []), folderTile],
    grid: { ...(board.grid ?? {}), rows: grid.rows, columns: grid.columns, order: nextOrder },
  }));

  return {
    doc: nextDoc,
    placed: true,
    targetBoardId: candidateId,
    destination: openMatch.coord,
    destinationPageIndex: openMatch.pageIndex,
  };
}

export function copyTileFromBoard(
  doc: ObzDocument,
  boardId: string,
  buttonId: string,
): TileClipboardPayload | null {
  const board = doc.boardsById[boardId];
  if (!board) return null;
  const button = (board.buttons ?? []).find((b) => b.id === buttonId);
  if (!button) return null;

  const imageDef = button.image_id
    ? (board.images ?? []).find((img) => img.id === button.image_id) ?? null
    : null;
  const soundDef = button.sound_id
    ? (board.sounds ?? []).find((snd) => snd.id === button.sound_id) ?? null
    : null;

  return {
    button: structuredClone(button),
    imageDef: imageDef ? structuredClone(imageDef) : null,
    soundDef: soundDef ? structuredClone(soundDef) : null,
  };
}

/**
 * Clones a copied tile with a fresh `btn_<12char>` ID into an empty cell `(row, col)`,
 * preserving label, vocalization, style, visibility, image/sound refs, and extensions.
 */
export function pasteTileAtCellInDoc(
  doc: ObzDocument,
  targetBoardId: string,
  row: number,
  col: number,
  clipboard: TileClipboardPayload,
  randomHex12?: () => string,
): PasteTileResult {
  const board = doc.boardsById[targetBoardId];
  if (!board) return { doc, pasted: false };
  const grid = normalizeGridMatrix(board);
  if (row < 0 || row >= grid.rows || col < 0 || col >= grid.columns) {
    return { doc, pasted: false };
  }
  if (grid.order[row]?.[col] !== null) {
    return { doc, pasted: false };
  }

  const newButtonId = generateButtonId(randomHex12);
  const clonedButton: ObfButton = {
    ...structuredClone(clipboard.button),
    id: newButtonId,
  };

  const nextOrder = grid.order.map((r, rIdx) =>
    rIdx === row ? r.map((c, cIdx) => (cIdx === col ? newButtonId : c)) : r,
  );

  const nextImages =
    clipboard.imageDef && !(board.images ?? []).some((img) => img.id === clipboard.imageDef!.id)
      ? [...(board.images ?? []), structuredClone(clipboard.imageDef)]
      : board.images;
  const nextSounds =
    clipboard.soundDef && !(board.sounds ?? []).some((snd) => snd.id === clipboard.soundDef!.id)
      ? [...(board.sounds ?? []), structuredClone(clipboard.soundDef)]
      : board.sounds;

  const nextDoc = updateBoardInDoc(doc, targetBoardId, (b): ObfBoard => ({
    ...b,
    buttons: [...(b.buttons ?? []), clonedButton],
    grid: { ...(b.grid ?? {}), rows: grid.rows, columns: grid.columns, order: nextOrder },
    ...(nextImages !== undefined ? { images: nextImages } : {}),
    ...(nextSounds !== undefined ? { sounds: nextSounds } : {}),
  }));

  return {
    doc: nextDoc,
    pasted: true,
    newButtonId,
  };
}
