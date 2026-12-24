import { useEffect, type ReactNode } from 'react';
import { useDroppable } from '@dnd-kit/core';
import {
  ChevronDown,
  ChevronRight,
  Folder,
  Link2,
  Pencil,
  PlusSquare,
  Trash2,
  Unlink,
} from 'lucide-react';
import type { ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import type {
  FolderTreeNode,
  FolderTreeResult,
  UnlinkedFolderItem,
} from '../state/folderTree';
import { shouldAllowNativeContextMenu } from './ContextMenu';

export interface SidebarBoardDropData {
  kind: 'sidebar-board';
  boardId: string;
}

const MAX_VISUAL_TREE_DEPTH = 4;

interface FolderTreeProps {
  doc: ObzDocument;
  tree: FolderTreeResult;
  activeBoardId: string;
  collapsedIds: Set<string>;
  protectedIds: Set<string>;
  activeRenamingId: string | null;
  renameDraft: { boardId: string; value: string } | null;
  strings: UiStrings;
  onSelectBoard: (boardId: string) => void;
  onToggleCollapse: (boardId: string) => void;
  onExpandFolder: (boardId: string) => void;
  onPlaceFolderTile: (folderBoardId: string) => void;
  onStartRename: (boardId: string, name: string) => void;
  onChangeRenameDraft: (boardId: string, value: string) => void;
  onCommitRename: (boardId: string, fallbackName: string) => void;
  onCancelRename: () => void;
  onRequestDeleteFolder: (boardId: string) => void;
  onFolderContextMenu: (event: React.MouseEvent, folderId: string, isUnlinked: boolean) => void;
}

function DroppableTreeRow({
  boardId,
  isActive,
  canAutoExpand,
  onExpandFolder,
  onContextMenu,
  children,
}: {
  boardId: string;
  isActive: boolean;
  canAutoExpand: boolean;
  onExpandFolder: (boardId: string) => void;
  onContextMenu?: (event: React.MouseEvent) => void;
  children: ReactNode;
}) {
  const dropData: SidebarBoardDropData = { kind: 'sidebar-board', boardId };
  const { setNodeRef, isOver } = useDroppable({
    id: `sidebar::${boardId}`,
    data: dropData,
  });

  // Hovering a dragged tile over a collapsed parent for ~400ms auto-expands it
  useEffect(() => {
    if (!isOver || !canAutoExpand) return;
    const timer = window.setTimeout(() => {
      onExpandFolder(boardId);
    }, 400);
    return () => window.clearTimeout(timer);
  }, [isOver, canAutoExpand, boardId, onExpandFolder]);

  return (
    <div
      ref={setNodeRef}
      onContextMenu={onContextMenu}
      className={[
        'sidebar-row',
        isActive ? 'is-active' : '',
        isOver ? 'is-drop-target' : '',
      ]
        .filter(Boolean)
        .join(' ')}
    >
      {children}
    </div>
  );
}

export function FolderTree({
  doc,
  tree,
  activeBoardId,
  collapsedIds,
  protectedIds,
  activeRenamingId,
  renameDraft,
  strings,
  onSelectBoard,
  onToggleCollapse,
  onExpandFolder,
  onPlaceFolderTile,
  onStartRename,
  onChangeRenameDraft,
  onCommitRename,
  onCancelRename,
  onRequestDeleteFolder,
  onFolderContextMenu,
}: FolderTreeProps) {
  const resolveBoardLabel = (boardId: string): string => {
    if (boardId === doc.rootBoardId) return strings.homeBoardLabel;
    const rootCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id;
    if (rootCoreId && boardId === rootCoreId) return strings.coreWordsLabel;
    return doc.boardsById[boardId]?.name?.trim() || boardId;
  };

  const renderInlineRenameInput = (boardId: string, fallbackName: string) => {
    const inputVal = renameDraft?.boardId === boardId ? renameDraft.value : fallbackName;
    return (
      <input
        type="text"
        className="text-input"
        style={{ height: 28, margin: '2px 4px', fontSize: 12.5 }}
        aria-label={strings.renameFolderLabel}
        value={inputVal}
        autoFocus
        onChange={(e) => onChangeRenameDraft(boardId, e.target.value)}
        onBlur={() => onCommitRename(boardId, fallbackName)}
        onKeyDown={(e) => {
          if (e.key === 'Enter') {
            if (e.nativeEvent.isComposing || e.keyCode === 229) return;
            e.preventDefault();
            onCommitRename(boardId, fallbackName);
          } else if (e.key === 'Escape') {
            onCancelRename();
          }
        }}
      />
    );
  };

  const renderTreeNode = (node: FolderTreeNode) => {
    const hasChildren = node.children.length > 0;
    const isCollapsed = hasChildren && collapsedIds.has(node.boardId);
    const isActive = activeBoardId === node.boardId;
    const isProtected = protectedIds.has(node.boardId);
    const isEditing = activeRenamingId === node.boardId;
    const alsoNames = node.alsoLinkedFrom.map(resolveBoardLabel).join(', ');
    const alsoTooltip = alsoNames ? strings.alsoLinkedFromTooltip(alsoNames) : null;
    const capChildrenIndent = node.depth + 1 > MAX_VISUAL_TREE_DEPTH;

    return (
      <li key={node.boardId} className="folder-tree-item">
        <DroppableTreeRow
          boardId={node.boardId}
          isActive={isActive}
          canAutoExpand={isCollapsed}
          onExpandFolder={onExpandFolder}
          onContextMenu={(e) => {
            if (shouldAllowNativeContextMenu(e.target)) return;
            e.preventDefault();
            onFolderContextMenu(e, node.boardId, false);
          }}
        >
          {isEditing ? (
            renderInlineRenameInput(node.boardId, node.name)
          ) : (
            <>
              {hasChildren ? (
                <button
                  type="button"
                  className="tree-chevron-btn"
                  aria-expanded={!isCollapsed}
                  aria-label={
                    isCollapsed
                      ? strings.expandFolderAria(node.name)
                      : strings.collapseFolderAria(node.name)
                  }
                  onClick={() => onToggleCollapse(node.boardId)}
                >
                  {isCollapsed ? (
                    <ChevronRight size={13} aria-hidden="true" />
                  ) : (
                    <ChevronDown size={13} aria-hidden="true" />
                  )}
                </button>
              ) : (
                <span className="tree-chevron-spacer" aria-hidden="true" />
              )}

              <button
                type="button"
                className="sidebar-item-btn tree-item-btn"
                title={alsoTooltip ? `${node.name} — ${alsoTooltip}` : node.name}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => onSelectBoard(node.boardId)}
              >
                <Folder size={14} aria-hidden="true" style={{ flexShrink: 0 }} />
                <span className="sidebar-item-label">{node.name}</span>
                {alsoTooltip && (
                  <span
                    className="sidebar-shared-icon"
                    title={alsoTooltip}
                    aria-label={alsoTooltip}
                  >
                    <Link2 size={11} aria-hidden="true" />
                  </span>
                )}
                <span className="sidebar-count">{node.tileCount}</span>
              </button>

              <div className="sidebar-row-actions">
                <button
                  type="button"
                  className="sidebar-mini-btn"
                  title={strings.renameFolderLabel}
                  aria-label={`${strings.renameFolderLabel} ${node.name}`}
                  onClick={() => onStartRename(node.boardId, node.name)}
                >
                  <Pencil size={12} aria-hidden="true" />
                </button>
                {!isProtected && (
                  <button
                    type="button"
                    className="sidebar-mini-btn danger"
                    title={strings.deleteFolderLabel}
                    aria-label={`${strings.deleteFolderLabel} ${node.name}`}
                    onClick={() => onRequestDeleteFolder(node.boardId)}
                  >
                    <Trash2 size={12} aria-hidden="true" />
                  </button>
                )}
              </div>
            </>
          )}
        </DroppableTreeRow>

        {hasChildren && !isCollapsed && (
          <ul
            className={`folder-tree-children${capChildrenIndent ? ' is-depth-capped' : ''}`}
          >
            {node.children.map(renderTreeNode)}
          </ul>
        )}
      </li>
    );
  };

  const renderUnlinkedItem = (item: UnlinkedFolderItem) => {
    const isActive = activeBoardId === item.boardId;
    const isProtected = protectedIds.has(item.boardId);
    const isEditing = activeRenamingId === item.boardId;

    return (
      <li key={item.boardId} className="folder-tree-item">
        <DroppableTreeRow
          boardId={item.boardId}
          isActive={isActive}
          canAutoExpand={false}
          onExpandFolder={onExpandFolder}
          onContextMenu={(e) => {
            if (shouldAllowNativeContextMenu(e.target)) return;
            e.preventDefault();
            onFolderContextMenu(e, item.boardId, true);
          }}
        >
          {isEditing ? (
            renderInlineRenameInput(item.boardId, item.name)
          ) : (
            <>
              <span className="tree-chevron-spacer" aria-hidden="true" />
              <button
                type="button"
                className="sidebar-item-btn tree-item-btn"
                title={item.name}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => onSelectBoard(item.boardId)}
              >
                <Folder size={14} aria-hidden="true" style={{ flexShrink: 0 }} />
                <span className="sidebar-item-label">{item.name}</span>
                <span
                  className="sidebar-unlinked-icon"
                  title={strings.unlinkedFolderTooltip}
                  aria-label={strings.unlinkedFolderTooltip}
                >
                  <Unlink size={12} aria-hidden="true" />
                </span>
                <span className="sidebar-count">{item.tileCount}</span>
              </button>

              <div className="sidebar-row-actions">
                <button
                  type="button"
                  className="sidebar-mini-btn"
                  title={strings.placeTileOnBoardBtn}
                  aria-label={`${strings.placeTileOnBoardBtn}: ${item.name}`}
                  onClick={() => onPlaceFolderTile(item.boardId)}
                >
                  <PlusSquare size={12} aria-hidden="true" />
                </button>
                <button
                  type="button"
                  className="sidebar-mini-btn"
                  title={strings.renameFolderLabel}
                  aria-label={`${strings.renameFolderLabel} ${item.name}`}
                  onClick={() => onStartRename(item.boardId, item.name)}
                >
                  <Pencil size={12} aria-hidden="true" />
                </button>
                {!isProtected && (
                  <button
                    type="button"
                    className="sidebar-mini-btn danger"
                    title={strings.deleteFolderLabel}
                    aria-label={`${strings.deleteFolderLabel} ${item.name}`}
                    onClick={() => onRequestDeleteFolder(item.boardId)}
                  >
                    <Trash2 size={12} aria-hidden="true" />
                  </button>
                )}
              </div>
            </>
          )}
        </DroppableTreeRow>
      </li>
    );
  };

  if (tree.roots.length === 0 && tree.unlinked.length === 0) {
    return (
      <p className="field-hint" style={{ padding: '4px 8px' }}>
        {strings.noFoldersYet}
      </p>
    );
  }

  return (
    <>
      {tree.roots.length > 0 && (
        <ul className="sidebar-list folder-tree-root">
          {tree.roots.map(renderTreeNode)}
        </ul>
      )}

      {tree.unlinked.length > 0 && (
        <div className="sidebar-unlinked-section">
          <div className="sidebar-unlinked-head">{strings.unlinkedSectionHeading}</div>
          <ul className="sidebar-list">{tree.unlinked.map(renderUnlinkedItem)}</ul>
        </div>
      )}
    </>
  );
}
