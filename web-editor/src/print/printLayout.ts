import { isButtonHidden } from '../codec/hiddenState';
import { isVirtualDrawablePath } from '../codec/obzCodec';
import type { ObfBoard, ObfButton, ObfImage, ObzDocument } from '../codec/types';
import {
  buildBoardPathLabel,
  collectOrderedBoardIds,
  type SearchBoardLabels,
} from '../state/boardSearch';
import type { FolderTreeResult } from '../state/folderTree';
import { getPageSlice, normalizeGridMatrix } from '../state/gridOps';

export type PrintMode = 'board' | 'cutout';
export type PrintScope = 'active_page' | 'active_board' | 'all_boards';
export type PrintOrientation = 'landscape' | 'portrait';
export type PrintCutoutDensity = 12 | 24;
export type PrintColorMode = 'color' | 'ink_saver';

export interface PrintOptions {
  mode: PrintMode;
  scope: PrintScope;
  orientation: PrintOrientation;
  cutoutDensity: PrintCutoutDensity;
  colorMode: PrintColorMode;
  excludeHidden: boolean;
  includePinnedCore: boolean;
  includeArasaacAttribution: boolean;
}

export const DEFAULT_PRINT_OPTIONS: PrintOptions = {
  mode: 'board',
  scope: 'active_page',
  orientation: 'landscape',
  cutoutDensity: 12,
  colorMode: 'color',
  excludeHidden: true,
  includePinnedCore: false,
  includeArasaacAttribution: true,
};

export interface PrintTileCell {
  key: string;
  button: ObfButton;
  imageDef: ObfImage | null;
  isHidden: boolean;
  isTextOnly: boolean;
  isFolder: boolean;
  boardName?: string;
}

export interface PrintPinnedCoreStrip {
  boardId: string;
  boardName: string;
  columns: number;
  rows: number;
  cells: Array<Array<PrintTileCell | null>>;
}

export interface FullBoardPrintPage {
  key: string;
  boardId: string;
  boardName: string;
  boardPath: string;
  pageIndex: number;
  pageCount: number;
  columns: number;
  rows: number;
  cells: Array<Array<PrintTileCell | null>>;
  pinnedCore: PrintPinnedCoreStrip | null;
}

export interface CutoutPrintPage {
  key: string;
  pageIndex: number;
  pageCount: number;
  columns: number;
  rows: number;
  cards: PrintTileCell[];
}

export function getCutoutGridDimensions(
  density: PrintCutoutDensity,
  orientation: PrintOrientation,
): { columns: number; rows: number } {
  if (density === 24) {
    return orientation === 'landscape' ? { columns: 6, rows: 4 } : { columns: 4, rows: 6 };
  }
  return orientation === 'landscape' ? { columns: 4, rows: 3 } : { columns: 3, rows: 4 };
}

function buildLookups(board: ObfBoard): {
  buttonsById: Map<string, ObfButton>;
  imagesById: Map<string, ObfImage>;
} {
  const buttonsById = new Map<string, ObfButton>();
  for (const btn of board.buttons ?? []) {
    buttonsById.set(btn.id, btn);
  }
  const imagesById = new Map<string, ObfImage>();
  for (const img of board.images ?? []) {
    imagesById.set(img.id, img);
  }
  return { buttonsById, imagesById };
}

function buildPrintCell(
  boardId: string,
  row: number,
  col: number,
  button: ObfButton | null,
  imagesById: Map<string, ObfImage>,
  excludeHidden: boolean,
  boardName?: string,
): PrintTileCell | null {
  if (!button) return null;
  const isHidden = isButtonHidden(button);
  if (excludeHidden && isHidden) return null;
  return {
    key: `${boardId}:${row}:${col}:${button.id}`,
    button,
    imageDef: button.image_id ? imagesById.get(button.image_id) ?? null : null,
    isHidden,
    isTextOnly: button.ext_hermes_visibility === 'text_only',
    isFolder: Boolean(button.load_board?.id),
    ...(boardName ? { boardName } : {}),
  };
}

function buildPinnedCoreStrip(
  doc: ObzDocument,
  board: ObfBoard,
  excludeHidden: boolean,
  coreLabel: string,
): PrintPinnedCoreStrip | null {
  const coreId = board.ext_hermes_pinned_core_board_id ?? null;
  if (!coreId || coreId === board.id) return null;
  const coreBoard = doc.boardsById[coreId];
  if (!coreBoard) return null;

  const { rows, columns, order } = normalizeGridMatrix(coreBoard);
  const { buttonsById, imagesById } = buildLookups(coreBoard);
  const cells: Array<Array<PrintTileCell | null>> = order.map((rowArr, r) =>
    rowArr.map((btnId, c) =>
      buildPrintCell(
        coreBoard.id,
        r,
        c,
        btnId ? buttonsById.get(btnId) ?? null : null,
        imagesById,
        excludeHidden,
      ),
    ),
  );

  return {
    boardId: coreBoard.id,
    boardName: coreBoard.name?.trim() || coreLabel,
    columns,
    rows,
    cells,
  };
}

function resolveTargetBoardIds(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
  activeBoardId: string,
  options: Pick<PrintOptions, 'scope' | 'includePinnedCore' | 'mode'>,
): string[] {
  if (options.scope !== 'all_boards') {
    return doc.boardsById[activeBoardId] ? [activeBoardId] : [doc.rootBoardId];
  }

  const allIds = collectOrderedBoardIds(doc, folderTree);
  if (options.mode === 'board' && options.includePinnedCore) {
    const pinnedCoreIds = new Set<string>();
    for (const board of Object.values(doc.boardsById)) {
      if (board.ext_hermes_pinned_core_board_id) {
        pinnedCoreIds.add(board.ext_hermes_pinned_core_board_id);
      }
    }
    const filtered = allIds.filter((id) => !pinnedCoreIds.has(id));
    if (filtered.length > 0) return filtered;
  }
  return allIds;
}

export function planFullBoardPages(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
  activeBoardId: string,
  activePageIndex: number,
  options: PrintOptions,
  labels: SearchBoardLabels,
): FullBoardPrintPage[] {
  const boardIds = resolveTargetBoardIds(doc, folderTree, activeBoardId, options);
  const rootPinnedCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
  const pages: FullBoardPrintPage[] = [];

  for (const boardId of boardIds) {
    const board = doc.boardsById[boardId];
    if (!board) continue;
    const { buttonsById, imagesById } = buildLookups(board);
    const boardName =
      boardId === doc.rootBoardId
        ? labels.homeLabel
        : boardId === rootPinnedCoreId
          ? labels.coreLabel
          : board.name?.trim() || boardId;
    const boardPath = buildBoardPathLabel(doc, folderTree, boardId, labels);

    const firstSlice = getPageSlice(board, activePageIndex);
    const pageIndices =
      options.scope === 'active_page' && boardId === activeBoardId
        ? [firstSlice.pageIndex]
        : Array.from({ length: firstSlice.pageCount }, (_, idx) => idx);

    const pinnedCore = options.includePinnedCore
      ? buildPinnedCoreStrip(doc, board, options.excludeHidden, labels.coreLabel)
      : null;

    for (const pIdx of pageIndices) {
      const slice = getPageSlice(board, pIdx);
      const cells: Array<Array<PrintTileCell | null>> = slice.rows.map((rowArr, localR) => {
        const actualR = slice.startRow + localR;
        return rowArr.map((btnId, c) =>
          buildPrintCell(
            board.id,
            actualR,
            c,
            btnId ? buttonsById.get(btnId) ?? null : null,
            imagesById,
            options.excludeHidden,
          ),
        );
      });

      pages.push({
        key: `${boardId}:page:${slice.pageIndex}`,
        boardId,
        boardName,
        boardPath,
        pageIndex: slice.pageIndex,
        pageCount: slice.pageCount,
        columns: slice.columns,
        rows: slice.rows.length,
        cells,
        pinnedCore,
      });
    }
  }

  return pages;
}

export function planCutoutPages(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
  activeBoardId: string,
  activePageIndex: number,
  options: PrintOptions,
  labels: SearchBoardLabels,
): { pages: CutoutPrintPage[]; totalCards: number } {
  const boardIds = resolveTargetBoardIds(doc, folderTree, activeBoardId, options);
  const rootPinnedCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
  const cards: PrintTileCell[] = [];

  for (const boardId of boardIds) {
    const board = doc.boardsById[boardId];
    if (!board) continue;
    const { buttonsById, imagesById } = buildLookups(board);
    const boardName =
      boardId === doc.rootBoardId
        ? labels.homeLabel
        : boardId === rootPinnedCoreId
          ? labels.coreLabel
          : board.name?.trim() || boardId;

    if (options.scope === 'active_page' && boardId === activeBoardId) {
      const slice = getPageSlice(board, activePageIndex);
      slice.rows.forEach((rowArr, localR) => {
        const actualR = slice.startRow + localR;
        rowArr.forEach((btnId, c) => {
          const cell = buildPrintCell(
            boardId,
            actualR,
            c,
            btnId ? buttonsById.get(btnId) ?? null : null,
            imagesById,
            options.excludeHidden,
            boardName,
          );
          if (cell) cards.push(cell);
        });
      });
    } else {
      const { order } = normalizeGridMatrix(board);
      order.forEach((rowArr, r) => {
        rowArr.forEach((btnId, c) => {
          const cell = buildPrintCell(
            boardId,
            r,
            c,
            btnId ? buttonsById.get(btnId) ?? null : null,
            imagesById,
            options.excludeHidden,
            boardName,
          );
          if (cell) cards.push(cell);
        });
      });
    }
  }

  const perPage = options.cutoutDensity;
  const { columns, rows } = getCutoutGridDimensions(perPage, options.orientation);
  const pageCount = Math.ceil(cards.length / perPage);
  const pages: CutoutPrintPage[] = [];

  for (let i = 0; i < pageCount; i += 1) {
    const chunk = cards.slice(i * perPage, (i + 1) * perPage);
    pages.push({
      key: `cutout:page:${i}`,
      pageIndex: i,
      pageCount,
      columns,
      rows,
      cards: chunk,
    });
  }

  return { pages, totalCards: cards.length };
}

export interface PrintJobPlan {
  boardPages?: FullBoardPrintPage[];
  cutoutPages?: CutoutPrintPage[];
}

export function isArasaacImage(imageDef: ObfImage | null | undefined): boolean {
  if (!imageDef) return false;
  if (imageDef.ext_hermestalk_image_source === 'arasaac') return true;
  if (typeof imageDef.url === 'string' && imageDef.url.toLowerCase().includes('arasaac.org')) {
    return true;
  }
  return false;
}

function iterateRenderedPrintCells(job: PrintJobPlan): PrintTileCell[] {
  const cells: PrintTileCell[] = [];
  for (const page of job.boardPages ?? []) {
    if (page.pinnedCore) {
      for (const row of page.pinnedCore.cells) {
        for (const cell of row) {
          if (cell) cells.push(cell);
        }
      }
    }
    for (const row of page.cells) {
      for (const cell of row) {
        if (cell) cells.push(cell);
      }
    }
  }
  for (const page of job.cutoutPages ?? []) {
    for (const card of page.cards) {
      cells.push(card);
    }
  }
  return cells;
}

/**
 * Inspects only the tiles actually rendered in the current print job (respecting
 * `excludeHidden`, board/page scope, Core Words toggle, and ignoring `text_only` tiles)
 * and returns `true` iff any rendered image carries ARASAAC provenance or an `arasaac.org` URL.
 */
export function hasArasaacSymbols(job: PrintJobPlan): boolean {
  for (const cell of iterateRenderedPrintCells(job)) {
    if (cell.isTextOnly) continue;
    if (isArasaacImage(cell.imageDef)) return true;
  }
  return false;
}

/**
 * Returns `true` when the print job contains at least one rendered non-virtual custom image
 * that does not carry an ARASAAC provenance tag (e.g., local photos or pre-v0.3.0 embeds).
 */
export function hasUntaggedCustomImages(job: PrintJobPlan): boolean {
  for (const cell of iterateRenderedPrintCells(job)) {
    if (cell.isTextOnly || !cell.imageDef) continue;
    if (isVirtualDrawablePath(cell.imageDef.path)) continue;
    if (!isArasaacImage(cell.imageDef)) return true;
  }
  return false;
}
