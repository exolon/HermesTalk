import { useState, type ReactNode } from 'react';
import { useDroppable } from '@dnd-kit/core';
import {
  ClipboardList,
  Cloud,
  CloudOff,
  FolderOpen,
  FolderPlus,
  Home,
  Info,
  LayoutGrid,
  LogOut,
  Plus,
} from 'lucide-react';
import type { ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import { APP_VERSION, PLAY_STORE_URL, SITE_URL } from '../links';
import type { FolderTreeResult } from '../state/folderTree';
import { collectProtectedBoardIds } from '../state/gridOps';
import { FolderTree, type SidebarBoardDropData } from './FolderTree';

export type { SidebarBoardDropData };

interface SidebarProps {
  doc: ObzDocument;
  folderTree: FolderTreeResult;
  activeBoardId: string;
  collapsedFolderIds: Set<string>;
  externalRenameBoardId: string | null;
  strings: UiStrings;
  onSelectBoard: (boardId: string) => void;
  onToggleCollapseFolder: (boardId: string) => void;
  onExpandFolder: (boardId: string) => void;
  onCreateFolder: (name: string) => void;
  onPlaceFolderTile: (folderBoardId: string) => void;
  onRenameBoard: (boardId: string, name: string) => void;
  onClearExternalRename: () => void;
  onRequestDeleteFolder: (boardId: string) => void;
  onFolderContextMenu: (event: React.MouseEvent, folderId: string, isUnlinked: boolean) => void;
  onOpenFileClick: () => void;
  onNewBoardClick: () => void;
  onCloseBoardClick: () => void;
  onOpenFileInfo: () => void;
  hasConversionReport?: boolean;
  onOpenConversionReport?: () => void;
  driveEnabled?: boolean;
  driveBusy?: boolean;
  canDisconnectDrive?: boolean;
  onOpenDriveClick?: () => void;
  onDisconnectDriveClick?: () => void;
}

function DroppablePinnedRow({
  boardId,
  isActive,
  children,
}: {
  boardId: string;
  isActive: boolean;
  children: ReactNode;
}) {
  const dropData: SidebarBoardDropData = { kind: 'sidebar-board', boardId };
  const { setNodeRef, isOver } = useDroppable({
    id: `sidebar::${boardId}`,
    data: dropData,
  });

  return (
    <li
      ref={setNodeRef}
      className={[
        'sidebar-row',
        isActive ? 'is-active' : '',
        isOver ? 'is-drop-target' : '',
      ]
        .filter(Boolean)
        .join(' ')}
    >
      {children}
    </li>
  );
}

export function Sidebar({
  doc,
  folderTree,
  activeBoardId,
  collapsedFolderIds,
  externalRenameBoardId,
  strings,
  onSelectBoard,
  onToggleCollapseFolder,
  onExpandFolder,
  onCreateFolder,
  onPlaceFolderTile,
  onRenameBoard,
  onClearExternalRename,
  onRequestDeleteFolder,
  onFolderContextMenu,
  onOpenFileClick,
  onNewBoardClick,
  onCloseBoardClick,
  onOpenFileInfo,
  hasConversionReport = false,
  onOpenConversionReport,
  driveEnabled = false,
  driveBusy = false,
  canDisconnectDrive = false,
  onOpenDriveClick,
  onDisconnectDriveClick,
}: SidebarProps) {
  const [localRenamingId, setLocalRenamingId] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState<{ boardId: string; value: string } | null>(null);

  const activeRenamingId = localRenamingId ?? externalRenameBoardId;

  const rootBoard = doc.boardsById[doc.rootBoardId];
  const pinnedCoreId = rootBoard?.ext_hermes_pinned_core_board_id ?? null;
  const pinnedCoreBoard = pinnedCoreId ? doc.boardsById[pinnedCoreId] : null;
  const protectedIds = collectProtectedBoardIds(doc);

  const startRename = (boardId: string, currentName: string) => {
    setLocalRenamingId(boardId);
    setRenameDraft({ boardId, value: currentName });
  };

  const stopRename = () => {
    setLocalRenamingId(null);
    setRenameDraft(null);
    onClearExternalRename();
  };

  const commitRename = (boardId: string, fallbackName: string) => {
    const rawValue = renameDraft?.boardId === boardId ? renameDraft.value : fallbackName;
    const trimmed = rawValue.trim();
    if (trimmed && trimmed !== fallbackName) {
      onRenameBoard(boardId, trimmed);
    }
    stopRename();
  };

  return (
    <aside className="sidebar" aria-label={strings.sidebarNavLabel}>
      <div className="sidebar-scroll">
        <div className="sidebar-actions">
          <button type="button" className="btn btn-sm" onClick={onOpenFileClick}>
            <FolderOpen size={13} aria-hidden="true" />
            <span>{strings.openShortBtn}</span>
          </button>
          <button type="button" className="btn btn-sm" onClick={onNewBoardClick}>
            <Plus size={13} aria-hidden="true" />
            <span>{strings.newShortBtn}</span>
          </button>
        </div>

        {driveEnabled && onOpenDriveClick && (
          <div style={{ marginBottom: 10 }}>
            <button
              type="button"
              className="btn btn-sm"
              style={{ width: '100%' }}
              disabled={driveBusy}
              onClick={onOpenDriveClick}
            >
              <Cloud size={13} aria-hidden="true" />
              <span>{strings.driveOpenBtn}</span>
            </button>
          </div>
        )}

        <nav aria-label={strings.sidebarNavLabel}>
          <ul className="sidebar-list">
            {rootBoard && (
              <DroppablePinnedRow boardId={rootBoard.id} isActive={activeBoardId === rootBoard.id}>
                <button
                  type="button"
                  className="sidebar-item-btn"
                  aria-current={activeBoardId === rootBoard.id ? 'page' : undefined}
                  onClick={() => onSelectBoard(rootBoard.id)}
                >
                  <Home size={14} aria-hidden="true" />
                  <span className="sidebar-item-label">{strings.homeBoardLabel}</span>
                  <span className="sidebar-count">{rootBoard.buttons?.length ?? 0}</span>
                </button>
              </DroppablePinnedRow>
            )}

            {pinnedCoreBoard && (
              <DroppablePinnedRow
                boardId={pinnedCoreBoard.id}
                isActive={activeBoardId === pinnedCoreBoard.id}
              >
                <button
                  type="button"
                  className="sidebar-item-btn"
                  aria-current={activeBoardId === pinnedCoreBoard.id ? 'page' : undefined}
                  onClick={() => onSelectBoard(pinnedCoreBoard.id)}
                >
                  <LayoutGrid size={14} aria-hidden="true" />
                  <span className="sidebar-item-label">{strings.coreWordsLabel}</span>
                  <span className="sidebar-count">{pinnedCoreBoard.buttons?.length ?? 0}</span>
                </button>
              </DroppablePinnedRow>
            )}
          </ul>

          <div className="sidebar-section-head" style={{ marginTop: 14 }}>
            <span>{strings.foldersHeading}</span>
            <button
              type="button"
              className="sidebar-mini-btn"
              title={strings.newFolderBtn}
              aria-label={strings.newFolderBtn}
              onClick={() => onCreateFolder(strings.newFolderDefaultName)}
            >
              <FolderPlus size={14} aria-hidden="true" />
            </button>
          </div>

          <FolderTree
            doc={doc}
            tree={folderTree}
            activeBoardId={activeBoardId}
            collapsedIds={collapsedFolderIds}
            protectedIds={protectedIds}
            activeRenamingId={activeRenamingId}
            renameDraft={renameDraft}
            strings={strings}
            onSelectBoard={onSelectBoard}
            onToggleCollapse={onToggleCollapseFolder}
            onExpandFolder={onExpandFolder}
            onPlaceFolderTile={onPlaceFolderTile}
            onStartRename={startRename}
            onChangeRenameDraft={(boardId, value) => setRenameDraft({ boardId, value })}
            onCommitRename={commitRename}
            onCancelRename={stopRename}
            onRequestDeleteFolder={onRequestDeleteFolder}
            onFolderContextMenu={onFolderContextMenu}
          />

          <div style={{ padding: '8px 2px 0', display: 'flex', flexDirection: 'column', gap: 6 }}>
            <button
              type="button"
              className="btn btn-sm"
              style={{ width: '100%' }}
              onClick={() => onCreateFolder(strings.newFolderDefaultName)}
            >
              <Plus size={13} aria-hidden="true" />
              {strings.newFolderBtn}
            </button>
            <button
              type="button"
              className="sidebar-close-btn"
              onClick={onCloseBoardClick}
            >
              <LogOut size={13} aria-hidden="true" />
              <span>{strings.closeBoardBtn}</span>
            </button>
            {driveEnabled && canDisconnectDrive && onDisconnectDriveClick && (
              <button
                type="button"
                className="sidebar-close-btn"
                disabled={driveBusy}
                onClick={onDisconnectDriveClick}
              >
                <CloudOff size={13} aria-hidden="true" />
                <span>{strings.driveDisconnectBtn}</span>
              </button>
            )}
          </div>
        </nav>
      </div>

      <div className="sidebar-footer">
        <div className="sidebar-footer-links">
          <a
            href={SITE_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="sidebar-site-link"
          >
            hermes-talk.gr
          </a>
          <span aria-hidden="true">·</span>
          <a
            href={PLAY_STORE_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="sidebar-site-link"
          >
            {strings.googlePlayLabel}
          </a>
        </div>
        <div className="sidebar-footer-right">
          <span className="sidebar-version">{APP_VERSION}</span>
          {hasConversionReport && onOpenConversionReport && (
            <button
              type="button"
              className="sidebar-mini-btn"
              title={strings.conversionReportBtn}
              aria-label={strings.conversionReportBtn}
              onClick={onOpenConversionReport}
            >
              <ClipboardList size={14} aria-hidden="true" />
            </button>
          )}
          <button
            type="button"
            className="sidebar-mini-btn"
            title={strings.fileInfoBtn}
            aria-label={strings.fileInfoBtn}
            onClick={onOpenFileInfo}
          >
            <Info size={14} aria-hidden="true" />
          </button>
        </div>
      </div>
    </aside>
  );
}
