import { setButtonVisibility } from '../codec/hiddenState';
import { defaultBoardArchivePath, generateBoardId } from '../codec/ids';
import type {
  LoadBoardRef,
  ObfBoard,
  ObfButton,
  ObfImage,
  ObfVisibility,
  ObzDocument,
} from '../codec/types';
import { obfColorsForStyle } from '../theme/fitzgerald';
import { collectProtectedBoardIds, normalizeGridMatrix, type GridCellCoord } from './gridOps';

export const DEFAULT_FOLDER_COLUMNS = 5;
export const DEFAULT_FOLDER_ROWS = 3;

export interface TilePatch {
  label?: string;
  vocalization?: string | null;
  styleId?: string | null;
  customColorHex?: string | null;
  visibility?: ObfVisibility;
  loadBoard?: LoadBoardRef | null;
  stayInFolder?: boolean;
}

export interface AssignedImagePayload {
  path: string;
  bytes: Uint8Array;
  contentType: string;
  width: number;
  height: number;
  imageSource?: 'arasaac';
  arasaacId?: number;
}

export function updateBoardInDoc(
  doc: ObzDocument,
  boardId: string,
  updater: (board: ObfBoard) => ObfBoard,
): ObzDocument {
  const existing = doc.boardsById[boardId];
  if (!existing) return doc;
  const updated = updater(existing);
  if (updated === existing) return doc;
  return {
    ...doc,
    boardsById: {
      ...doc.boardsById,
      [boardId]: updated,
    },
  };
}

export function applyTilePatch(button: ObfButton, patch: TilePatch): ObfButton {
  let next: ObfButton = { ...button };

  if (patch.label !== undefined) {
    next.label = patch.label;
  }
  if (patch.vocalization !== undefined) {
    next.vocalization = patch.vocalization;
  }
  if (patch.styleId !== undefined) {
    const colors = obfColorsForStyle(patch.styleId, patch.customColorHex);
    next.ext_hermes_style_id = patch.styleId;
    next.background_color = colors.background_color;
    next.border_color = colors.border_color;
  }
  if (patch.visibility !== undefined) {
    next = setButtonVisibility(next, patch.visibility);
  }
  if (patch.loadBoard !== undefined) {
    next.load_board = patch.loadBoard;
    if (patch.loadBoard === null) {
      delete next.ext_hermestalk_stay_in_folder;
    }
  }
  if (patch.stayInFolder !== undefined) {
    next.ext_hermestalk_stay_in_folder = patch.stayInFolder;
  }
  return next;
}

export function isImagePathReferenced(doc: ObzDocument, imagePath: string): boolean {
  for (const board of Object.values(doc.boardsById)) {
    const imgIds = new Set(
      (board.images ?? []).filter((img) => img.path === imagePath).map((img) => img.id),
    );
    if (imgIds.size === 0) continue;
    if ((board.buttons ?? []).some((btn) => btn.image_id && imgIds.has(btn.image_id))) {
      return true;
    }
  }
  return false;
}

export function findFirstOpenSlot(board: ObfBoard): GridCellCoord | null {
  const { rows, columns, order } = normalizeGridMatrix(board);
  for (let r = 0; r < rows; r += 1) {
    for (let c = 0; c < columns; c += 1) {
      if (order[r]?.[c] === null) {
        return { row: r, col: c };
      }
    }
  }
  return null;
}

export interface MoveTileResult {
  doc: ObzDocument;
  moved: boolean;
  reason?: 'SAME_BOARD' | 'MISSING_BOARD' | 'EMPTY_SOURCE' | 'TARGET_FULL';
  destination?: GridCellCoord;
}

/**
 * Moves a tile from `sourceBoardId` `(from.row, from.col)` to the first open slot
 * in `targetBoardId`, clearing the source slot and copying referenced image/sound
 * definitions onto the target board while preserving all metadata verbatim.
 */
export function moveTileToBoardInDoc(
  doc: ObzDocument,
  sourceBoardId: string,
  from: GridCellCoord,
  targetBoardId: string,
): MoveTileResult {
  if (sourceBoardId === targetBoardId) {
    return { doc, moved: false, reason: 'SAME_BOARD' };
  }
  const sourceBoard = doc.boardsById[sourceBoardId];
  const targetBoard = doc.boardsById[targetBoardId];
  if (!sourceBoard || !targetBoard) {
    return { doc, moved: false, reason: 'MISSING_BOARD' };
  }

  const srcGrid = normalizeGridMatrix(sourceBoard);
  const buttonId = srcGrid.order[from.row]?.[from.col] ?? null;
  if (!buttonId) {
    return { doc, moved: false, reason: 'EMPTY_SOURCE' };
  }
  const button = (sourceBoard.buttons ?? []).find((b) => b.id === buttonId);
  if (!button) {
    return { doc, moved: false, reason: 'EMPTY_SOURCE' };
  }

  const openSlot = findFirstOpenSlot(targetBoard);
  if (!openSlot) {
    return { doc, moved: false, reason: 'TARGET_FULL' };
  }

  const nextSrcOrder = srcGrid.order.map((r, rIdx) =>
    rIdx === from.row ? r.map((c, cIdx) => (cIdx === from.col ? null : c)) : r,
  );
  const nextSrcButtons = (sourceBoard.buttons ?? []).filter((b) => b.id !== buttonId);

  const srcImageDef = button.image_id
    ? (sourceBoard.images ?? []).find((img) => img.id === button.image_id) ?? null
    : null;
  const srcSoundDef = button.sound_id
    ? (sourceBoard.sounds ?? []).find((snd) => snd.id === button.sound_id) ?? null
    : null;

  const imgStillUsedOnSrc =
    button.image_id != null && nextSrcButtons.some((b) => b.image_id === button.image_id);
  const sndStillUsedOnSrc =
    button.sound_id != null && nextSrcButtons.some((b) => b.sound_id === button.sound_id);

  const nextSourceBoard: ObfBoard = {
    ...sourceBoard,
    buttons: nextSrcButtons,
    grid: { ...(sourceBoard.grid ?? {}), rows: srcGrid.rows, columns: srcGrid.columns, order: nextSrcOrder },
    ...(sourceBoard.images
      ? {
          images: imgStillUsedOnSrc
            ? sourceBoard.images
            : sourceBoard.images.filter((img) => img.id !== button.image_id),
        }
      : {}),
    ...(sourceBoard.sounds
      ? {
          sounds: sndStillUsedOnSrc
            ? sourceBoard.sounds
            : sourceBoard.sounds.filter((snd) => snd.id !== button.sound_id),
        }
      : {}),
  };

  const tgtGrid = normalizeGridMatrix(targetBoard);
  const nextTgtOrder = tgtGrid.order.map((r, rIdx) =>
    rIdx === openSlot.row ? r.map((c, cIdx) => (cIdx === openSlot.col ? button.id : c)) : r,
  );
  const nextTgtImages =
    srcImageDef && !(targetBoard.images ?? []).some((img) => img.id === srcImageDef.id)
      ? [...(targetBoard.images ?? []), { ...srcImageDef }]
      : targetBoard.images;
  const nextTgtSounds =
    srcSoundDef && !(targetBoard.sounds ?? []).some((snd) => snd.id === srcSoundDef.id)
      ? [...(targetBoard.sounds ?? []), { ...srcSoundDef }]
      : targetBoard.sounds;

  const nextTargetBoard: ObfBoard = {
    ...targetBoard,
    buttons: [...(targetBoard.buttons ?? []), button],
    grid: { ...(targetBoard.grid ?? {}), rows: tgtGrid.rows, columns: tgtGrid.columns, order: nextTgtOrder },
    ...(nextTgtImages !== undefined ? { images: nextTgtImages } : {}),
    ...(nextTgtSounds !== undefined ? { sounds: nextTgtSounds } : {}),
  };

  return {
    doc: {
      ...doc,
      boardsById: {
        ...doc.boardsById,
        [sourceBoardId]: nextSourceBoard,
        [targetBoardId]: nextTargetBoard,
      },
    },
    moved: true,
    destination: openSlot,
  };
}

export function assignImageToTile(
  doc: ObzDocument,
  boardId: string,
  buttonId: string,
  image: AssignedImagePayload,
): ObzDocument {
  const board = doc.boardsById[boardId];
  if (!board) return doc;

  const targetButton = (board.buttons ?? []).find((btn) => btn.id === buttonId);
  const previousImageId = targetButton?.image_id ?? null;
  const previousImagePath = previousImageId
    ? (board.images ?? []).find((img) => img.id === previousImageId)?.path ?? null
    : null;

  const imageId = `img_${image.path.replace(/[^a-zA-Z0-9]/g, '_')}`;
  const existingImages = board.images ?? [];
  const baseImage: ObfImage = {
    id: imageId,
    path: image.path,
    content_type: image.contentType,
    width: image.width,
    height: image.height,
  };
  if (image.imageSource === 'arasaac') {
    baseImage.ext_hermestalk_image_source = 'arasaac';
    if (typeof image.arasaacId === 'number' && Number.isInteger(image.arasaacId)) {
      baseImage.ext_hermestalk_arasaac_id = image.arasaacId;
    }
  }

  const mergeImageEntry = (existing: ObfImage): ObfImage => {
    const merged: ObfImage = { ...existing, ...baseImage };
    if (image.imageSource !== 'arasaac') {
      delete merged.ext_hermestalk_image_source;
      delete merged.ext_hermestalk_arasaac_id;
    }
    return merged;
  };

  let nextImages = existingImages.some((img) => img.id === imageId)
    ? existingImages.map((img) => (img.id === imageId ? mergeImageEntry(img) : img))
    : [...existingImages, baseImage];

  const nextButtons = (board.buttons ?? []).map((btn) =>
    btn.id === buttonId
      ? {
          ...btn,
          image_id: imageId,
          ext_hermestalk_symbol_pack: null,
          ext_hermestalk_symbol_id: null,
          ext_hermestalk_icon_key: null,
        }
      : btn,
  );

  // Drop replaced board image entry when no longer referenced on this board
  if (
    previousImageId &&
    previousImageId !== imageId &&
    !nextButtons.some((btn) => btn.image_id === previousImageId)
  ) {
    nextImages = nextImages.filter((img) => img.id !== previousImageId);
  }

  let nextDoc: ObzDocument = {
    ...doc,
    manifest: {
      ...doc.manifest,
      paths: {
        ...(doc.manifest.paths ?? {}),
        images: {
          ...(doc.manifest.paths?.images ?? {}),
          [imageId]: image.path,
        },
      },
    },
    boardsById: {
      ...doc.boardsById,
      [boardId]: {
        ...board,
        buttons: nextButtons,
        images: nextImages,
      },
    },
    binaryEntries: {
      ...doc.binaryEntries,
      [image.path]: image.bytes,
    },
  };

  if (
    previousImagePath &&
    previousImagePath !== image.path &&
    !isImagePathReferenced(nextDoc, previousImagePath)
  ) {
    const nextBinaryEntries = { ...nextDoc.binaryEntries };
    delete nextBinaryEntries[previousImagePath];
    nextDoc = { ...nextDoc, binaryEntries: nextBinaryEntries };
  }

  return nextDoc;
}

export function removeImageFromTile(
  doc: ObzDocument,
  boardId: string,
  buttonId: string,
): ObzDocument {
  const board = doc.boardsById[boardId];
  if (!board) return doc;
  const button = (board.buttons ?? []).find((b) => b.id === buttonId);
  if (!button) return doc;
  const oldImageId = button.image_id;
  const oldImagePath = oldImageId
    ? (board.images ?? []).find((img) => img.id === oldImageId)?.path ?? null
    : null;

  const nextButtons = (board.buttons ?? []).map((btn) =>
    btn.id === buttonId
      ? {
          ...btn,
          image_id: null,
          ext_hermestalk_symbol_pack: null,
          ext_hermestalk_symbol_id: null,
          ext_hermestalk_icon_key: null,
        }
      : btn,
  );

  const stillUsedOnBoard =
    oldImageId != null && nextButtons.some((btn) => btn.image_id === oldImageId);
  const nextImages = stillUsedOnBoard
    ? board.images
    : (board.images ?? []).filter((img) => img.id !== oldImageId);

  let nextDoc: ObzDocument = {
    ...doc,
    boardsById: {
      ...doc.boardsById,
      [boardId]: {
        ...board,
        buttons: nextButtons,
        images: nextImages,
      },
    },
  };

  if (oldImagePath && !isImagePathReferenced(nextDoc, oldImagePath)) {
    const nextBinaryEntries = { ...nextDoc.binaryEntries };
    delete nextBinaryEntries[oldImagePath];
    nextDoc = { ...nextDoc, binaryEntries: nextBinaryEntries };
  }

  return nextDoc;
}

export function pruneUnreferencedChildBoards(
  doc: ObzDocument,
  candidateIds: string[],
): ObzDocument {
  if (candidateIds.length === 0) return doc;
  const protectedIds = collectProtectedBoardIds(doc);
  const nextBoards = { ...doc.boardsById };
  const nextPaths = { ...doc.boardPathsById };
  const queue = [...candidateIds];

  while (queue.length > 0) {
    const targetId = queue.shift()!;
    if (protectedIds.has(targetId) || !(targetId in nextBoards)) continue;

    let stillReferenced = false;
    for (const [bId, board] of Object.entries(nextBoards)) {
      if (bId === targetId) continue;
      if ((board.buttons ?? []).some((btn) => btn.load_board?.id === targetId)) {
        stillReferenced = true;
        break;
      }
    }
    if (stillReferenced) continue;

    const removed = nextBoards[targetId]!;
    delete nextBoards[targetId];
    delete nextPaths[targetId];

    for (const btn of removed.buttons ?? []) {
      if (btn.load_board?.id) queue.push(btn.load_board.id);
    }
  }

  return { ...doc, boardsById: nextBoards, boardPathsById: nextPaths };
}

export function createFolderBoardInDoc(
  doc: ObzDocument,
  name: string,
  templateBoardId?: string,
  linkFrom?: { boardId: string; buttonId: string },
): { doc: ObzDocument; folderId: string } {
  const template =
    (templateBoardId ? doc.boardsById[templateBoardId] : null) ??
    doc.boardsById[doc.rootBoardId];

  const folderId = generateBoardId();
  const folderPath = defaultBoardArchivePath(folderId);
  const folderName = name.trim() || 'Νέος φάκελος';

  // Default newly created folders to 5x3 (15 cells, matching HermesTalk folders)
  const cols = DEFAULT_FOLDER_COLUMNS;
  const rows = DEFAULT_FOLDER_ROWS;

  const newBoard: ObfBoard = {
    format: 'open-board-0.1',
    id: folderId,
    locale: template?.locale ?? doc.manifest.ext_hermes_boardset?.default_locale ?? 'el',
    name: folderName,
    buttons: [],
    grid: {
      rows,
      columns: cols,
      order: Array.from({ length: rows }, () => Array.from({ length: cols }, () => null)),
    },
    images: [],
    sounds: [],
    ext_hermes_board_type: 'grid',
    ext_hermes_pinned_core_board_id: template?.ext_hermes_pinned_core_board_id ?? null,
    ext_hermes_paging_mode: template?.ext_hermes_paging_mode ?? 'vertical_snap',
    ext_hermes_page_rows: rows,
    ext_hermes_auto_return: 'inherit',
    ext_hermes_layout_geometry: template?.ext_hermes_layout_geometry
      ? { ...template.ext_hermes_layout_geometry }
      : { cell_gap_dp: 8, grid_padding_dp: 10 },
  };

  let nextDoc: ObzDocument = {
    ...doc,
    boardsById: { ...doc.boardsById, [folderId]: newBoard },
    boardPathsById: { ...doc.boardPathsById, [folderId]: folderPath },
  };

  if (linkFrom) {
    nextDoc = updateBoardInDoc(nextDoc, linkFrom.boardId, (b) => ({
      ...b,
      buttons: (b.buttons ?? []).map((btn) =>
        btn.id === linkFrom.buttonId
          ? { ...btn, load_board: { id: folderId, path: folderPath, name: folderName } }
          : btn,
      ),
    }));
  }

  return { doc: nextDoc, folderId };
}

export function deleteFolderBoardFromDoc(doc: ObzDocument, boardId: string): ObzDocument {
  const protectedIds = collectProtectedBoardIds(doc);
  if (protectedIds.has(boardId) || !doc.boardsById[boardId]) return doc;

  const nextBoards: Record<string, ObfBoard> = {};
  for (const [bId, board] of Object.entries(doc.boardsById)) {
    if (bId === boardId) continue;
    nextBoards[bId] = {
      ...board,
      buttons: (board.buttons ?? []).map((btn) =>
        btn.load_board?.id === boardId ? { ...btn, load_board: null } : btn,
      ),
    };
  }
  const nextPaths = { ...doc.boardPathsById };
  delete nextPaths[boardId];

  return { ...doc, boardsById: nextBoards, boardPathsById: nextPaths };
}

export function touchBoardsetRevisionForExport(doc: ObzDocument): ObzDocument {
  const meta = doc.manifest.ext_hermes_boardset;
  if (!meta) return doc;
  const nextRevision = typeof meta.revision === 'number' ? meta.revision + 1 : 1;
  return {
    ...doc,
    manifest: {
      ...doc.manifest,
      ext_hermes_boardset: {
        ...meta,
        revision: nextRevision,
        updated_at: new Date().toISOString(),
      },
    },
  };
}
