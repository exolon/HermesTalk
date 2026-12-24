import type { CSSProperties } from 'react';
import { Paintbrush, Plus, Trash2, X } from 'lucide-react';
import type { ObfBoard, ObfButton, ObfImage, ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import {
  canPruneTrailingEmptyPage,
  getPageSlice,
  normalizeGridMatrix,
} from '../state/gridOps';
import type { CellSelection, PaintBrush } from '../state/workspaceReducer';
import { TileCell } from './TileCell';

interface GridCanvasProps {
  doc: ObzDocument;
  activeBoard: ObfBoard;
  activePageIndex: number;
  selectedCell: CellSelection | null;
  flashingCell: CellSelection | null;
  inlineEditTarget: { boardId: string; buttonId: string } | null;
  paintBrush: PaintBrush | null;
  blobUrls: Record<string, string>;
  strings: UiStrings;
  onSelectCell: (cell: CellSelection | null) => void;
  onSelectPage: (pageIndex: number) => void;
  onSelectBoard: (boardId: string) => void;
  onAddTile: (boardId: string, row: number, col: number) => void;
  onInlineRename: (boardId: string, buttonId: string, label: string) => void;
  onClearInlineEdit: () => void;
  onApplyBrush: (boardId: string, buttonId: string) => void;
  onClearBrush: () => void;
  onAddPage: (boardId: string) => void;
  onPruneEmptyPage: (boardId: string) => void;
  onDropImageOnTile: (boardId: string, buttonId: string, file: File) => void;
  onTileContextMenu: (
    event: React.MouseEvent,
    boardId: string,
    row: number,
    col: number,
    button: ObfButton,
  ) => void;
  onEmptyCellContextMenu: (
    event: React.MouseEvent,
    boardId: string,
    row: number,
    col: number,
  ) => void;
}

function buildBoardLookups(board: ObfBoard): {
  buttonsById: Map<string, ObfButton>;
  imagesById: Map<string, ObfImage>;
  soundIds: Set<string>;
} {
  const buttonsById = new Map<string, ObfButton>();
  for (const btn of board.buttons ?? []) {
    buttonsById.set(btn.id, btn);
  }
  const imagesById = new Map<string, ObfImage>();
  for (const img of board.images ?? []) {
    imagesById.set(img.id, img);
  }
  const soundIds = new Set<string>((board.sounds ?? []).map((s) => s.id));
  return { buttonsById, imagesById, soundIds };
}

export function GridCanvas({
  doc,
  activeBoard,
  activePageIndex,
  selectedCell,
  flashingCell,
  inlineEditTarget,
  paintBrush,
  blobUrls,
  strings,
  onSelectCell,
  onSelectPage,
  onSelectBoard,
  onAddTile,
  onInlineRename,
  onClearInlineEdit,
  onApplyBrush,
  onClearBrush,
  onAddPage,
  onPruneEmptyPage,
  onDropImageOnTile,
  onTileContextMenu,
  onEmptyCellContextMenu,
}: GridCanvasProps) {
  const pinnedCoreId = activeBoard.ext_hermes_pinned_core_board_id ?? null;
  const pinnedCoreBoard =
    pinnedCoreId && pinnedCoreId !== activeBoard.id ? doc.boardsById[pinnedCoreId] ?? null : null;

  const pageSlice = getPageSlice(activeBoard, activePageIndex);
  const canPrune = canPruneTrailingEmptyPage(activeBoard);
  const mainLookups = buildBoardLookups(activeBoard);
  const coreLookups = pinnedCoreBoard ? buildBoardLookups(pinnedCoreBoard) : null;
  const coreGrid = pinnedCoreBoard ? normalizeGridMatrix(pinnedCoreBoard) : null;

  const mainGridStyle = {
    '--grid-cols': pageSlice.columns,
    '--grid-rows': pageSlice.rows.length,
    gridTemplateColumns: `repeat(${pageSlice.columns}, minmax(0, 1fr))`,
  } as CSSProperties;

  const resolveFolderTargetName = (btn: ObfButton | null): string | null => {
    const targetId = btn?.load_board?.id;
    if (!targetId) return null;
    return doc.boardsById[targetId]?.name?.trim() || btn?.load_board?.name?.trim() || targetId;
  };

  return (
    <main
      id="main-content"
      className="canvas-pane"
      tabIndex={-1}
      onClick={(e) => {
        if (e.target === e.currentTarget) {
          onSelectCell(null);
        }
      }}
    >
      {paintBrush && (
        <div className="brush-banner">
          <Paintbrush size={14} aria-hidden="true" />
          <span>{strings.paintBrushHint}</span>
          <button type="button" className="btn btn-sm" onClick={onClearBrush}>
            <X size={13} aria-hidden="true" />
            {strings.paintBrushClear}
          </button>
        </div>
      )}

      <div
        className="canvas-scroll"
        onClick={(e) => {
          if (e.target === e.currentTarget) {
            onSelectCell(null);
          }
        }}
      >
        <div className="canvas-board-stage">
          {pinnedCoreBoard && coreGrid && coreLookups && (
            <section className="core-rail-shell" aria-label={strings.coreRailHeading}>
              <div className="core-rail-header">
                <span>{strings.coreRailHeading}</span>
                <span>
                  {coreGrid.columns}×{coreGrid.rows}
                </span>
              </div>
              <div
                className="aac-grid aac-grid-core"
                style={
                  {
                    '--grid-cols': coreGrid.columns,
                    '--grid-rows': coreGrid.rows,
                    gridTemplateColumns: `repeat(${coreGrid.columns}, minmax(0, 1fr))`,
                  } as CSSProperties
                }
              >
                {coreGrid.order.map((rowArr, r) =>
                  rowArr.map((btnId, c) => {
                    const button = btnId ? coreLookups.buttonsById.get(btnId) ?? null : null;
                    const imgDef =
                      button?.image_id ? coreLookups.imagesById.get(button.image_id) ?? null : null;
                    const imgUrl = imgDef?.path ? blobUrls[imgDef.path] ?? null : null;
                    const isSel =
                      selectedCell?.boardId === pinnedCoreBoard.id &&
                      selectedCell.row === r &&
                      selectedCell.col === c;
                    const isFlash =
                      flashingCell?.boardId === pinnedCoreBoard.id &&
                      flashingCell.row === r &&
                      flashingCell.col === c;
                    const extEditing = Boolean(
                      button &&
                        inlineEditTarget?.boardId === pinnedCoreBoard.id &&
                        inlineEditTarget.buttonId === button.id,
                    );
                    return (
                      <TileCell
                        key={`${pinnedCoreBoard.id}-${r}-${c}`}
                        boardId={pinnedCoreBoard.id}
                        row={r}
                        col={c}
                        button={button}
                        imageDef={imgDef}
                        imageUrl={imgUrl}
                        folderTargetName={resolveFolderTargetName(button)}
                        hasSound={Boolean(button?.sound_id && coreLookups.soundIds.has(button.sound_id))}
                        isSelected={isSel}
                        isFlashing={isFlash}
                        isBrushActive={paintBrush !== null}
                        externalEditing={extEditing}
                        strings={strings}
                        onSelect={() =>
                          onSelectCell({ boardId: pinnedCoreBoard.id, row: r, col: c })
                        }
                        onAddTile={() => onAddTile(pinnedCoreBoard.id, r, c)}
                        onInlineRename={(id, label) =>
                          onInlineRename(pinnedCoreBoard.id, id, label)
                        }
                        onFinishExternalEdit={onClearInlineEdit}
                        onApplyBrush={(id) => onApplyBrush(pinnedCoreBoard.id, id)}
                        onOpenFolder={onSelectBoard}
                        onDropImageFile={(id, file) =>
                          onDropImageOnTile(pinnedCoreBoard.id, id, file)
                        }
                        onTileContextMenu={(e, btn) =>
                          onTileContextMenu(e, pinnedCoreBoard.id, r, c, btn)
                        }
                        onEmptyContextMenu={(e) =>
                          onEmptyCellContextMenu(e, pinnedCoreBoard.id, r, c)
                        }
                      />
                    );
                  }),
                )}
              </div>
            </section>
          )}

          <section className="fringe-shell" aria-label={activeBoard.name || activeBoard.id}>
            <div className="aac-grid aac-grid-bounded" style={mainGridStyle}>
              {pageSlice.rows.map((rowArr, localRowIdx) => {
                const actualRow = pageSlice.startRow + localRowIdx;
                return rowArr.map((btnId, colIdx) => {
                  const button = btnId ? mainLookups.buttonsById.get(btnId) ?? null : null;
                  const imgDef =
                    button?.image_id ? mainLookups.imagesById.get(button.image_id) ?? null : null;
                  const imgUrl = imgDef?.path ? blobUrls[imgDef.path] ?? null : null;
                  const isSel =
                    selectedCell?.boardId === activeBoard.id &&
                    selectedCell.row === actualRow &&
                    selectedCell.col === colIdx;
                  const isFlash =
                    flashingCell?.boardId === activeBoard.id &&
                    flashingCell.row === actualRow &&
                    flashingCell.col === colIdx;
                  const extEditing = Boolean(
                    button &&
                      inlineEditTarget?.boardId === activeBoard.id &&
                      inlineEditTarget.buttonId === button.id,
                  );
                  return (
                    <TileCell
                      key={`${activeBoard.id}-${actualRow}-${colIdx}`}
                      boardId={activeBoard.id}
                      row={actualRow}
                      col={colIdx}
                      button={button}
                      imageDef={imgDef}
                      imageUrl={imgUrl}
                      folderTargetName={resolveFolderTargetName(button)}
                      hasSound={Boolean(button?.sound_id && mainLookups.soundIds.has(button.sound_id))}
                      isSelected={isSel}
                      isFlashing={isFlash}
                      isBrushActive={paintBrush !== null}
                      externalEditing={extEditing}
                      strings={strings}
                      onSelect={() =>
                        onSelectCell({
                          boardId: activeBoard.id,
                          row: actualRow,
                          col: colIdx,
                        })
                      }
                      onAddTile={() => onAddTile(activeBoard.id, actualRow, colIdx)}
                      onInlineRename={(id, label) => onInlineRename(activeBoard.id, id, label)}
                      onFinishExternalEdit={onClearInlineEdit}
                      onApplyBrush={(id) => onApplyBrush(activeBoard.id, id)}
                      onOpenFolder={onSelectBoard}
                      onDropImageFile={(id, file) => onDropImageOnTile(activeBoard.id, id, file)}
                      onTileContextMenu={(e, btn) =>
                        onTileContextMenu(e, activeBoard.id, actualRow, colIdx, btn)
                      }
                      onEmptyContextMenu={(e) =>
                        onEmptyCellContextMenu(e, activeBoard.id, actualRow, colIdx)
                      }
                    />
                  );
                });
              })}
            </div>

            <div className="page-bar">
              {Array.from({ length: pageSlice.pageCount }, (_, idx) => (
                <button
                  key={idx}
                  type="button"
                  className="page-pill"
                  aria-current={idx === pageSlice.pageIndex ? 'page' : undefined}
                  onClick={() => onSelectPage(idx)}
                >
                  {strings.pageLabel(idx + 1)}
                </button>
              ))}
              <button
                type="button"
                className="btn btn-sm"
                onClick={() => onAddPage(activeBoard.id)}
              >
                <Plus size={13} aria-hidden="true" />
                {strings.addPageBtn}
              </button>
              {canPrune && (
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => onPruneEmptyPage(activeBoard.id)}
                >
                  <Trash2 size={13} aria-hidden="true" />
                  {strings.removeEmptyPageBtn}
                </button>
              )}
            </div>
          </section>
        </div>
      </div>
    </main>
  );
}
