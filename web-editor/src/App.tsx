import { lazy, Suspense, useCallback, useEffect, useMemo, useReducer, useRef, useState, type CSSProperties } from 'react';
import {
  DndContext,
  DragOverlay,
  KeyboardSensor,
  PointerSensor,
  pointerWithin,
  useSensor,
  useSensors,
  type DragEndEvent,
  type DragStartEvent,
} from '@dnd-kit/core';
import {
  AlertCircle,
  ClipboardPaste,
  Copy,
  Eye,
  EyeOff,
  FolderInput,
  FolderOpen,
  FolderPlus,
  ImagePlus,
  Info,
  Pencil,
  Plus,
  PlusSquare,
  Trash2,
  X,
} from 'lucide-react';
import { isButtonHidden } from './codec/hiddenState';
import {
  decodeObzOrObf,
  encodeObz,
  encodeSingleObf,
  inspectObzDocument,
} from './codec/obzCodec';
import type { ObfButton, ObzDocument } from './codec/types';
import { ObzSecurityError } from './codec/zipGuard';
import { ConfirmModal, type ConfirmDialogRequest } from './components/ConfirmModal';
import {
  ContextMenu,
  type ContextMenuEntry,
  type ContextMenuState,
} from './components/ContextMenu';
import {
  ConversionReportModal,
  type ConversionJumpTarget,
} from './components/ConversionReportModal';
import { FileInfoModal } from './components/FileInfoModal';
import { GlobalSearchModal } from './components/GlobalSearchModal';
import { GridCanvas } from './components/GridCanvas';
import { ImageCropModal } from './components/ImageCropModal';
import { Inspector } from './components/Inspector';
import { NarrowScreenModal } from './components/NarrowScreenModal';
import { NewBoardModal } from './components/NewBoardModal';
import { PrintModal } from './components/PrintModal';
import { Sidebar, type SidebarBoardDropData } from './components/Sidebar';
import type { CellDragData } from './components/TileCell';
import { TopBar } from './components/TopBar';
import { WelcomeCanvas } from './components/WelcomeCanvas';
import {
  formatConversionReportJson,
  formatConversionReportText,
} from './converters/converterHelpers';
import {
  BOARD_FILE_PICKER_ACCEPT,
  detectBoardFileRoute,
  isAcceptedBoardFileName,
  type ConversionReport,
} from './converters/formatRouter';
import { detectInitialLocale, getUiStrings, type UiLocale } from './i18n';
import type { DriveFileLink } from './drive/driveTypes';
import { useDriveSync } from './drive/useDriveSync';
import { useBlobUrls } from './media/blobUrls';
import { extractImageFileFromClipboard, type EncodedTilePhoto } from './media/imagePipeline';
import type { TileSearchResult } from './state/boardSearch';
import { findFirstOpenSlot } from './state/docOps';
import {
  copyTileFromBoard,
  resolveFolderPlacementBoardId,
  type TileClipboardPayload,
} from './state/folderAndClipOps';
import {
  buildFolderTree,
  flattenBoardsForMoveMenu,
  getAncestorIds,
} from './state/folderTree';
import {
  countClippedOccupiedCells,
  createNewBoardset,
  findFirstOpenSlotPreferringPage,
  findReferencingTileCount,
  normalizeGridMatrix,
  type NewBoardsetOptions,
} from './state/gridOps';
import {
  INITIAL_WORKSPACE_STATE,
  touchBoardsetRevisionForExport,
  workspaceReducer,
} from './state/workspaceReducer';
import {
  clearDraft,
  loadDraft,
  saveDraft,
  type DraftSummary,
} from './storage/draftStore';
import { useLocalSnapshots } from './storage/useLocalSnapshots';
import {
  applyColorSchemeToMeta,
  readStoredColorScheme,
  toggleColorScheme,
  type StoredColorScheme,
} from './theme/colorScheme';
import { resolveTileVisualColors } from './theme/fitzgerald';

const NARROW_DISMISSED_KEY = 'hermestalk_narrow_dismissed';
const NARROW_MEDIA_QUERY = '(max-width: 820px)';

const LazyDriveConflictModal = lazy(() =>
  import('./components/DriveConflictModal').then((m) => ({ default: m.DriveConflictModal })),
);

const LazyVersionHistoryModal = lazy(() =>
  import('./components/VersionHistoryModal').then((m) => ({ default: m.VersionHistoryModal })),
);

function ensureHashRoute(): string {
  if (typeof window === 'undefined') return '#/';
  if (!window.location.hash || !window.location.hash.startsWith('#/')) {
    window.history.replaceState(null, '', '#/');
    return '#/';
  }
  return window.location.hash;
}

function isNarrowDismissed(): boolean {
  try {
    return window.sessionStorage.getItem(NARROW_DISMISSED_KEY) === '1';
  } catch {
    return false;
  }
}

function shouldShowNarrowPrompt(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return false;
  return window.matchMedia(NARROW_MEDIA_QUERY).matches && !isNarrowDismissed();
}

function triggerBlobDownload(bytes: Uint8Array, mimeType: string, fileName: string): void {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const blob = new Blob([copy], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function makeExportFileName(rawName: string, ext: '.obz' | '.obf'): string {
  const cleaned =
    rawName
      .replace(/\.(obz|obf|zip)$/i, '')
      .trim()
      .replace(/\s+/g, '-') || 'hermestalk-board';
  return `${cleaned}${ext}`;
}

export function App() {
  const [locale, setLocale] = useState<UiLocale>(detectInitialLocale);
  const [storedScheme, setStoredScheme] = useState<StoredColorScheme>(readStoredColorScheme);
  const [state, dispatch] = useReducer(workspaceReducer, INITIAL_WORKSPACE_STATE);
  const [draftChecked, setDraftChecked] = useState(false);
  const [draftSummary, setDraftSummary] = useState<DraftSummary | null>(null);
  const [lastSavedDoc, setLastSavedDoc] = useState<typeof state.doc>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [noticeMessage, setNoticeMessage] = useState<string | null>(null);
  const [liveStatus, setLiveStatus] = useState('');
  const [windowFileDrag, setWindowFileDrag] = useState(false);
  const [draggingButton, setDraggingButton] = useState<ObfButton | null>(null);
  const [narrowModalOpen, setNarrowModalOpen] = useState<boolean>(shouldShowNarrowPrompt);

  // Context menu, tile clipboard & external inline-rename triggers
  const [contextMenu, setContextMenu] = useState<ContextMenuState | null>(null);
  const [tileClipboard, setTileClipboard] = useState<TileClipboardPayload | null>(null);
  const [inlineEditTarget, setInlineEditTarget] = useState<{
    boardId: string;
    buttonId: string;
  } | null>(null);
  const [sidebarRenameBoardId, setSidebarRenameBoardId] = useState<string | null>(null);
  const [collapsedFolderIds, setCollapsedFolderIds] = useState<Set<string>>(() => new Set());

  // Modals
  const [newBoardOpen, setNewBoardOpen] = useState(false);
  const [fileInfoOpen, setFileInfoOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [printOpen, setPrintOpen] = useState(false);
  const [conversionReport, setConversionReport] = useState<ConversionReport | null>(null);
  const [conversionReportOpen, setConversionReportOpen] = useState(false);
  const [conversionBannerDismissed, setConversionBannerDismissed] = useState(false);
  const [flashingCell, setFlashingCell] = useState<{
    boardId: string;
    row: number;
    col: number;
  } | null>(null);
  const [confirmRequest, setConfirmRequest] = useState<ConfirmDialogRequest | null>(null);
  const [cropRequest, setCropRequest] = useState<{
    boardId: string;
    buttonId: string;
    file: Blob;
  } | null>(null);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const ctxImgInputRef = useRef<HTMLInputElement | null>(null);
  const ctxImgTargetRef = useRef<{ boardId: string; buttonId: string } | null>(null);
  const searchReturnFocusRef = useRef<HTMLElement | null>(null);

  const strings = useMemo(() => getUiStrings(locale), [locale]);
  const blobUrls = useBlobUrls(state.doc?.binaryEntries);

  const clearConversionUi = useCallback(() => {
    setConversionReport(null);
    setConversionReportOpen(false);
    setConversionBannerDismissed(false);
  }, []);

  const snapshotHooksRef = useRef({
    onBeforeReplaceDirty: () => {},
    onBeforeDriveReload: () => {},
    onBeforeDriveRevisionRestore: async () => {},
    onDocumentOpened: (_openedDoc: ObzDocument, _openedLink: DriveFileLink | null) => {},
  });

  const onDriveBeforeReplaceDirty = useCallback(
    () => snapshotHooksRef.current.onBeforeReplaceDirty(),
    [],
  );
  const onDriveBeforeDriveReload = useCallback(
    () => snapshotHooksRef.current.onBeforeDriveReload(),
    [],
  );
  const onDriveBeforeDriveRevisionRestore = useCallback(
    () => snapshotHooksRef.current.onBeforeDriveRevisionRestore(),
    [],
  );
  const onDriveDocumentOpened = useCallback(
    (openedDoc: ObzDocument, openedLink: DriveFileLink | null) => {
      snapshotHooksRef.current.onDocumentOpened(openedDoc, openedLink);
    },
    [],
  );

  const drive = useDriveSync({
    state,
    locale,
    strings,
    dispatch,
    setNoticeMessage,
    setErrorMessage,
    setLiveStatus,
    setConfirmRequest,
    onBeforeDocumentLoad: clearConversionUi,
    onBeforeReplaceDirty: onDriveBeforeReplaceDirty,
    onBeforeDriveReload: onDriveBeforeDriveReload,
    onBeforeDriveRevisionRestore: onDriveBeforeDriveRevisionRestore,
    onDocumentOpened: onDriveDocumentOpened,
  });
  const setDriveLink = drive.setDriveLink;
  const clearDriveLink = drive.clearDriveLink;

  const localSnapshots = useLocalSnapshots({
    doc: state.doc,
    activeBoardId: state.activeBoardId,
    dirty: state.dirty,
    driveLink: drive.driveLink,
    strings,
    dispatch,
    setNoticeMessage,
    setErrorMessage,
    setLiveStatus,
    setConfirmRequest,
  });
  const ensureOnOpenSnapshotIfEmpty = localSnapshots.ensureOnOpenSnapshotIfEmpty;
  const captureCurrentSnapshot = localSnapshots.captureCurrentSnapshot;
  const captureCurrentSnapshotAsync = localSnapshots.captureCurrentSnapshotAsync;
  const captureSnapshot = localSnapshots.captureSnapshot;

  useEffect(() => {
    snapshotHooksRef.current = {
      onBeforeReplaceDirty: () => captureCurrentSnapshot('pre-replace'),
      onBeforeDriveReload: () => captureCurrentSnapshot('pre-drive-reload'),
      onBeforeDriveRevisionRestore: () => captureCurrentSnapshotAsync('pre-restore'),
      onDocumentOpened: (openedDoc, openedLink) =>
        captureSnapshot(openedDoc, openedDoc.rootBoardId, 'on-open', openedLink),
    };
  }, [captureCurrentSnapshot, captureCurrentSnapshotAsync, captureSnapshot]);

  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
    useSensor(KeyboardSensor),
  );

  // Reactive < 820px listener (works live on resize & DevTools emulation)
  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return;
    const mql = window.matchMedia(NARROW_MEDIA_QUERY);
    const onChange = (event: MediaQueryListEvent) => {
      if (event.matches) {
        if (!isNarrowDismissed()) setNarrowModalOpen(true);
      } else {
        setNarrowModalOpen(false);
      }
    };
    mql.addEventListener('change', onChange);
    return () => mql.removeEventListener('change', onChange);
  }, []);

  // Language persistence & <html lang>
  useEffect(() => {
    document.documentElement.lang = locale;
    try {
      window.localStorage.setItem('hermestalk_editor_locale', locale);
    } catch {
      // Ignore storage restriction
    }
  }, [locale]);

  // Color scheme sync across tabs
  useEffect(() => {
    applyColorSchemeToMeta(storedScheme);
    const onStorage = (event: StorageEvent) => {
      if (event.key === 'hermestalk_color_scheme') {
        const next = readStoredColorScheme();
        setStoredScheme(next);
        applyColorSchemeToMeta(next);
      }
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, [storedScheme]);

  // Hash routing normalization
  useEffect(() => {
    ensureHashRoute();
    const onHash = () => ensureHashRoute();
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  // Auto-restore active draft directly into the 3-pane workbench on load / F5
  useEffect(() => {
    let active = true;
    loadDraft()
      .then((stored) => {
        if (!active) return;
        if (stored && stored.doc) {
          const root = stored.doc.boardsById[stored.doc.rootBoardId];
          setDraftSummary({
            title: root?.name?.trim() || stored.doc.sourceFileName,
            fileName: stored.doc.sourceFileName,
            boardCount: Object.keys(stored.doc.boardsById).length,
            savedAt: stored.savedAt,
          });
          setLastSavedDoc(stored.doc);
          setDriveLink(stored.driveLink ?? null);
          dispatch({
            type: 'LOAD_DOCUMENT',
            doc: stored.doc,
            activeBoardId: stored.activeBoardId,
            dirty: stored.dirty,
          });
          ensureOnOpenSnapshotIfEmpty(
            stored.doc,
            stored.activeBoardId,
            stored.driveLink ?? null,
          );
          window.location.hash = '#/edit';
        }
        setDraftChecked(true);
      })
      .catch(() => {
        if (active) setDraftChecked(true);
      });
    return () => {
      active = false;
    };
  }, [setDriveLink, ensureOnOpenSnapshotIfEmpty]);

  // Debounced IndexedDB autosave (~800ms)
  useEffect(() => {
    if (!state.doc) return;
    const docSnapshot = state.doc;
    const boardIdSnapshot = state.activeBoardId;
    const dirtySnapshot = state.dirty;
    const driveLinkSnapshot = drive.driveLink;

    const timer = window.setTimeout(() => {
      saveDraft(docSnapshot, boardIdSnapshot, dirtySnapshot, undefined, driveLinkSnapshot)
        .then((savedAt) => {
          setLastSavedDoc(docSnapshot);
          const root = docSnapshot.boardsById[docSnapshot.rootBoardId];
          setDraftSummary({
            title: root?.name?.trim() || docSnapshot.sourceFileName,
            fileName: docSnapshot.sourceFileName,
            boardCount: Object.keys(docSnapshot.boardsById).length,
            savedAt,
          });
        })
        .catch(() => {
          // Ignore storage write failure
        });
    }, 800);

    return () => window.clearTimeout(timer);
  }, [state.doc, state.activeBoardId, state.dirty, drive.driveLink]);

  // Auto-dismiss quiet info toast after 7 seconds
  useEffect(() => {
    if (!noticeMessage) return;
    const timer = window.setTimeout(() => setNoticeMessage(null), 7000);
    return () => window.clearTimeout(timer);
  }, [noticeMessage]);

  // Clear tile focus-flash highlight after animation completes
  useEffect(() => {
    if (!flashingCell) return;
    const timer = window.setTimeout(() => setFlashingCell(null), 1500);
    return () => window.clearTimeout(timer);
  }, [flashingCell]);

  const folderTree = useMemo(
    () => (state.doc ? buildFolderTree(state.doc, locale) : null),
    [state.doc, locale],
  );

  const expandFolderId = useCallback((boardId: string) => {
    setCollapsedFolderIds((prev) => {
      if (!prev.has(boardId)) return prev;
      const next = new Set(prev);
      next.delete(boardId);
      return next;
    });
  }, []);

  const toggleCollapseFolderId = useCallback((boardId: string) => {
    setCollapsedFolderIds((prev) => {
      const next = new Set(prev);
      if (next.has(boardId)) {
        next.delete(boardId);
      } else {
        next.add(boardId);
      }
      return next;
    });
  }, []);

  const expandAncestorsForBoard = useCallback(
    (boardId: string, includeSelf: boolean = false) => {
      if (!folderTree) return;
      const ancestors = getAncestorIds(folderTree, boardId);
      if (includeSelf) ancestors.push(boardId);
      if (ancestors.length === 0) return;
      setCollapsedFolderIds((prev) => {
        if (!ancestors.some((id) => prev.has(id))) return prev;
        const next = new Set(prev);
        for (const id of ancestors) next.delete(id);
        return next;
      });
    },
    [folderTree],
  );

  const handleSelectBoard = useCallback(
    (boardId: string) => {
      expandAncestorsForBoard(boardId);
      dispatch({ type: 'SELECT_BOARD', boardId });
    },
    [expandAncestorsForBoard],
  );

  const handleOpenSearch = useCallback(() => {
    if (!state.doc) return;
    const active = document.activeElement;
    searchReturnFocusRef.current = active instanceof HTMLElement ? active : null;
    setSearchOpen(true);
  }, [state.doc]);

  const handleCloseSearch = useCallback(() => {
    setSearchOpen(false);
    const prev = searchReturnFocusRef.current;
    searchReturnFocusRef.current = null;
    if (prev && prev.isConnected) {
      window.requestAnimationFrame(() => prev.focus());
    }
  }, []);

  const handleSelectSearchResult = useCallback(
    (result: TileSearchResult) => {
      if (!state.doc) return;
      setSearchOpen(false);
      searchReturnFocusRef.current = null;

      const rootPinnedCoreId =
        state.doc.boardsById[state.doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
      const isPinnedCoreResult = result.boardId === rootPinnedCoreId;

      if (isPinnedCoreResult) {
        const activePinned = state.activeBoardId
          ? state.doc.boardsById[state.activeBoardId]?.ext_hermes_pinned_core_board_id ?? null
          : null;
        if (activePinned !== rootPinnedCoreId) {
          dispatch({ type: 'SELECT_BOARD', boardId: state.doc.rootBoardId });
        }
      } else {
        expandAncestorsForBoard(result.boardId);
        dispatch({ type: 'SELECT_BOARD', boardId: result.boardId });
        dispatch({ type: 'SELECT_PAGE', pageIndex: result.pageIndex });
      }
      dispatch({
        type: 'SELECT_CELL',
        cell: { boardId: result.boardId, row: result.row, col: result.col },
      });
      setFlashingCell({ boardId: result.boardId, row: result.row, col: result.col });
    },
    [state.doc, state.activeBoardId, expandAncestorsForBoard],
  );

  const activeBoard =
    state.doc && state.activeBoardId
      ? state.doc.boardsById[state.activeBoardId] ?? state.doc.boardsById[state.doc.rootBoardId] ?? null
      : null;

  const selectedBoard =
    state.doc && state.selectedCell
      ? state.doc.boardsById[state.selectedCell.boardId] ?? null
      : null;

  const selectedButton = useMemo(() => {
    if (!selectedBoard || !state.selectedCell) return null;
    const { order } = normalizeGridMatrix(selectedBoard);
    const btnId = order[state.selectedCell.row]?.[state.selectedCell.col] ?? null;
    if (!btnId) return null;
    return (selectedBoard.buttons ?? []).find((b) => b.id === btnId) ?? null;
  }, [selectedBoard, state.selectedCell]);

  // Export actions
  const handleExportObz = useCallback(() => {
    if (!state.doc) return;
    const exportDoc = state.dirty ? touchBoardsetRevisionForExport(state.doc) : state.doc;
    const bytes = encodeObz(exportDoc);
    const rootName = exportDoc.boardsById[exportDoc.rootBoardId]?.name || exportDoc.sourceFileName;
    const fileName = makeExportFileName(rootName, '.obz');
    triggerBlobDownload(bytes, 'application/zip', fileName);
    dispatch({
      type: 'SYNC_EXPORTED_REVISION',
      exportedDoc: exportDoc,
      sourceDoc: state.doc,
    });
    setLiveStatus(strings.statusExported(fileName));
  }, [state.doc, state.dirty, strings]);

  const handleExportObf = useCallback(() => {
    if (!activeBoard) return;
    const bytes = encodeSingleObf(activeBoard);
    const fileName = makeExportFileName(activeBoard.name || activeBoard.id, '.obf');
    triggerBlobDownload(bytes, 'application/json', fileName);
    setLiveStatus(strings.statusExported(fileName));
  }, [activeBoard, strings]);

  const runWithDirtyGuard = useCallback(
    (proceed: () => void) => {
      if (!state.doc || !state.dirty) {
        proceed();
        return;
      }
      setConfirmRequest({
        title: strings.confirmDiscardTitle,
        body: strings.confirmDiscardBody,
        confirmLabel: strings.confirmDiscardAction,
        cancelLabel: strings.cancelBtn,
        secondaryLabel: strings.confirmExportFirst,
        danger: true,
        onSecondary: () => handleExportObz(),
        onConfirm: proceed,
      });
    },
    [state.doc, state.dirty, strings, handleExportObz],
  );

  const handleCloseBoard = useCallback(() => {
    const performClose = () => {
      if (state.doc && state.dirty) {
        localSnapshots.captureCurrentSnapshot('pre-replace');
      }
      void clearDraft()
        .catch(() => undefined)
        .finally(() => {
          setDraftSummary(null);
          setLastSavedDoc(null);
          setNoticeMessage(null);
          setErrorMessage(null);
          setConversionReport(null);
          setConversionReportOpen(false);
          setConversionBannerDismissed(false);
          clearDriveLink();
          dispatch({ type: 'CLOSE_DOCUMENT' });
          window.location.hash = '#/';
        });
    };

    if (!state.dirty) {
      performClose();
      return;
    }

    setConfirmRequest({
      title: strings.confirmCloseTitle,
      body: strings.confirmCloseBody,
      confirmLabel: strings.confirmCloseAction,
      cancelLabel: strings.cancelBtn,
      secondaryLabel: strings.confirmExportFirst,
      danger: true,
      onSecondary: () => handleExportObz(),
      onConfirm: performClose,
    });
  }, [state.doc, state.dirty, strings, handleExportObz, clearDriveLink, localSnapshots]);

  const loadBoardFileNow = useCallback(
    async (file: File) => {
      setErrorMessage(null);
      setNoticeMessage(null);
      const route = detectBoardFileRoute(file.name);

      if (route.route === 'unsupported-encrypted-gridset') {
        setErrorMessage(strings.errorEncryptedGridset);
        return;
      }

      if (route.route === 'convert') {
        setNoticeMessage(strings.statusConverting(file.name));
        try {
          const buffer = await file.arrayBuffer();
          const { convertExternalAacFile } = await import('./converters/aacConverter');
          const { doc, report } = await convertExternalAacFile(
            new Uint8Array(buffer),
            file.name,
          );
          setNoticeMessage(null);
          if (state.doc && state.dirty) {
            localSnapshots.captureCurrentSnapshot('pre-replace');
          }
          setConversionReport(report);
          setConversionReportOpen(true);
          setConversionBannerDismissed(false);
          clearDriveLink();
          dispatch({ type: 'LOAD_DOCUMENT', doc, dirty: true });
          localSnapshots.captureSnapshot(doc, doc.rootBoardId, 'on-open', null);
          window.location.hash = '#/edit';
          setLiveStatus(
            strings.statusConverted(
              file.name,
              report.stats.boardsImported,
              report.stats.tilesImported,
            ),
          );
        } catch (err) {
          setNoticeMessage(null);
          if (err instanceof ObzSecurityError) {
            switch (err.reason) {
              case 'ZIP_SLIP':
                setErrorMessage(strings.errorZipSlip);
                break;
              case 'TOO_LARGE':
                setErrorMessage(strings.errorTooLarge);
                break;
              case 'TOO_MANY_ENTRIES':
                setErrorMessage(strings.errorTooManyEntries);
                break;
              default:
                setErrorMessage(strings.errorConvertFailed);
            }
          } else {
            setErrorMessage(strings.errorConvertFailed);
          }
        }
        return;
      }

      try {
        const buffer = await file.arrayBuffer();
        const parsed = decodeObzOrObf(new Uint8Array(buffer), file.name);
        const info = inspectObzDocument(parsed);
        if (state.doc && state.dirty) {
          localSnapshots.captureCurrentSnapshot('pre-replace');
        }
        setConversionReport(null);
        setConversionReportOpen(false);
        setConversionBannerDismissed(false);
        clearDriveLink();
        dispatch({ type: 'LOAD_DOCUMENT', doc: parsed, dirty: false });
        localSnapshots.captureSnapshot(parsed, parsed.rootBoardId, 'on-open', null);
        window.location.hash = '#/edit';
        setLiveStatus(strings.statusLoaded(file.name, info.boardCount, info.tileCount));
      } catch (err) {
        if (err instanceof ObzSecurityError) {
          switch (err.reason) {
            case 'ZIP_SLIP':
              setErrorMessage(strings.errorZipSlip);
              break;
            case 'TOO_LARGE':
              setErrorMessage(strings.errorTooLarge);
              break;
            case 'TOO_MANY_ENTRIES':
              setErrorMessage(strings.errorTooManyEntries);
              break;
            default:
              setErrorMessage(strings.errorInvalid);
          }
        } else {
          setErrorMessage(strings.errorInvalid);
        }
      }
    },
    [state.doc, state.dirty, strings, clearDriveLink, localSnapshots],
  );

  const handleJumpToConvertedTile = useCallback(
    (target: ConversionJumpTarget) => {
      if (!state.doc || !state.doc.boardsById[target.boardId]) return;
      setConversionReportOpen(false);
      expandAncestorsForBoard(target.boardId);
      dispatch({ type: 'SELECT_BOARD', boardId: target.boardId });
      dispatch({ type: 'SELECT_PAGE', pageIndex: target.pageIndex });
      if (target.buttonId !== null) {
        dispatch({
          type: 'SELECT_CELL',
          cell: { boardId: target.boardId, row: target.row, col: target.col },
        });
        setFlashingCell({ boardId: target.boardId, row: target.row, col: target.col });
      } else {
        dispatch({ type: 'SELECT_CELL', cell: null });
      }
    },
    [state.doc, expandAncestorsForBoard],
  );

  const handleDownloadReportText = useCallback(
    (report: ConversionReport) => {
      const content = formatConversionReportText(report, locale);
      const bytes = new TextEncoder().encode(content);
      const baseName = report.sourceFileName.replace(/\.[^.]+$/, '') || 'conversion-report';
      triggerBlobDownload(bytes, 'text/plain;charset=utf-8', `${baseName}-report.txt`);
    },
    [locale],
  );

  const handleDownloadReportJson = useCallback((report: ConversionReport) => {
    const content = formatConversionReportJson(report);
    const bytes = new TextEncoder().encode(content);
    const baseName = report.sourceFileName.replace(/\.[^.]+$/, '') || 'conversion-report';
    triggerBlobDownload(bytes, 'application/json;charset=utf-8', `${baseName}-report.json`);
  }, []);

  const handleOpenFile = useCallback(
    (file: File) => {
      runWithDirtyGuard(() => {
        void loadBoardFileNow(file);
      });
    },
    [runWithDirtyGuard, loadBoardFileNow],
  );

  const handleCreateNewBoardset = useCallback(
    (options: NewBoardsetOptions) => {
      if (state.doc && state.dirty) {
        localSnapshots.captureCurrentSnapshot('pre-replace');
      }
      const newDoc = createNewBoardset(options);
      setNoticeMessage(null);
      setErrorMessage(null);
      setConversionReport(null);
      setConversionReportOpen(false);
      setConversionBannerDismissed(false);
      clearDriveLink();
      dispatch({ type: 'LOAD_DOCUMENT', doc: newDoc, dirty: true });
      localSnapshots.captureSnapshot(newDoc, newDoc.rootBoardId, 'on-open', null);
      window.location.hash = '#/edit';
    },
    [state.doc, state.dirty, clearDriveLink, localSnapshots],
  );

  const handleContinueDraft = useCallback(async () => {
    try {
      const stored = await loadDraft();
      if (!stored) return;
      setLastSavedDoc(stored.doc);
      setDriveLink(stored.driveLink ?? null);
      dispatch({
        type: 'LOAD_DOCUMENT',
        doc: stored.doc,
        activeBoardId: stored.activeBoardId,
        dirty: stored.dirty,
      });
      window.location.hash = '#/edit';
    } catch {
      // Ignore storage error
    }
  }, [setDriveLink]);

  const handleClearDraft = useCallback(async () => {
    try {
      await clearDraft();
      setDraftSummary(null);
    } catch {
      // Ignore storage error
    }
  }, []);

  // Auto-link folder creation from sidebar (+ Νέος φάκελος)
  const handleCreateSidebarFolder = useCallback(
    (name: string) => {
      if (!state.doc) return;
      const targetBoardId = resolveFolderPlacementBoardId(state.doc, state.activeBoardId);
      const targetBoard = state.doc.boardsById[targetBoardId];
      const preferredPage = targetBoardId === state.activeBoardId ? state.activePageIndex : 0;
      const match = targetBoard
        ? findFirstOpenSlotPreferringPage(targetBoard, preferredPage)
        : null;

      setErrorMessage(null);
      // Auto-expand the parent folder (and its ancestors) when creating a nested folder
      expandAncestorsForBoard(targetBoardId, true);
      dispatch({
        type: 'CREATE_AUTO_LINKED_FOLDER',
        name,
        navigateToNew: true,
      });

      if (!match) {
        setNoticeMessage(strings.folderCreatedUnlinkedNotice);
      } else if (match.pageIndex !== preferredPage) {
        setNoticeMessage(strings.tilePlacedOnPageNotice(match.pageIndex + 1));
      } else {
        setNoticeMessage(null);
      }
    },
    [state.doc, state.activeBoardId, state.activePageIndex, strings, expandAncestorsForBoard],
  );

  // Place linked folder tile for an existing unlinked folder
  const handlePlaceFolderTile = useCallback(
    (folderBoardId: string) => {
      if (!state.doc) return;
      const folderBoard = state.doc.boardsById[folderBoardId];
      if (!folderBoard) return;
      const candidateId =
        state.activeBoardId === folderBoardId
          ? state.doc.rootBoardId
          : resolveFolderPlacementBoardId(state.doc, state.activeBoardId);
      const targetBoard = state.doc.boardsById[candidateId];
      if (!targetBoard) return;

      const preferredPage = candidateId === state.activeBoardId ? state.activePageIndex : 0;
      const match = findFirstOpenSlotPreferringPage(targetBoard, preferredPage);

      if (!match) {
        setNoticeMessage(null);
        setErrorMessage(strings.placeFolderTileBoardFullNotice);
        return;
      }

      setErrorMessage(null);
      expandAncestorsForBoard(candidateId, true);
      dispatch({ type: 'PLACE_FOLDER_TILE_ON_BOARD', folderBoardId });
      if (match.pageIndex !== preferredPage) {
        setNoticeMessage(strings.tilePlacedOnPageNotice(match.pageIndex + 1));
      } else {
        setNoticeMessage(null);
      }
      setLiveStatus(strings.statusFolderTilePlaced(folderBoard.name?.trim() || folderBoardId));
    },
    [state.doc, state.activeBoardId, state.activePageIndex, strings, expandAncestorsForBoard],
  );

  // Move tile to another board/folder with full-board guard
  const handleMoveTileToBoard = useCallback(
    (sourceBoardId: string, row: number, col: number, targetBoardId: string) => {
      if (!state.doc || sourceBoardId === targetBoardId) return;
      const sourceBoard = state.doc.boardsById[sourceBoardId];
      const targetBoard = state.doc.boardsById[targetBoardId];
      if (!sourceBoard || !targetBoard) return;

      const targetName =
        targetBoard.id === state.doc.rootBoardId
          ? strings.homeBoardLabel
          : targetBoard.name?.trim() || targetBoard.id;

      if (!findFirstOpenSlot(targetBoard)) {
        setErrorMessage(strings.errorBoardFull(targetName));
        return;
      }

      const { order } = normalizeGridMatrix(sourceBoard);
      const btnId = order[row]?.[col];
      const btn = btnId ? (sourceBoard.buttons ?? []).find((b) => b.id === btnId) : null;
      const label = btn?.label?.trim() || strings.emptyTilePlaceholder;

      setErrorMessage(null);
      dispatch({
        type: 'MOVE_TILE_TO_BOARD',
        sourceBoardId,
        from: { row, col },
        targetBoardId,
      });
      setLiveStatus(strings.statusMovedTile(label, targetName));
    },
    [state.doc, strings],
  );

  // Delete tile with pre-delete snapshot when deleting a folder tile that may prune child boards
  const handleDeleteTile = useCallback(
    (boardId: string, row: number, col: number) => {
      if (state.doc) {
        const board = state.doc.boardsById[boardId];
        if (board) {
          const { order } = normalizeGridMatrix(board);
          const buttonId = order[row]?.[col] ?? null;
          const removedBtn = buttonId
            ? (board.buttons ?? []).find((b) => b.id === buttonId)
            : null;
          if (removedBtn?.load_board?.id) {
            localSnapshots.captureCurrentSnapshot('pre-delete');
          }
        }
      }
      dispatch({ type: 'DELETE_TILE', boardId, row, col });
    },
    [state.doc, localSnapshots],
  );

  // Context menu builders
  const openTileContextMenu = useCallback(
    (
      event: React.MouseEvent,
      boardId: string,
      row: number,
      col: number,
      button: ObfButton,
    ) => {
      if (!state.doc || !folderTree) return;
      const hidden = isButtonHidden(button);
      const otherBoardOptions = flattenBoardsForMoveMenu(
        state.doc,
        folderTree,
        boardId,
        strings.homeBoardLabel,
        strings.coreWordsLabel,
      );

      const entries: ContextMenuEntry[] = [
        {
          kind: 'item',
          id: 'rename',
          label: strings.ctxRename,
          icon: <Pencil size={14} />,
          onSelect: () => setInlineEditTarget({ boardId, buttonId: button.id }),
        },
      ];

      if (button.load_board?.id && state.doc.boardsById[button.load_board.id]) {
        const targetId = button.load_board.id;
        entries.push({
          kind: 'item',
          id: 'open-folder',
          label: strings.ctxOpenFolder,
          icon: <FolderOpen size={14} />,
          onSelect: () => handleSelectBoard(targetId),
        });
      }

      entries.push(
        {
          kind: 'item',
          id: 'change-image',
          label: strings.ctxChangeImage,
          icon: <ImagePlus size={14} />,
          onSelect: () => {
            ctxImgTargetRef.current = { boardId, buttonId: button.id };
            ctxImgInputRef.current?.click();
          },
        },
        {
          kind: 'item',
          id: 'toggle-hidden',
          label: hidden ? strings.ctxShow : strings.ctxHide,
          icon: hidden ? <Eye size={14} /> : <EyeOff size={14} />,
          onSelect: () =>
            dispatch({
              type: 'UPDATE_TILE',
              boardId,
              buttonId: button.id,
              patch: { visibility: hidden ? 'visible' : 'hidden_slot' },
            }),
        },
        {
          kind: 'item',
          id: 'copy-tile',
          label: strings.ctxCopyTile,
          icon: <Copy size={14} />,
          onSelect: () => {
            if (!state.doc) return;
            const copied = copyTileFromBoard(state.doc, boardId, button.id);
            if (copied) {
              setTileClipboard(copied);
              setLiveStatus(
                strings.statusTileCopied(button.label?.trim() || strings.emptyTilePlaceholder),
              );
            }
          },
        },
        {
          kind: 'submenu',
          id: 'move-to',
          label: strings.ctxMoveTo,
          icon: <FolderInput size={14} />,
          disabled: otherBoardOptions.length === 0,
          items: otherBoardOptions.map((opt) => ({
            kind: 'item',
            id: `move-${opt.boardId}`,
            label: opt.name,
            indentLevel: opt.depth,
            onSelect: () => handleMoveTileToBoard(boardId, row, col, opt.boardId),
          })),
        },
        { kind: 'divider', id: 'div-delete' },
        {
          kind: 'item',
          id: 'delete-tile',
          label: strings.ctxDelete,
          icon: <Trash2 size={14} />,
          danger: true,
          onSelect: () => handleDeleteTile(boardId, row, col),
        },
      );

      setContextMenu({ x: event.clientX, y: event.clientY, entries });
    },
    [state.doc, folderTree, strings, handleMoveTileToBoard, handleSelectBoard, handleDeleteTile],
  );

  const openEmptyCellContextMenu = useCallback(
    (event: React.MouseEvent, boardId: string, row: number, col: number) => {
      const entries: ContextMenuEntry[] = [
        {
          kind: 'item',
          id: 'add-tile',
          label: strings.ctxAddTile,
          icon: <Plus size={14} />,
          onSelect: () => dispatch({ type: 'ADD_TILE', boardId, row, col }),
        },
        {
          kind: 'item',
          id: 'add-folder-here',
          label: strings.ctxAddFolderHere,
          icon: <FolderPlus size={14} />,
          onSelect: () => {
            expandAncestorsForBoard(boardId, true);
            dispatch({
              type: 'CREATE_AUTO_LINKED_FOLDER',
              name: strings.newFolderDefaultName,
              preferredCell: { boardId, row, col },
              navigateToNew: false,
            });
          },
        },
        {
          kind: 'item',
          id: 'paste-tile',
          label: strings.ctxPasteTile,
          icon: <ClipboardPaste size={14} />,
          disabled: tileClipboard === null,
          onSelect: () => {
            if (!tileClipboard) return;
            dispatch({
              type: 'PASTE_TILE_AT_CELL',
              boardId,
              row,
              col,
              clipboard: tileClipboard,
            });
          },
        },
      ];
      setContextMenu({ x: event.clientX, y: event.clientY, entries });
    },
    [strings, tileClipboard, expandAncestorsForBoard],
  );

  const handleRequestDeleteFolder = useCallback(
    (boardId: string) => {
      if (!state.doc) return;
      const board = state.doc.boardsById[boardId];
      if (!board) return;
      const refs = findReferencingTileCount(state.doc, boardId);
      const name = board.name?.trim() || boardId;
      setConfirmRequest({
        title: strings.confirmDeleteFolderTitle,
        body: strings.confirmDeleteFolderBody(name, refs),
        confirmLabel: strings.confirmDeleteAction,
        cancelLabel: strings.cancelBtn,
        danger: true,
        onConfirm: () => {
          localSnapshots.captureCurrentSnapshot('pre-delete');
          dispatch({ type: 'DELETE_FOLDER_BOARD', boardId });
        },
      });
    },
    [state.doc, strings, localSnapshots],
  );

  const openFolderContextMenu = useCallback(
    (event: React.MouseEvent, folderId: string, isUnlinked: boolean) => {
      const entries: ContextMenuEntry[] = [
        {
          kind: 'item',
          id: 'rename-folder',
          label: strings.ctxRename,
          icon: <Pencil size={14} />,
          onSelect: () => setSidebarRenameBoardId(folderId),
        },
      ];
      if (isUnlinked) {
        entries.push({
          kind: 'item',
          id: 'place-folder-tile',
          label: strings.placeTileOnBoardBtn,
          icon: <PlusSquare size={14} />,
          onSelect: () => handlePlaceFolderTile(folderId),
        });
      }
      entries.push(
        { kind: 'divider', id: 'div-folder-del' },
        {
          kind: 'item',
          id: 'delete-folder',
          label: strings.deleteFolderLabel,
          icon: <Trash2 size={14} />,
          danger: true,
          onSelect: () => handleRequestDeleteFolder(folderId),
        },
      );
      setContextMenu({ x: event.clientX, y: event.clientY, entries });
    },
    [strings, handlePlaceFolderTile, handleRequestDeleteFolder],
  );

  // Unified DnD handlers (grid Swap/Shift + drag-to-sidebar Move to Folder)
  const handleDragStart = (event: DragStartEvent) => {
    setContextMenu(null);
    const data = event.active.data.current as CellDragData | undefined;
    if (!data || data.kind !== 'cell' || !data.buttonId || !state.doc) return;
    const board = state.doc.boardsById[data.boardId];
    const btn = board?.buttons?.find((b) => b.id === data.buttonId) ?? null;
    setDraggingButton(btn);
  };

  const handleDragEnd = (event: DragEndEvent) => {
    setDraggingButton(null);
    const { active, over } = event;
    if (!over) return;
    const fromData = active.data.current as CellDragData | undefined;
    const overData = over.data.current as CellDragData | SidebarBoardDropData | undefined;
    if (!fromData || fromData.kind !== 'cell' || !overData) return;

    if (overData.kind === 'sidebar-board') {
      handleMoveTileToBoard(fromData.boardId, fromData.row, fromData.col, overData.boardId);
      return;
    }

    if (overData.kind === 'cell') {
      if (fromData.boardId !== overData.boardId) return;
      if (fromData.row === overData.row && fromData.col === overData.col) return;
      dispatch({
        type: 'REORDER_TILE',
        sourceBoardId: fromData.boardId,
        targetBoardId: overData.boardId,
        from: { row: fromData.row, col: fromData.col },
        to: { row: overData.row, col: overData.col },
      });
    }
  };

  // Keyboard shortcuts: Ctrl/Cmd+K search, Ctrl/Cmd+Z/Y/Shift+Z undo/redo, Ctrl+V image paste
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (!state.doc) return;
      const lower = event.key.toLowerCase();

      if ((event.ctrlKey || event.metaKey) && !event.altKey && lower === 'k') {
        event.preventDefault();
        if (searchOpen) {
          handleCloseSearch();
        } else {
          handleOpenSearch();
        }
        return;
      }

      const target = event.target as HTMLElement | null;
      const isTextField =
        target?.tagName === 'INPUT' ||
        target?.tagName === 'TEXTAREA' ||
        target?.isContentEditable;

      if ((event.ctrlKey || event.metaKey) && !event.altKey && !isTextField) {
        if (lower === 'z') {
          event.preventDefault();
          if (event.shiftKey) {
            dispatch({ type: 'REDO' });
          } else {
            dispatch({ type: 'UNDO' });
          }
        } else if (lower === 'y') {
          event.preventDefault();
          dispatch({ type: 'REDO' });
        }
      }
    };

    const onPaste = (event: ClipboardEvent) => {
      if (!selectedBoard || !selectedButton) return;
      const imgFile = extractImageFileFromClipboard(event.clipboardData);
      if (!imgFile) return;
      event.preventDefault();
      setCropRequest({
        boardId: selectedBoard.id,
        buttonId: selectedButton.id,
        file: imgFile,
      });
    };

    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('paste', onPaste);
    return () => {
      window.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('paste', onPaste);
    };
  }, [state.doc, selectedBoard, selectedButton, searchOpen, handleOpenSearch, handleCloseSearch]);

  const handleWindowDragOver = (event: React.DragEvent) => {
    if (!Array.from(event.dataTransfer.types).includes('Files')) return;
    event.preventDefault();
    setWindowFileDrag(true);
  };

  const handleWindowDrop = (event: React.DragEvent) => {
    setWindowFileDrag(false);
    const files = Array.from(event.dataTransfer.files);
    const boardFile = files.find((f) => isAcceptedBoardFileName(f.name));
    if (boardFile) {
      event.preventDefault();
      handleOpenFile(boardFile);
    }
  };

  const handleRequestResize = (boardId: string, rows: number, columns: number) => {
    if (!state.doc) return;
    const board = state.doc.boardsById[boardId];
    if (!board) return;
    const clipped = countClippedOccupiedCells(board, rows, columns);
    if (clipped === 0) {
      dispatch({ type: 'RESIZE_BOARD', boardId, rows, columns });
      return;
    }
    setConfirmRequest({
      title: strings.confirmResizeTitle,
      body: strings.confirmResizeBody(clipped),
      confirmLabel: strings.confirmResizeAction,
      cancelLabel: strings.cancelBtn,
      danger: true,
      onConfirm: () => {
        localSnapshots.captureCurrentSnapshot('pre-resize');
        dispatch({ type: 'RESIZE_BOARD', boardId, rows, columns });
      },
    });
  };

  const handleApplyCroppedPhoto = (encoded: EncodedTilePhoto) => {
    if (!cropRequest) return;
    dispatch({
      type: 'ASSIGN_TILE_IMAGE',
      boardId: cropRequest.boardId,
      buttonId: cropRequest.buttonId,
      image: encoded,
    });
    setCropRequest(null);
    setLiveStatus(strings.statusPhotoApplied);
  };

  const handleDismissNarrowModal = () => {
    setNarrowModalOpen(false);
    try {
      window.sessionStorage.setItem(NARROW_DISMISSED_KEY, '1');
    } catch {
      // Ignore storage error
    }
  };

  const renderDragOverlay = () => {
    if (!draggingButton) return null;
    const colors = resolveTileVisualColors(draggingButton);
    const style = {
      '--tile-border-light': colors.lightBorder,
      '--tile-accent-light': colors.lightAccent,
      '--tile-border-dark': colors.darkBorder,
      '--tile-accent-dark': colors.darkAccent,
      width: 112,
      height: 102,
    } as CSSProperties;
    return (
      <div className="aac-tile aac-tile-drag-overlay" style={style}>
        <span className="tile-label" style={{ marginTop: 'auto', marginBottom: 'auto' }}>
          {draggingButton.label?.trim() || strings.emptyTilePlaceholder}
        </span>
      </div>
    );
  };

  const rootBoard = state.doc ? state.doc.boardsById[state.doc.rootBoardId] ?? null : null;
  const boardsetTitle = rootBoard?.name?.trim() || state.doc?.sourceFileName || '';
  const saveStatusText = !state.doc
    ? ''
    : lastSavedDoc === state.doc
      ? strings.savedLocally
      : strings.unsavedChanges;

  return (
    <div
      className="workbench"
      onDragOver={handleWindowDragOver}
      onDragLeave={(e) => {
        if (e.currentTarget === e.target) setWindowFileDrag(false);
      }}
      onDrop={handleWindowDrop}
    >
      <a href="#main-content" className="skip-link visually-hidden">
        {strings.skipToMain}
      </a>

      <div className="visually-hidden" aria-live="polite" aria-atomic="true">
        {liveStatus}
      </div>

      <input
        ref={fileInputRef}
        type="file"
        accept={BOARD_FILE_PICKER_ACCEPT}
        tabIndex={-1}
        aria-hidden="true"
        style={{ display: 'none' }}
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) handleOpenFile(file);
          e.target.value = '';
        }}
      />

      <input
        ref={ctxImgInputRef}
        type="file"
        accept="image/*"
        tabIndex={-1}
        aria-hidden="true"
        style={{ display: 'none' }}
        onChange={(e) => {
          const file = e.target.files?.[0];
          const target = ctxImgTargetRef.current;
          if (file && target) {
            setCropRequest({ boardId: target.boardId, buttonId: target.buttonId, file });
          }
          ctxImgTargetRef.current = null;
          e.target.value = '';
        }}
      />

      <TopBar
        hasDoc={Boolean(state.doc)}
        boardsetTitle={boardsetTitle}
        activeBoardName={activeBoard?.name?.trim() || activeBoard?.id || ''}
        isRootBoard={Boolean(state.doc && activeBoard && activeBoard.id === state.doc.rootBoardId)}
        saveStatusText={saveStatusText}
        dragMode={state.dragMode}
        paintBrush={state.paintBrush}
        canUndo={state.past.length > 0}
        canRedo={state.future.length > 0}
        locale={locale}
        strings={strings}
        onRenameBoardset={(title) => dispatch({ type: 'RENAME_BOARDSET', title })}
        onSelectHomeBoard={() => {
          if (state.doc) dispatch({ type: 'SELECT_BOARD', boardId: state.doc.rootBoardId });
        }}
        onSetDragMode={(mode) => dispatch({ type: 'SET_DRAG_MODE', mode })}
        onSetPaintBrush={(brush) => dispatch({ type: 'SET_PAINT_BRUSH', brush })}
        onUndo={() => dispatch({ type: 'UNDO' })}
        onRedo={() => dispatch({ type: 'REDO' })}
        onExportObz={handleExportObz}
        onExportObf={handleExportObf}
        onOpenPrint={() => setPrintOpen(true)}
        onOpenSearch={handleOpenSearch}
        onOpenVersionHistory={localSnapshots.openHistoryModal}
        onToggleLocale={setLocale}
        onToggleColorScheme={() => setStoredScheme((prev) => toggleColorScheme(prev))}
        driveEnabled={drive.driveEnabled}
        driveBusy={drive.driveBusy}
        hasDriveLink={drive.driveLink !== null}
        canDisconnectDrive={drive.driveConnected || drive.driveLink !== null}
        onSaveToDrive={() => drive.handleSaveToDrive('save')}
        onSaveCopyToDrive={() => drive.handleSaveToDrive('save-copy')}
        onDisconnectDrive={drive.handleDisconnectDrive}
      />

      {!draftChecked ? (
        <main id="main-content" className="welcome-canvas" tabIndex={-1} />
      ) : !state.doc || !activeBoard ? (
        <WelcomeCanvas
          strings={strings}
          locale={locale}
          draft={draftSummary}
          onOpenFileClick={() => fileInputRef.current?.click()}
          onNewBoardClick={() => setNewBoardOpen(true)}
          onContinueDraft={() => void handleContinueDraft()}
          onClearDraft={() => void handleClearDraft()}
          driveEnabled={drive.driveEnabled}
          driveBusy={drive.driveBusy}
          onOpenDriveClick={drive.handleOpenFromDrive}
          hasLocalHistory={localSnapshots.hasSnapshots}
          onOpenLocalHistory={localSnapshots.openHistoryModal}
        />
      ) : (
        <DndContext
          sensors={sensors}
          collisionDetection={pointerWithin}
          onDragStart={handleDragStart}
          onDragEnd={handleDragEnd}
          onDragCancel={() => setDraggingButton(null)}
        >
          <div className="workbench-body">
            <Sidebar
              doc={state.doc}
              folderTree={folderTree!}
              activeBoardId={activeBoard.id}
              collapsedFolderIds={collapsedFolderIds}
              externalRenameBoardId={sidebarRenameBoardId}
              strings={strings}
              onSelectBoard={handleSelectBoard}
              onToggleCollapseFolder={toggleCollapseFolderId}
              onExpandFolder={expandFolderId}
              onCreateFolder={handleCreateSidebarFolder}
              onPlaceFolderTile={handlePlaceFolderTile}
              onRenameBoard={(boardId, name) =>
                dispatch({ type: 'UPDATE_BOARD_META', boardId, patch: { name } })
              }
              onClearExternalRename={() => setSidebarRenameBoardId(null)}
              onRequestDeleteFolder={handleRequestDeleteFolder}
              onFolderContextMenu={openFolderContextMenu}
              onOpenFileClick={() => runWithDirtyGuard(() => fileInputRef.current?.click())}
              onNewBoardClick={() => runWithDirtyGuard(() => setNewBoardOpen(true))}
              onCloseBoardClick={handleCloseBoard}
              onOpenFileInfo={() => setFileInfoOpen(true)}
              hasConversionReport={conversionReport !== null}
              onOpenConversionReport={() => setConversionReportOpen(true)}
              driveEnabled={drive.driveEnabled}
              driveBusy={drive.driveBusy}
              canDisconnectDrive={drive.driveConnected || drive.driveLink !== null}
              onOpenDriveClick={() => runWithDirtyGuard(() => drive.handleOpenFromDrive())}
              onDisconnectDriveClick={drive.handleDisconnectDrive}
            />

            <GridCanvas
              doc={state.doc}
              activeBoard={activeBoard}
              activePageIndex={state.activePageIndex}
              selectedCell={state.selectedCell}
              flashingCell={flashingCell}
              inlineEditTarget={inlineEditTarget}
              paintBrush={state.paintBrush}
              blobUrls={blobUrls}
              strings={strings}
              onSelectCell={(cell) => dispatch({ type: 'SELECT_CELL', cell })}
              onSelectPage={(pageIndex) => dispatch({ type: 'SELECT_PAGE', pageIndex })}
              onSelectBoard={handleSelectBoard}
              onAddTile={(boardId, row, col) => dispatch({ type: 'ADD_TILE', boardId, row, col })}
              onInlineRename={(boardId, buttonId, label) =>
                dispatch({ type: 'UPDATE_TILE', boardId, buttonId, patch: { label } })
              }
              onClearInlineEdit={() => setInlineEditTarget(null)}
              onApplyBrush={(boardId, buttonId) =>
                dispatch({ type: 'APPLY_BRUSH', boardId, buttonId })
              }
              onClearBrush={() => dispatch({ type: 'SET_PAINT_BRUSH', brush: null })}
              onAddPage={(boardId) => dispatch({ type: 'ADD_PAGE', boardId })}
              onPruneEmptyPage={(boardId) => dispatch({ type: 'PRUNE_EMPTY_PAGE', boardId })}
              onDropImageOnTile={(boardId, buttonId, file) =>
                setCropRequest({ boardId, buttonId, file })
              }
              onTileContextMenu={openTileContextMenu}
              onEmptyCellContextMenu={openEmptyCellContextMenu}
            />

            <Inspector
              doc={state.doc}
              folderTree={folderTree!}
              activeBoard={activeBoard}
              selectedBoard={selectedBoard}
              selectedButton={selectedButton}
              selectedRow={state.selectedCell?.row ?? null}
              selectedCol={state.selectedCell?.col ?? null}
              blobUrls={blobUrls}
              strings={strings}
              onClearSelection={() => dispatch({ type: 'SELECT_CELL', cell: null })}
              onUpdateTile={(boardId, buttonId, patch) =>
                dispatch({ type: 'UPDATE_TILE', boardId, buttonId, patch })
              }
              onPickTileImage={(boardId, buttonId, file) =>
                setCropRequest({ boardId, buttonId, file })
              }
              onApplyTileSymbol={(boardId, buttonId, encoded) => {
                dispatch({
                  type: 'ASSIGN_TILE_IMAGE',
                  boardId,
                  buttonId,
                  image: encoded,
                });
                setLiveStatus(strings.statusSymbolApplied);
              }}
              onRemoveTileImage={(boardId, buttonId) =>
                dispatch({ type: 'REMOVE_TILE_IMAGE', boardId, buttonId })
              }
              onCreateAndLinkFolder={(boardId, buttonId, name) =>
                dispatch({
                  type: 'CREATE_FOLDER_BOARD',
                  name,
                  templateBoardId: boardId,
                  linkFrom: { boardId, buttonId },
                  navigateToNew: false,
                })
              }
              onMoveTileToBoard={handleMoveTileToBoard}
              onDeleteTile={handleDeleteTile}
              onUpdateBoardMeta={(boardId, patch) =>
                dispatch({ type: 'UPDATE_BOARD_META', boardId, patch })
              }
              onRequestResizeBoard={handleRequestResize}
            />
          </div>
          <DragOverlay dropAnimation={null}>{renderDragOverlay()}</DragOverlay>
        </DndContext>
      )}

      {windowFileDrag && (
        <div className="window-drop-overlay">
          <div className="window-drop-pill">{strings.dropAnywhereHint}</div>
        </div>
      )}

      {!conversionReportOpen &&
        conversionReport &&
        conversionReport.stats.missingSymbolsFlagged > 0 &&
        !conversionBannerDismissed &&
        !noticeMessage && (
          <div className="notice-toast conversion-post-banner" role="status">
            <Info size={16} aria-hidden="true" style={{ flexShrink: 0, color: 'var(--accent)' }} />
            <span>
              {strings.conversionPostImportBanner(conversionReport.stats.missingSymbolsFlagged)}
            </span>
            <button
              type="button"
              className="btn btn-sm"
              style={{ flexShrink: 0 }}
              onClick={() => setConversionReportOpen(true)}
            >
              {strings.conversionReportBtn}
            </button>
            <button
              type="button"
              className="icon-btn"
              aria-label={strings.closeBtn}
              onClick={() => setConversionBannerDismissed(true)}
            >
              <X size={14} aria-hidden="true" />
            </button>
          </div>
        )}

      {noticeMessage && (
        <div className="notice-toast" role="status">
          <Info size={16} aria-hidden="true" style={{ flexShrink: 0, color: 'var(--accent)' }} />
          <span>{noticeMessage}</span>
          <button
            type="button"
            className="icon-btn"
            aria-label={strings.closeBtn}
            onClick={() => setNoticeMessage(null)}
          >
            <X size={14} aria-hidden="true" />
          </button>
        </div>
      )}

      {errorMessage && (
        <div className="error-toast" role="alert">
          <AlertCircle size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
          <span>{errorMessage}</span>
          <button
            type="button"
            className="icon-btn"
            aria-label={strings.closeBtn}
            onClick={() => setErrorMessage(null)}
          >
            <X size={14} aria-hidden="true" />
          </button>
        </div>
      )}

      <ContextMenu menu={contextMenu} onClose={() => setContextMenu(null)} />

      <NewBoardModal
        open={newBoardOpen}
        defaultLocale={locale}
        strings={strings}
        onClose={() => setNewBoardOpen(false)}
        onCreate={handleCreateNewBoardset}
      />

      <FileInfoModal
        open={fileInfoOpen}
        doc={state.doc}
        strings={strings}
        onClose={() => setFileInfoOpen(false)}
      />

      <ConversionReportModal
        open={conversionReportOpen}
        report={conversionReport}
        strings={strings}
        onClose={() => setConversionReportOpen(false)}
        onJumpToTile={handleJumpToConvertedTile}
        onDownloadText={handleDownloadReportText}
        onDownloadJson={handleDownloadReportJson}
      />

      <GlobalSearchModal
        open={searchOpen}
        doc={state.doc}
        folderTree={folderTree}
        blobUrls={blobUrls}
        strings={strings}
        onClose={handleCloseSearch}
        onSelectResult={handleSelectSearchResult}
      />

      <PrintModal
        open={printOpen}
        doc={state.doc}
        folderTree={folderTree}
        activeBoardId={activeBoard?.id ?? null}
        activePageIndex={state.activePageIndex}
        blobUrls={blobUrls}
        strings={strings}
        onClose={() => setPrintOpen(false)}
      />

      <ImageCropModal
        file={cropRequest?.file ?? null}
        strings={strings}
        onCancel={() => setCropRequest(null)}
        onApply={handleApplyCroppedPhoto}
        onDecodeError={() => setErrorMessage(strings.errorImageDecode)}
      />

      <ConfirmModal
        request={confirmRequest}
        closeLabel={strings.closeBtn}
        onClose={() => setConfirmRequest(null)}
      />

      {drive.conflictInfo && (
        <Suspense fallback={null}>
          <LazyDriveConflictModal
            conflict={drive.conflictInfo}
            busy={drive.driveBusy}
            locale={locale}
            strings={strings}
            onClose={drive.handleDismissConflict}
            onReload={drive.handleResolveConflictReload}
            onSaveCopy={drive.handleResolveConflictSaveCopy}
            onOverwrite={drive.handleResolveConflictOverwrite}
          />
        </Suspense>
      )}

      {localSnapshots.historyOpen && (
        <Suspense fallback={null}>
          <LazyVersionHistoryModal
            open={localSnapshots.historyOpen}
            snapshots={localSnapshots.snapshots}
            loading={localSnapshots.historyLoading}
            busy={localSnapshots.historyBusy || drive.driveBusy}
            locale={locale}
            strings={strings}
            onClose={localSnapshots.closeHistoryModal}
            onRestoreSnapshot={localSnapshots.restoreSnapshot}
            onClearHistory={localSnapshots.requestClearHistory}
            driveEnabled={drive.driveEnabled}
            hasDriveLink={drive.driveLink !== null}
            headRevisionId={drive.driveLink?.headRevisionId ?? null}
            driveRevisions={drive.driveRevisions}
            driveRevisionsLoading={drive.driveRevisionsLoading}
            driveRevisionsError={drive.driveRevisionsError}
            onLoadDriveRevisions={drive.handleLoadDriveRevisions}
            onRestoreDriveRevision={(rev) =>
              drive.handleRestoreDriveRevision(rev, localSnapshots.closeHistoryModal)
            }
          />
        </Suspense>
      )}

      <NarrowScreenModal
        open={narrowModalOpen}
        strings={strings}
        onDismiss={handleDismissNarrowModal}
      />
    </div>
  );
}
