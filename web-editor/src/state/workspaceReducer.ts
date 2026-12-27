import type { ObfBoard, ObzDocument } from '../codec/types';
import {
  applyTilePatch,
  assignImageToTile,
  createFolderBoardInDoc,
  deleteFolderBoardFromDoc,
  moveTileToBoardInDoc,
  pruneUnreferencedChildBoards,
  removeImageFromTile,
  touchBoardsetRevisionForExport,
  updateBoardInDoc,
  type AssignedImagePayload,
  type TilePatch,
} from './docOps';
import {
  createAutoLinkedFolderInDoc,
  pasteTileAtCellInDoc,
  placeFolderTileOnBoardInDoc,
} from './folderAndClipOps';
import {
  addPageToBoard,
  createEmptyButton,
  normalizeGridMatrix,
  pruneTrailingEmptyPage,
  reorderGrid,
  resizeBoardGrid,
} from './gridOps';
import type {
  CellSelection,
  PaintBrush,
  WorkspaceAction,
  WorkspaceState,
} from './workspaceTypes';

export {
  touchBoardsetRevisionForExport,
  type AssignedImagePayload,
  type CellSelection,
  type PaintBrush,
  type TilePatch,
  type WorkspaceAction,
  type WorkspaceState,
};

const MAX_UNDO_HISTORY = 50;

export const INITIAL_WORKSPACE_STATE: WorkspaceState = {
  doc: null,
  activeBoardId: null,
  activePageIndex: 0,
  selectedCell: null,
  dragMode: 'swap',
  paintBrush: null,
  dirty: false,
  past: [],
  future: [],
};

function commitDoc(
  state: WorkspaceState,
  nextDoc: ObzDocument,
  extra: Partial<WorkspaceState> = {},
): WorkspaceState {
  if (!state.doc || nextDoc === state.doc) {
    return { ...state, ...extra };
  }
  const past = [...state.past, state.doc];
  if (past.length > MAX_UNDO_HISTORY) {
    past.shift();
  }
  return {
    ...state,
    ...extra,
    doc: nextDoc,
    dirty: true,
    past,
    future: [],
  };
}

export function workspaceReducer(
  state: WorkspaceState,
  action: WorkspaceAction,
): WorkspaceState {
  switch (action.type) {
    case 'LOAD_DOCUMENT': {
      const targetBoardId =
        action.activeBoardId && action.doc.boardsById[action.activeBoardId]
          ? action.activeBoardId
          : action.doc.rootBoardId;
      return {
        ...INITIAL_WORKSPACE_STATE,
        doc: action.doc,
        activeBoardId: targetBoardId,
        dragMode: state.dragMode,
        dirty: action.dirty ?? false,
      };
    }

    case 'CLOSE_DOCUMENT':
      return {
        ...INITIAL_WORKSPACE_STATE,
        dragMode: state.dragMode,
      };

    case 'SELECT_BOARD': {
      if (!state.doc || !state.doc.boardsById[action.boardId]) return state;
      return {
        ...state,
        activeBoardId: action.boardId,
        activePageIndex: 0,
        selectedCell: null,
      };
    }

    case 'SELECT_PAGE':
      return { ...state, activePageIndex: Math.max(0, action.pageIndex) };

    case 'SELECT_CELL':
      return { ...state, selectedCell: action.cell };

    case 'SET_DRAG_MODE':
      return { ...state, dragMode: action.mode };

    case 'SET_PAINT_BRUSH':
      return { ...state, paintBrush: action.brush };

    case 'ADD_TILE': {
      if (!state.doc) return state;
      const board = state.doc.boardsById[action.boardId];
      if (!board) return state;
      const { rows, columns, order } = normalizeGridMatrix(board);
      if (action.row < 0 || action.row >= rows || action.col < 0 || action.col >= columns) {
        return state;
      }
      if (order[action.row]?.[action.col] !== null) {
        return {
          ...state,
          selectedCell: { boardId: action.boardId, row: action.row, col: action.col },
        };
      }
      const button = createEmptyButton(action.label ?? '', null);
      const nextOrder = order.map((r, rIdx) =>
        rIdx === action.row ? r.map((c, cIdx) => (cIdx === action.col ? button.id : c)) : r,
      );
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, (b) => ({
        ...b,
        buttons: [...(b.buttons ?? []), button],
        grid: { ...(b.grid ?? {}), rows, columns, order: nextOrder },
      }));
      return commitDoc(state, nextDoc, {
        selectedCell: { boardId: action.boardId, row: action.row, col: action.col },
      });
    }

    case 'UPDATE_TILE': {
      if (!state.doc) return state;
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, (board) => ({
        ...board,
        buttons: (board.buttons ?? []).map((btn) =>
          btn.id === action.buttonId ? applyTilePatch(btn, action.patch) : btn,
        ),
      }));
      return commitDoc(state, nextDoc);
    }

    case 'ASSIGN_TILE_IMAGE': {
      if (!state.doc) return state;
      const nextDoc = assignImageToTile(state.doc, action.boardId, action.buttonId, action.image);
      return commitDoc(state, nextDoc);
    }

    case 'REMOVE_TILE_IMAGE': {
      if (!state.doc) return state;
      const nextDoc = removeImageFromTile(state.doc, action.boardId, action.buttonId);
      return commitDoc(state, nextDoc);
    }

    case 'DELETE_TILE': {
      if (!state.doc) return state;
      const board = state.doc.boardsById[action.boardId];
      if (!board) return state;
      const { rows, columns, order } = normalizeGridMatrix(board);
      const buttonId = order[action.row]?.[action.col] ?? null;
      if (!buttonId) return state;

      const removedButton = (board.buttons ?? []).find((b) => b.id === buttonId);
      const nextOrder = order.map((r, rIdx) =>
        rIdx === action.row ? r.map((c, cIdx) => (cIdx === action.col ? null : c)) : r,
      );

      let nextDoc = updateBoardInDoc(state.doc, action.boardId, (b) => ({
        ...b,
        buttons: (b.buttons ?? []).filter((btn) => btn.id !== buttonId),
        grid: { ...(b.grid ?? {}), rows, columns, order: nextOrder },
      }));

      if (removedButton?.load_board?.id) {
        nextDoc = pruneUnreferencedChildBoards(nextDoc, [removedButton.load_board.id]);
      }

      const nextActive =
        state.activeBoardId && nextDoc.boardsById[state.activeBoardId]
          ? state.activeBoardId
          : nextDoc.rootBoardId;

      return commitDoc(state, nextDoc, { activeBoardId: nextActive, selectedCell: null });
    }

    case 'REORDER_TILE': {
      if (!state.doc || action.sourceBoardId !== action.targetBoardId) return state;
      const board = state.doc.boardsById[action.sourceBoardId];
      if (!board) return state;
      const result = reorderGrid(board, action.from, action.to, state.dragMode);
      if (!result.didChange) return state;

      const nextDoc = updateBoardInDoc(state.doc, action.sourceBoardId, () => result.board);
      const isSelectedSource =
        state.selectedCell?.boardId === action.sourceBoardId &&
        state.selectedCell.row === action.from.row &&
        state.selectedCell.col === action.from.col;

      return commitDoc(state, nextDoc, {
        selectedCell: isSelectedSource
          ? { boardId: action.targetBoardId, row: action.to.row, col: action.to.col }
          : state.selectedCell,
      });
    }

    case 'MOVE_TILE_TO_BOARD': {
      if (!state.doc) return state;
      const result = moveTileToBoardInDoc(
        state.doc,
        action.sourceBoardId,
        action.from,
        action.targetBoardId,
      );
      if (!result.moved) return state;
      return commitDoc(state, result.doc, { selectedCell: null });
    }

    case 'APPLY_BRUSH': {
      if (!state.doc || !state.paintBrush) return state;
      const brush = state.paintBrush;
      const patch: TilePatch =
        brush.kind === 'style'
          ? { styleId: brush.styleId, customColorHex: brush.customColor }
          : { visibility: brush.visibility };
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, (board) => ({
        ...board,
        buttons: (board.buttons ?? []).map((btn) =>
          btn.id === action.buttonId ? applyTilePatch(btn, patch) : btn,
        ),
      }));
      return commitDoc(state, nextDoc);
    }

    case 'UPDATE_BOARD_META': {
      if (!state.doc) return state;
      const { name, locale, pageRows, autoReturn } = action.patch;
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, (board): ObfBoard => ({
        ...board,
        ...(name !== undefined ? { name } : {}),
        ...(locale !== undefined ? { locale } : {}),
        ...(pageRows !== undefined ? { ext_hermes_page_rows: pageRows } : {}),
        ...(autoReturn !== undefined ? { ext_hermes_auto_return: autoReturn } : {}),
      }));
      return commitDoc(state, nextDoc);
    }

    case 'RESIZE_BOARD': {
      if (!state.doc) return state;
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, (board) =>
        resizeBoardGrid(board, action.rows, action.columns),
      );
      return commitDoc(state, nextDoc, { selectedCell: null, activePageIndex: 0 });
    }

    case 'ADD_PAGE': {
      if (!state.doc) return state;
      const board = state.doc.boardsById[action.boardId];
      if (!board) return state;
      const { board: nextBoard, newPageIndex } = addPageToBoard(board);
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, () => nextBoard);
      return commitDoc(state, nextDoc, { activePageIndex: newPageIndex });
    }

    case 'PRUNE_EMPTY_PAGE': {
      if (!state.doc) return state;
      const nextDoc = updateBoardInDoc(state.doc, action.boardId, pruneTrailingEmptyPage);
      return commitDoc(state, nextDoc, {
        activePageIndex: Math.max(0, state.activePageIndex - 1),
      });
    }

    case 'CREATE_FOLDER_BOARD': {
      if (!state.doc) return state;
      const { doc: nextDoc, folderId } = createFolderBoardInDoc(
        state.doc,
        action.name,
        action.templateBoardId,
        action.linkFrom,
      );
      return commitDoc(state, nextDoc, {
        activeBoardId: action.navigateToNew ? folderId : state.activeBoardId,
        activePageIndex: action.navigateToNew ? 0 : state.activePageIndex,
        selectedCell: action.navigateToNew ? null : state.selectedCell,
      });
    }

    case 'CREATE_AUTO_LINKED_FOLDER': {
      if (!state.doc) return state;
      const res = createAutoLinkedFolderInDoc(
        state.doc,
        action.name,
        state.activeBoardId,
        action.preferredCell,
        undefined,
        state.activePageIndex,
      );
      return commitDoc(state, res.doc, {
        activeBoardId: action.navigateToNew ? res.folderId : state.activeBoardId,
        activePageIndex: action.navigateToNew
          ? 0
          : res.linkedPageIndex !== null
            ? res.linkedPageIndex
            : state.activePageIndex,
        selectedCell: action.navigateToNew
          ? null
          : res.linkedBoardId && res.linkedCell
            ? { boardId: res.linkedBoardId, row: res.linkedCell.row, col: res.linkedCell.col }
            : state.selectedCell,
      });
    }

    case 'PLACE_FOLDER_TILE_ON_BOARD': {
      if (!state.doc) return state;
      const res = placeFolderTileOnBoardInDoc(
        state.doc,
        action.folderBoardId,
        state.activeBoardId,
        undefined,
        state.activePageIndex,
      );
      if (!res.placed || !res.targetBoardId || !res.destination) return state;
      return commitDoc(state, res.doc, {
        activeBoardId: res.targetBoardId,
        activePageIndex: res.destinationPageIndex ?? 0,
        selectedCell: {
          boardId: res.targetBoardId,
          row: res.destination.row,
          col: res.destination.col,
        },
      });
    }

    case 'PASTE_TILE_AT_CELL': {
      if (!state.doc) return state;
      const res = pasteTileAtCellInDoc(
        state.doc,
        action.boardId,
        action.row,
        action.col,
        action.clipboard,
      );
      if (!res.pasted) return state;
      return commitDoc(state, res.doc, {
        selectedCell: { boardId: action.boardId, row: action.row, col: action.col },
      });
    }

    case 'DELETE_FOLDER_BOARD': {
      if (!state.doc) return state;
      const nextDoc = deleteFolderBoardFromDoc(state.doc, action.boardId);
      if (nextDoc === state.doc) return state;
      const nextActive =
        state.activeBoardId === action.boardId ? nextDoc.rootBoardId : state.activeBoardId;
      return commitDoc(state, nextDoc, {
        activeBoardId: nextActive,
        activePageIndex: 0,
        selectedCell: null,
      });
    }

    case 'RENAME_BOARDSET': {
      if (!state.doc) return state;
      const trimmed = action.title.trim();
      if (!trimmed) return state;
      const nextDoc = updateBoardInDoc(state.doc, state.doc.rootBoardId, (root) => ({
        ...root,
        name: trimmed,
      }));
      return commitDoc(state, nextDoc);
    }

    case 'SYNC_EXPORTED_REVISION': {
      if (!state.doc) return state;
      const nextMeta = action.exportedDoc.manifest.ext_hermes_boardset;
      const nextDoc: ObzDocument =
        nextMeta !== undefined
          ? {
              ...state.doc,
              manifest: {
                ...state.doc.manifest,
                ext_hermes_boardset: nextMeta,
              },
            }
          : state.doc;
      const stillMatchesSource =
        action.sourceDoc === undefined || state.doc === action.sourceDoc;
      return {
        ...state,
        doc: nextDoc,
        dirty: stillMatchesSource ? false : state.dirty,
      };
    }

    case 'MARK_CLEAN':
      return { ...state, dirty: false };

    case 'UNDO':
    case 'REDO': {
      const isUndo = action.type === 'UNDO';
      const stack = isUndo ? state.past : state.future;
      if (!state.doc || stack.length === 0) return state;
      const target = isUndo ? stack[stack.length - 1]! : stack[0]!;
      const nextPast = isUndo
        ? state.past.slice(0, -1)
        : [...state.past, state.doc].slice(-MAX_UNDO_HISTORY);
      const nextFuture = isUndo
        ? [state.doc, ...state.future].slice(0, MAX_UNDO_HISTORY)
        : state.future.slice(1);
      const activeBoardId =
        state.activeBoardId && target.boardsById[state.activeBoardId]
          ? state.activeBoardId
          : target.rootBoardId;
      return {
        ...state,
        doc: target,
        activeBoardId,
        selectedCell: null,
        dirty: true,
        past: nextPast,
        future: nextFuture,
      };
    }

    default:
      return state;
  }
}
