import { isButtonHidden } from '../codec/hiddenState';
import type { ObfBoard, ObfButton, ObfImage, ObzDocument } from '../codec/types';
import { getAncestorIds, type FolderTreeNode, type FolderTreeResult } from './folderTree';
import { normalizeGridMatrix } from './gridOps';

export interface TileSearchResult {
  key: string;
  boardId: string;
  boardName: string;
  boardPath: string;
  button: ObfButton;
  imageDef: ObfImage | null;
  row: number;
  col: number;
  pageIndex: number;
  pageNumber: number;
  isHidden: boolean;
  isTextOnly: boolean;
  matchField: 'label' | 'vocalization';
}

export interface SearchBoardLabels {
  homeLabel: string;
  coreLabel: string;
}

const DEFAULT_MAX_SEARCH_RESULTS = 80;

/**
 * Normalizes Greek and English strings for accent-insensitive, case-insensitive,
 * and final-sigma-insensitive (`ς` -> `σ`) matching.
 */
export function normalizeSearchText(input: string | null | undefined): string {
  if (!input) return '';
  return input
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLocaleLowerCase('el')
    .replace(/ς/g, 'σ')
    .trim();
}

export function buildBoardPathLabel(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
  boardId: string,
  labels: SearchBoardLabels,
): string {
  if (boardId === doc.rootBoardId) {
    return labels.homeLabel;
  }
  const rootPinnedCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
  if (boardId === rootPinnedCoreId) {
    return labels.coreLabel;
  }

  const boardName = doc.boardsById[boardId]?.name?.trim() || boardId;
  const ancestors = getAncestorIds(folderTree, boardId).reverse();
  const ancestorNames = ancestors.map((id) => doc.boardsById[id]?.name?.trim() || id);

  const rootParent = folderTree.parentById[ancestors[0] ?? boardId] ?? null;
  if (rootParent === doc.rootBoardId) {
    return [labels.homeLabel, ...ancestorNames, boardName].join(' › ');
  }
  if (rootParent && rootParent === rootPinnedCoreId) {
    return [labels.coreLabel, ...ancestorNames, boardName].join(' › ');
  }
  if (ancestorNames.length > 0) {
    return [...ancestorNames, boardName].join(' › ');
  }
  return boardName;
}

export function collectOrderedBoardIds(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
): string[] {
  const ordered: string[] = [];
  const seen = new Set<string>();
  const push = (id: string | null | undefined) => {
    if (!id || seen.has(id) || !(id in doc.boardsById)) return;
    seen.add(id);
    ordered.push(id);
  };

  push(doc.rootBoardId);
  const rootCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
  push(rootCoreId);

  const walk = (nodes: FolderTreeNode[]) => {
    for (const node of nodes) {
      push(node.boardId);
      if (node.children.length > 0) walk(node.children);
    }
  };
  walk(folderTree.roots);

  for (const item of folderTree.unlinked) {
    push(item.boardId);
  }
  for (const id of Object.keys(doc.boardsById)) {
    push(id);
  }
  return ordered;
}

function resolvePageIndex(board: ObfBoard, row: number, totalRows: number): number {
  const pageRows =
    typeof board.ext_hermes_page_rows === 'number' && board.ext_hermes_page_rows > 0
      ? Math.floor(board.ext_hermes_page_rows)
      : totalRows;
  return Math.max(0, Math.floor(row / Math.max(1, pageRows)));
}

interface RankedSearchResult {
  score: number;
  orderIndex: number;
  result: TileSearchResult;
}

export function searchTilesAcrossBoardset(
  doc: ObzDocument,
  folderTree: FolderTreeResult,
  rawQuery: string,
  labels: SearchBoardLabels,
  limit: number = DEFAULT_MAX_SEARCH_RESULTS,
): TileSearchResult[] {
  const needle = normalizeSearchText(rawQuery);
  if (!needle) return [];

  const boardIds = collectOrderedBoardIds(doc, folderTree);
  const ranked: RankedSearchResult[] = [];
  let orderIndex = 0;

  for (const boardId of boardIds) {
    const board = doc.boardsById[boardId];
    if (!board) continue;

    const { rows: totalRows, columns, order } = normalizeGridMatrix(board);
    const buttonsById = new Map<string, ObfButton>();
    for (const btn of board.buttons ?? []) {
      buttonsById.set(btn.id, btn);
    }
    const imagesById = new Map<string, ObfImage>();
    for (const img of board.images ?? []) {
      imagesById.set(img.id, img);
    }

    const boardName =
      boardId === doc.rootBoardId
        ? labels.homeLabel
        : boardId === doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id
          ? labels.coreLabel
          : board.name?.trim() || boardId;
    const boardPath = buildBoardPathLabel(doc, folderTree, boardId, labels);

    for (let r = 0; r < totalRows; r += 1) {
      for (let c = 0; c < columns; c += 1) {
        const btnId = order[r]?.[c];
        if (!btnId) continue;
        const button = buttonsById.get(btnId);
        if (!button) continue;

        const normLabel = normalizeSearchText(button.label);
        const normVocal = normalizeSearchText(button.vocalization);

        let matchField: 'label' | 'vocalization' | null = null;
        let score = 999;

        if (normLabel && normLabel === needle) {
          matchField = 'label';
          score = 0;
        } else if (normLabel && normLabel.startsWith(needle)) {
          matchField = 'label';
          score = 1;
        } else if (normLabel && normLabel.includes(needle)) {
          matchField = 'label';
          score = 2;
        } else if (normVocal && normVocal === needle) {
          matchField = 'vocalization';
          score = 3;
        } else if (normVocal && normVocal.startsWith(needle)) {
          matchField = 'vocalization';
          score = 4;
        } else if (normVocal && normVocal.includes(needle)) {
          matchField = 'vocalization';
          score = 5;
        }

        if (!matchField) continue;

        const pageIndex = resolvePageIndex(board, r, totalRows);
        const isHidden = isButtonHidden(button);
        const isTextOnly = button.ext_hermes_visibility === 'text_only';

        ranked.push({
          score,
          orderIndex,
          result: {
            key: `${boardId}:${r}:${c}:${button.id}`,
            boardId,
            boardName,
            boardPath,
            button,
            imageDef: button.image_id ? imagesById.get(button.image_id) ?? null : null,
            row: r,
            col: c,
            pageIndex,
            pageNumber: pageIndex + 1,
            isHidden,
            isTextOnly,
            matchField,
          },
        });
        orderIndex += 1;
      }
    }
  }

  ranked.sort((a, b) => a.score - b.score || a.orderIndex - b.orderIndex);
  return ranked.slice(0, Math.max(1, limit)).map((entry) => entry.result);
}
