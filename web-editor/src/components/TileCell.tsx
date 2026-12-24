import { useState, type CSSProperties } from 'react';
import { useDraggable, useDroppable } from '@dnd-kit/core';
import { FolderOpen, Image as ImageIcon, Plus, Sparkles, Volume2 } from 'lucide-react';
import { isButtonHidden } from '../codec/hiddenState';
import type { ObfButton, ObfImage } from '../codec/types';
import type { UiStrings } from '../i18n';
import {
  resolveStarterSymbolPreviewUrl,
  resolveVirtualIconKey,
} from '../media/starterSymbols';
import { resolveTileVisualColors } from '../theme/fitzgerald';
import { shouldAllowNativeContextMenu } from './ContextMenu';

export interface CellDragData {
  kind: 'cell';
  boardId: string;
  row: number;
  col: number;
  buttonId: string | null;
}

interface TileCellProps {
  boardId: string;
  row: number;
  col: number;
  button: ObfButton | null;
  imageDef: ObfImage | null;
  imageUrl: string | null;
  folderTargetName: string | null;
  hasSound: boolean;
  isSelected: boolean;
  isFlashing?: boolean;
  isBrushActive: boolean;
  externalEditing: boolean;
  strings: UiStrings;
  onSelect: () => void;
  onAddTile: () => void;
  onInlineRename: (buttonId: string, label: string) => void;
  onFinishExternalEdit: () => void;
  onApplyBrush: (buttonId: string) => void;
  onOpenFolder: (boardId: string) => void;
  onDropImageFile: (buttonId: string, file: File) => void;
  onTileContextMenu: (event: React.MouseEvent, button: ObfButton) => void;
  onEmptyContextMenu: (event: React.MouseEvent) => void;
}

export function makeCellDndId(boardId: string, row: number, col: number): string {
  return `cell::${boardId}::${row}::${col}`;
}

export function TileCell({
  boardId,
  row,
  col,
  button,
  imageDef,
  imageUrl,
  folderTargetName,
  hasSound,
  isSelected,
  isFlashing = false,
  isBrushActive,
  externalEditing,
  strings,
  onSelect,
  onAddTile,
  onInlineRename,
  onFinishExternalEdit,
  onApplyBrush,
  onOpenFolder,
  onDropImageFile,
  onTileContextMenu,
  onEmptyContextMenu,
}: TileCellProps) {
  const [localEditing, setLocalEditing] = useState(false);
  const [inlineDraft, setInlineDraft] = useState<{ buttonId: string; value: string } | null>(null);
  const [fileOver, setFileOver] = useState(false);

  const editingInline = Boolean(button && (localEditing || externalEditing));

  const dndId = makeCellDndId(boardId, row, col);
  const dragData: CellDragData = {
    kind: 'cell',
    boardId,
    row,
    col,
    buttonId: button?.id ?? null,
  };

  const { setNodeRef: setDropRef, isOver } = useDroppable({
    id: dndId,
    data: dragData,
  });

  const {
    attributes,
    listeners,
    setNodeRef: setDragRef,
    isDragging,
  } = useDraggable({
    id: dndId,
    data: dragData,
    disabled: !button || editingInline || isBrushActive,
  });

  if (!button) {
    return (
      <div
        ref={setDropRef}
        className={`tile-slot${isOver ? ' is-over' : ''}`}
        onContextMenu={(e) => {
          if (shouldAllowNativeContextMenu(e.target)) return;
          e.preventDefault();
          onEmptyContextMenu(e);
        }}
      >
        <button
          type="button"
          className="empty-cell-btn"
          aria-label={strings.addTileAria(row, col)}
          onClick={onAddTile}
        >
          <Plus size={18} aria-hidden="true" />
        </button>
      </div>
    );
  }

  const hidden = isButtonHidden(button);
  const textOnly = button.ext_hermes_visibility === 'text_only';
  const colors = resolveTileVisualColors(button);
  const virtualKey = resolveVirtualIconKey(button, imageDef);
  const starterPreviewUrl = !imageUrl ? resolveStarterSymbolPreviewUrl(virtualKey) : null;
  const displayImageUrl = imageUrl || starterPreviewUrl;
  const hasVisualMedia = !textOnly && Boolean(displayImageUrl || virtualKey);
  const isCenteredLabel = !hasVisualMedia;

  const hasSpecialAction = Boolean(
    (button.ext_hermes_tile_action && button.ext_hermes_tile_action !== 'speak_text') ||
      button.ext_hermestalk_launch_package ||
      button.ext_hermes_timer_seconds,
  );
  const folderTargetId = button.load_board?.id ?? null;
  const folderLabel = folderTargetName || button.label?.trim() || folderTargetId || '';

  const tileStyle = {
    '--tile-border-light': colors.lightBorder,
    '--tile-accent-light': colors.lightAccent,
    '--tile-border-dark': colors.darkBorder,
    '--tile-accent-dark': colors.darkAccent,
  } as CSSProperties;

  const handleTileClick = () => {
    if (isBrushActive) {
      onApplyBrush(button.id);
    } else {
      onSelect();
    }
  };

  const startInlineEdit = (event: React.MouseEvent) => {
    event.stopPropagation();
    if (isBrushActive) return;
    setInlineDraft({ buttonId: button.id, value: button.label ?? '' });
    setLocalEditing(true);
  };

  const closeInlineEdit = () => {
    setLocalEditing(false);
    setInlineDraft(null);
    if (externalEditing) onFinishExternalEdit();
  };

  const commitInlineEdit = () => {
    const rawValue =
      inlineDraft?.buttonId === button.id ? inlineDraft.value : (button.label ?? '');
    const trimmed = rawValue.trim();
    closeInlineEdit();
    if (trimmed !== (button.label ?? '')) {
      onInlineRename(button.id, trimmed);
    }
  };

  const handleDragOver = (event: React.DragEvent) => {
    if (Array.from(event.dataTransfer.types).includes('Files')) {
      event.preventDefault();
      event.stopPropagation();
      setFileOver(true);
    }
  };

  const handleDrop = (event: React.DragEvent) => {
    setFileOver(false);
    const imgFile = Array.from(event.dataTransfer.files).find((f) =>
      f.type.startsWith('image/'),
    );
    if (imgFile) {
      event.preventDefault();
      event.stopPropagation();
      onSelect();
      onDropImageFile(button.id, imgFile);
    }
  };

  const inputValue =
    inlineDraft?.buttonId === button.id ? inlineDraft.value : (button.label ?? '');

  return (
    <div
      ref={setDropRef}
      className={`tile-slot${isOver || fileOver ? ' is-over' : ''}`}
      onDragOver={handleDragOver}
      onDragLeave={() => setFileOver(false)}
      onDrop={handleDrop}
      onContextMenu={(e) => {
        if (shouldAllowNativeContextMenu(e.target)) return;
        e.preventDefault();
        onSelect();
        onTileContextMenu(e, button);
      }}
    >
      <div
        ref={setDragRef}
        style={tileStyle}
        className={[
          'aac-tile',
          isSelected ? 'is-selected' : '',
          isFlashing ? 'is-flash' : '',
          hidden ? 'is-hidden-slot' : '',
          textOnly ? 'is-text-only' : '',
          isCenteredLabel ? 'is-centered-label' : '',
          isDragging ? 'is-dragging' : '',
          isBrushActive ? 'is-brush-mode' : '',
        ]
          .filter(Boolean)
          .join(' ')}
        onClick={handleTileClick}
        {...attributes}
        {...listeners}
      >
        {(hasSound || hasSpecialAction) && (
          <div className="tile-badges" aria-hidden="true">
            {hasSound && <Volume2 size={11} />}
            {hasSpecialAction && <Sparkles size={11} />}
          </div>
        )}

        {folderTargetId && (
          <button
            type="button"
            className="tile-folder-tab"
            title={strings.openFolderAria(folderLabel)}
            aria-label={strings.openFolderAria(folderLabel)}
            onPointerDown={(e) => e.stopPropagation()}
            onClick={(e) => {
              e.stopPropagation();
              onOpenFolder(folderTargetId);
            }}
          >
            <FolderOpen size={12} aria-hidden="true" />
          </button>
        )}

        {hasVisualMedia && (
          <div className="tile-media">
            {displayImageUrl ? (
              <img src={displayImageUrl} alt="" />
            ) : virtualKey ? (
              <div className="tile-virtual-badge">
                <ImageIcon size={15} aria-hidden="true" />
                <span>{virtualKey.replace(/^sym_/, '')}</span>
              </div>
            ) : null}
          </div>
        )}

        {editingInline ? (
          <input
            type="text"
            className="tile-inline-input"
            aria-label={strings.fieldLabel}
            value={inputValue}
            autoFocus
            onPointerDown={(e) => e.stopPropagation()}
            onClick={(e) => e.stopPropagation()}
            onChange={(e) => setInlineDraft({ buttonId: button.id, value: e.target.value })}
            onBlur={commitInlineEdit}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                if (e.nativeEvent.isComposing || e.keyCode === 229) return;
                e.preventDefault();
                commitInlineEdit();
              } else if (e.key === 'Escape') {
                closeInlineEdit();
              }
            }}
          />
        ) : (
          <span className="tile-label" onDoubleClick={startInlineEdit}>
            {button.label?.trim() || strings.emptyTilePlaceholder}
          </span>
        )}
      </div>
    </div>
  );
}
