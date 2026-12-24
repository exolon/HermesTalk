import type { ObfBoard, ObfGrid, ObzDocument } from '../codec/types';
export {
  BOARD_SIZE_PRESETS,
  createEmptyButton,
  createNewBoardset,
  type NewBoardsetOptions,
} from './boardFactory';

export type DragReorderMode = 'swap' | 'shift';

export interface GridCellCoord {
  row: number;
  col: number;
}

export interface GridReorderResult {
  board: ObfBoard;
  didChange: boolean;
  destinationPageIndex: number;
}

export interface PageSliceInfo {
  pageIndex: number;
  pageCount: number;
  pageRows: number;
  startRow: number;
  endRowExclusive: number;
  columns: number;
  rows: Array<Array<string | null>>;
}

export function normalizeGridMatrix(board: ObfBoard): {
  rows: number;
  columns: number;
  order: Array<Array<string | null>>;
} {
  const rawOrder = board.grid?.order ?? [];
  const inferredCols = rawOrder.reduce((max, row) => Math.max(max, row.length), 0);
  const fallbackCols = inferredCols > 0 ? inferredCols : 4;
  const fallbackRows = rawOrder.length > 0 ? rawOrder.length : 3;
  const columns = Math.max(1, board.grid?.columns ?? fallbackCols, inferredCols);
  const rows = Math.max(1, board.grid?.rows ?? fallbackRows, rawOrder.length);

  const order: Array<Array<string | null>> = Array.from({ length: rows }, (_, r) => {
    const existingRow = rawOrder[r] ?? [];
    return Array.from({ length: columns }, (_, c) => {
      const value = existingRow[c];
      return typeof value === 'string' && value.trim().length > 0 ? value : null;
    });
  });

  return { rows, columns, order };
}

export function getPageSlice(board: ObfBoard, requestedPageIndex: number): PageSliceInfo {
  const { rows: totalRows, columns, order } = normalizeGridMatrix(board);
  const rawPageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : totalRows;
  const pageRows = Math.max(1, rawPageRows);
  const pageCount = Math.max(1, Math.ceil(totalRows / pageRows));
  const pageIndex = Math.max(0, Math.min(requestedPageIndex, pageCount - 1));
  const startRow = pageIndex * pageRows;
  const endRowExclusive = Math.min(totalRows, startRow + pageRows);

  const rows: Array<Array<string | null>> = [];
  for (let r = startRow; r < startRow + pageRows; r += 1) {
    rows.push(order[r] ? [...order[r]!] : Array.from({ length: columns }, () => null));
  }

  return {
    pageIndex,
    pageCount,
    pageRows,
    startRow,
    endRowExclusive,
    columns,
    rows,
  };
}

export interface OpenSlotMatch {
  coord: GridCellCoord;
  pageIndex: number;
}

/**
 * Searches the requested `preferredPageIndex` first, then scans all remaining pages
 * in reading order for the first empty (`null`) cell. Returns `null` only when every
 * page on the board has zero empty slots.
 */
export function findFirstOpenSlotPreferringPage(
  board: ObfBoard,
  preferredPageIndex: number = 0,
): OpenSlotMatch | null {
  const { rows: totalRows, columns, order } = normalizeGridMatrix(board);
  const rawPageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : totalRows;
  const pageRows = Math.max(1, rawPageRows);
  const pageCount = Math.max(1, Math.ceil(totalRows / pageRows));
  const startPage = Math.max(0, Math.min(preferredPageIndex, pageCount - 1));

  const pageOrder: number[] = [startPage];
  for (let p = 0; p < pageCount; p += 1) {
    if (p !== startPage) pageOrder.push(p);
  }

  for (const pageIdx of pageOrder) {
    const startRow = pageIdx * pageRows;
    const endRow = Math.min(totalRows, startRow + pageRows);
    for (let r = startRow; r < endRow; r += 1) {
      for (let c = 0; c < columns; c += 1) {
        if (order[r]?.[c] === null) {
          return { coord: { row: r, col: c }, pageIndex: pageIdx };
        }
      }
    }
  }
  return null;
}

/**
 * Pure 2D `.obf` `grid.order` reorder engine mirroring Android `GridReorderEngine.kt`.
 * Preserves explicit `null` spacer slots and grows by one full page (or one row) on Shift overflow.
 */
export function reorderGrid(
  board: ObfBoard,
  from: GridCellCoord,
  to: GridCellCoord,
  mode: DragReorderMode = 'swap',
): GridReorderResult {
  if (
    (from.row === to.row && from.col === to.col) ||
    from.row < 0 ||
    from.col < 0 ||
    to.row < 0 ||
    to.col < 0
  ) {
    return { board, didChange: false, destinationPageIndex: 0 };
  }

  const normalized = normalizeGridMatrix(board);
  const columns = Math.max(normalized.columns, from.col + 1, to.col + 1);
  const pageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : null;

  const baseRows = Math.max(normalized.rows, from.row + 1, to.row + 1);
  const targetRowCount =
    pageRows !== null && to.row >= normalized.rows
      ? Math.ceil(baseRows / pageRows) * pageRows
      : baseRows;

  const matrix: Array<Array<string | null>> = Array.from({ length: targetRowCount }, (_, r) => {
    const srcRow = normalized.order[r] ?? [];
    return Array.from({ length: columns }, (_, c) => srcRow[c] ?? null);
  });

  const sourceId = matrix[from.row]?.[from.col] ?? null;
  if (!sourceId) {
    return { board, didChange: false, destinationPageIndex: 0 };
  }

  let updatedOrder: Array<Array<string | null>>;
  if (mode === 'swap') {
    const targetId = matrix[to.row]![to.col] ?? null;
    matrix[from.row]![from.col] = targetId;
    matrix[to.row]![to.col] = sourceId;
    updatedOrder = matrix;
  } else {
    updatedOrder = applyInsertAndShift(matrix, columns, pageRows, from, to, sourceId);
  }

  const updatedGrid: ObfGrid = {
    ...(board.grid ?? {}),
    rows: updatedOrder.length,
    columns,
    order: updatedOrder,
  };

  const destinationPageIndex = pageRows ? Math.floor(to.row / pageRows) : 0;
  const didChange =
    updatedGrid.rows !== normalized.rows ||
    updatedGrid.columns !== normalized.columns ||
    !ordersEqual(updatedOrder, normalized.order);

  return {
    board: didChange ? { ...board, grid: updatedGrid } : board,
    didChange,
    destinationPageIndex,
  };
}

function applyInsertAndShift(
  matrix: Array<Array<string | null>>,
  columns: number,
  pageRows: number | null,
  from: GridCellCoord,
  to: GridCellCoord,
  sourceId: string,
): Array<Array<string | null>> {
  const flat: Array<string | null> = [];
  for (const row of matrix) {
    for (const cell of row) {
      flat.push(cell);
    }
  }

  const fromIdx = from.row * columns + from.col;
  const toIdx = to.row * columns + to.col;
  flat[fromIdx] = null;

  let carrying: string | null = sourceId;
  let cursor = toIdx;
  while (carrying !== null) {
    if (cursor >= flat.length) {
      const rowsToAdd = pageRows ?? 1;
      for (let i = 0; i < rowsToAdd * columns; i += 1) {
        flat.push(null);
      }
    }
    const displaced = flat[cursor] ?? null;
    flat[cursor] = carrying;
    carrying = displaced;
    cursor += 1;
  }

  const totalRows = flat.length / columns;
  return Array.from({ length: totalRows }, (_, r) =>
    flat.slice(r * columns, (r + 1) * columns),
  );
}

function ordersEqual(
  a: Array<Array<string | null>>,
  b: Array<Array<string | null>>,
): boolean {
  if (a.length !== b.length) return false;
  for (let r = 0; r < a.length; r += 1) {
    const rowA = a[r]!;
    const rowB = b[r]!;
    if (rowA.length !== rowB.length) return false;
    for (let c = 0; c < rowA.length; c += 1) {
      if (rowA[c] !== rowB[c]) return false;
    }
  }
  return true;
}

export function countClippedOccupiedCells(
  board: ObfBoard,
  newRows: number,
  newCols: number,
): number {
  const { rows, columns, order } = normalizeGridMatrix(board);
  let clipped = 0;
  for (let r = 0; r < rows; r += 1) {
    for (let c = 0; c < columns; c += 1) {
      if ((r >= newRows || c >= newCols) && order[r]?.[c] != null) {
        clipped += 1;
      }
    }
  }
  return clipped;
}

export function resizeBoardGrid(
  board: ObfBoard,
  requestedRows: number,
  requestedCols: number,
): ObfBoard {
  const newRows = Math.max(1, Math.min(24, Math.floor(requestedRows)));
  const newCols = Math.max(1, Math.min(12, Math.floor(requestedCols)));
  const { order } = normalizeGridMatrix(board);

  const nextOrder: Array<Array<string | null>> = Array.from({ length: newRows }, (_, r) =>
    Array.from({ length: newCols }, (_, c) => order[r]?.[c] ?? null),
  );

  const survivingIds = new Set<string>();
  for (const row of nextOrder) {
    for (const id of row) {
      if (id) survivingIds.add(id);
    }
  }

  const nextButtons = (board.buttons ?? []).filter((btn) => survivingIds.has(btn.id));
  const nextPageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > newRows
      ? newRows
      : board.ext_hermes_page_rows;

  return {
    ...board,
    buttons: nextButtons,
    grid: {
      ...(board.grid ?? {}),
      rows: newRows,
      columns: newCols,
      order: nextOrder,
    },
    ...(nextPageRows !== undefined ? { ext_hermes_page_rows: nextPageRows } : {}),
  };
}

export function addPageToBoard(board: ObfBoard): { board: ObfBoard; newPageIndex: number } {
  const { rows, columns, order } = normalizeGridMatrix(board);
  const pageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : rows;

  const extraRows: Array<Array<string | null>> = Array.from({ length: pageRows }, () =>
    Array.from({ length: columns }, () => null),
  );
  const nextOrder = [...order, ...extraRows];
  const newPageIndex = Math.floor(rows / pageRows);

  return {
    board: {
      ...board,
      ext_hermes_page_rows: pageRows,
      grid: {
        ...(board.grid ?? {}),
        rows: nextOrder.length,
        columns,
        order: nextOrder,
      },
    },
    newPageIndex,
  };
}

export function canPruneTrailingEmptyPage(board: ObfBoard): boolean {
  const { rows, order } = normalizeGridMatrix(board);
  const pageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : null;
  if (!pageRows || rows <= pageRows) return false;
  const lastPageStart = Math.floor((rows - 1) / pageRows) * pageRows;
  if (lastPageStart <= 0) return false;
  for (let r = lastPageStart; r < rows; r += 1) {
    if (order[r]?.some((cell) => cell !== null)) {
      return false;
    }
  }
  return true;
}

export function pruneTrailingEmptyPage(board: ObfBoard): ObfBoard {
  if (!canPruneTrailingEmptyPage(board)) return board;
  const { rows, columns, order } = normalizeGridMatrix(board);
  const pageRows = Math.floor(board.ext_hermes_page_rows!);
  const lastPageStart = Math.floor((rows - 1) / pageRows) * pageRows;
  const nextOrder = order.slice(0, lastPageStart);
  return {
    ...board,
    grid: {
      ...(board.grid ?? {}),
      rows: nextOrder.length,
      columns,
      order: nextOrder,
    },
  };
}

export function findReferencingTileCount(doc: ObzDocument, targetBoardId: string): number {
  let count = 0;
  for (const board of Object.values(doc.boardsById)) {
    for (const btn of board.buttons ?? []) {
      if (btn.load_board?.id === targetBoardId) {
        count += 1;
      }
    }
  }
  return count;
}

export function collectProtectedBoardIds(doc: ObzDocument): Set<string> {
  const protectedIds = new Set<string>([doc.rootBoardId]);
  for (const board of Object.values(doc.boardsById)) {
    if (board.ext_hermes_pinned_core_board_id) {
      protectedIds.add(board.ext_hermes_pinned_core_board_id);
    }
  }
  return protectedIds;
}
