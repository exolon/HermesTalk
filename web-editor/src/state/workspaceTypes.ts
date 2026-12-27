import type { ObfAutoReturn, ObfVisibility, ObzDocument } from '../codec/types';
import type { AssignedImagePayload, TilePatch } from './docOps';
import type { TileClipboardPayload } from './folderAndClipOps';
import type { DragReorderMode, GridCellCoord } from './gridOps';

export interface CellSelection {
  boardId: string;
  row: number;
  col: number;
}

export type PaintBrush =
  | { kind: 'style'; styleId: string | null; customColor?: string }
  | { kind: 'visibility'; visibility: ObfVisibility };

export interface WorkspaceState {
  doc: ObzDocument | null;
  activeBoardId: string | null;
  activePageIndex: number;
  selectedCell: CellSelection | null;
  dragMode: DragReorderMode;
  paintBrush: PaintBrush | null;
  dirty: boolean;
  past: ObzDocument[];
  future: ObzDocument[];
}

export type WorkspaceAction =
  | { type: 'LOAD_DOCUMENT'; doc: ObzDocument; activeBoardId?: string | null; dirty?: boolean }
  | { type: 'CLOSE_DOCUMENT' }
  | { type: 'SELECT_BOARD'; boardId: string }
  | { type: 'SELECT_PAGE'; pageIndex: number }
  | { type: 'SELECT_CELL'; cell: CellSelection | null }
  | { type: 'SET_DRAG_MODE'; mode: DragReorderMode }
  | { type: 'SET_PAINT_BRUSH'; brush: PaintBrush | null }
  | { type: 'ADD_TILE'; boardId: string; row: number; col: number; label?: string }
  | { type: 'UPDATE_TILE'; boardId: string; buttonId: string; patch: TilePatch }
  | {
      type: 'ASSIGN_TILE_IMAGE';
      boardId: string;
      buttonId: string;
      image: AssignedImagePayload;
    }
  | { type: 'REMOVE_TILE_IMAGE'; boardId: string; buttonId: string }
  | { type: 'DELETE_TILE'; boardId: string; row: number; col: number }
  | {
      type: 'REORDER_TILE';
      sourceBoardId: string;
      targetBoardId: string;
      from: GridCellCoord;
      to: GridCellCoord;
    }
  | {
      type: 'MOVE_TILE_TO_BOARD';
      sourceBoardId: string;
      from: GridCellCoord;
      targetBoardId: string;
    }
  | { type: 'APPLY_BRUSH'; boardId: string; buttonId: string }
  | {
      type: 'UPDATE_BOARD_META';
      boardId: string;
      patch: {
        name?: string;
        locale?: string;
        pageRows?: number | null;
        autoReturn?: ObfAutoReturn;
      };
    }
  | { type: 'RESIZE_BOARD'; boardId: string; rows: number; columns: number }
  | { type: 'ADD_PAGE'; boardId: string }
  | { type: 'PRUNE_EMPTY_PAGE'; boardId: string }
  | {
      type: 'CREATE_FOLDER_BOARD';
      name: string;
      templateBoardId?: string;
      linkFrom?: { boardId: string; buttonId: string };
      navigateToNew?: boolean;
    }
  | {
      type: 'CREATE_AUTO_LINKED_FOLDER';
      name: string;
      preferredCell?: { boardId: string; row: number; col: number };
      navigateToNew?: boolean;
    }
  | {
      type: 'PLACE_FOLDER_TILE_ON_BOARD';
      folderBoardId: string;
    }
  | {
      type: 'PASTE_TILE_AT_CELL';
      boardId: string;
      row: number;
      col: number;
      clipboard: TileClipboardPayload;
    }
  | { type: 'DELETE_FOLDER_BOARD'; boardId: string }
  | { type: 'RENAME_BOARDSET'; title: string }
  | { type: 'SYNC_EXPORTED_REVISION'; exportedDoc: ObzDocument; sourceDoc?: ObzDocument }
  | { type: 'MARK_CLEAN' }
  | { type: 'UNDO' }
  | { type: 'REDO' };
