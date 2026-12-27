import { useCallback, useState, type Dispatch } from 'react';
import { decodeObzOrObf, encodeObz, inspectObzDocument } from '../codec/obzCodec';
import type { ObzDocument } from '../codec/types';
import { ObzSecurityError } from '../codec/zipGuard';
import type { ConfirmDialogRequest } from '../components/ConfirmModal';
import type { UiLocale, UiStrings } from '../i18n';
import { touchBoardsetRevisionForExport, type WorkspaceAction, type WorkspaceState } from '../state/workspaceReducer';
import { isDriveConfigured } from './driveConfig';
import type {
  DriveConflictInfo,
  DriveErrorCode,
  DriveFileLink,
  DriveSaveMode,
} from './driveTypes';

interface UseDriveSyncParams {
  state: WorkspaceState;
  locale: UiLocale;
  strings: UiStrings;
  dispatch: Dispatch<WorkspaceAction>;
  setNoticeMessage: (message: string | null) => void;
  setErrorMessage: (message: string | null) => void;
  setLiveStatus: (status: string) => void;
  setConfirmRequest: (request: ConfirmDialogRequest | null) => void;
  onBeforeDocumentLoad: () => void;
  onBeforeReplaceDirty?: () => void;
  onBeforeDriveReload?: () => void;
  onDocumentOpened?: (doc: ObzDocument, driveLink: DriveFileLink | null) => void;
}

export interface UseDriveSyncResult {
  driveEnabled: boolean;
  driveLink: DriveFileLink | null;
  driveConnected: boolean;
  driveBusy: boolean;
  conflictInfo: DriveConflictInfo | null;
  setDriveLink: (link: DriveFileLink | null) => void;
  clearDriveLink: () => void;
  handleOpenFromDrive: () => void;
  handleSaveToDrive: (mode?: DriveSaveMode) => void;
  handleResolveConflictReload: () => void;
  handleResolveConflictSaveCopy: () => void;
  handleResolveConflictOverwrite: () => void;
  handleDismissConflict: () => void;
  handleDisconnectDrive: () => void;
}

function extractDriveErrorCode(err: unknown): DriveErrorCode | null {
  if (err && typeof err === 'object' && 'code' in err) {
    const code = (err as { code?: unknown }).code;
    if (typeof code === 'string') {
      return code as DriveErrorCode;
    }
  }
  return null;
}

function formatDriveError(err: unknown, strings: UiStrings): string | null {
  if (err instanceof ObzSecurityError) {
    switch (err.reason) {
      case 'ZIP_SLIP':
        return strings.errorZipSlip;
      case 'TOO_LARGE':
        return strings.errorTooLarge;
      case 'TOO_MANY_ENTRIES':
        return strings.errorTooManyEntries;
      default:
        return strings.errorInvalid;
    }
  }

  const code = extractDriveErrorCode(err);
  switch (code) {
    case 'AUTH_CANCELLED':
      return null;
    case 'SCRIPT_LOAD_FAILED':
      return strings.driveErrorScriptLoad;
    case 'SCOPE_DENIED':
      return strings.driveErrorScopeDenied;
    case 'FORBIDDEN':
      return strings.driveErrorForbidden;
    case 'QUOTA_EXCEEDED':
      return strings.driveErrorQuota;
    case 'NOT_FOUND':
      return strings.driveErrorNotFound;
    case 'NETWORK_ERROR':
      return strings.driveErrorNetwork;
    case 'FILE_TOO_LARGE':
      return strings.driveErrorTooLarge;
    case 'NOT_CONFIGURED':
      return null;
    default:
      return strings.driveErrorUnknown;
  }
}

function defaultDriveFileName(doc: ObzDocument, currentLink: DriveFileLink | null): string {
  if (currentLink?.fileName) return currentLink.fileName;
  const rootName = doc.boardsById[doc.rootBoardId]?.name?.trim() || doc.sourceFileName;
  const cleaned = rootName.replace(/\.(obz|obf|zip)$/i, '').trim().replace(/\s+/g, '-') || 'hermestalk-board';
  return `${cleaned}.obz`;
}

export function useDriveSync({
  state,
  locale,
  strings,
  dispatch,
  setNoticeMessage,
  setErrorMessage,
  setLiveStatus,
  setConfirmRequest,
  onBeforeDocumentLoad,
  onBeforeReplaceDirty,
  onBeforeDriveReload,
  onDocumentOpened,
}: UseDriveSyncParams): UseDriveSyncResult {
  const driveEnabled = isDriveConfigured();
  const [driveLink, setDriveLink] = useState<DriveFileLink | null>(null);
  const [driveConnected, setDriveConnected] = useState(false);
  const [driveBusy, setDriveBusy] = useState(false);
  const [conflictInfo, setConflictInfo] = useState<DriveConflictInfo | null>(null);

  const clearDriveLink = useCallback(() => {
    setDriveLink(null);
    setConflictInfo(null);
  }, []);

  const performOpenFromDrive = useCallback(async () => {
    if (!driveEnabled || driveBusy) return;
    setErrorMessage(null);
    setNoticeMessage(strings.driveBusyOpen);
    setDriveBusy(true);
    try {
      const { openBoardFromDrive } = await import('./driveSyncService');
      const result = await openBoardFromDrive(locale);
      setNoticeMessage(null);
      if (!result) return;

      const parsed = decodeObzOrObf(result.bytes, result.fileName);
      const info = inspectObzDocument(parsed);
      if (state.doc && state.dirty) {
        onBeforeReplaceDirty?.();
      }
      onBeforeDocumentLoad();
      setDriveConnected(true);
      setDriveLink(result.driveLink);
      setConflictInfo(null);
      dispatch({ type: 'LOAD_DOCUMENT', doc: parsed, dirty: false });
      onDocumentOpened?.(parsed, result.driveLink);
      window.location.hash = '#/edit';
      setLiveStatus(strings.statusLoaded(result.fileName, info.boardCount, info.tileCount));
      if (result.format === 'obf') {
        setNoticeMessage(strings.driveObfOpenedAsCopyNotice);
      }
    } catch (err) {
      setNoticeMessage(null);
      const msg = formatDriveError(err, strings);
      if (msg) setErrorMessage(msg);
    } finally {
      setDriveBusy(false);
    }
  }, [
    driveEnabled,
    driveBusy,
    locale,
    strings,
    dispatch,
    state.doc,
    state.dirty,
    onBeforeDocumentLoad,
    onBeforeReplaceDirty,
    onDocumentOpened,
    setErrorMessage,
    setNoticeMessage,
    setLiveStatus,
  ]);

  const handleOpenFromDrive = useCallback(() => {
    void performOpenFromDrive();
  }, [performOpenFromDrive]);

  const performSaveToDrive = useCallback(
    async (initialMode: DriveSaveMode) => {
      if (!driveEnabled || driveBusy || !state.doc) return;
      const docAtStart = state.doc;
      const dirtyAtStart = state.dirty;

      const executeSave = async (mode: DriveSaveMode): Promise<void> => {
        const fileName = defaultDriveFileName(docAtStart, mode === 'save-copy' ? null : driveLink);

        setErrorMessage(null);
        setNoticeMessage(strings.driveBusySave);
        setDriveBusy(true);
        try {
          let preparedDoc: ObzDocument | null = null;
          const getBytes = (): Uint8Array => {
            preparedDoc = dirtyAtStart ? touchBoardsetRevisionForExport(docAtStart) : docAtStart;
            return encodeObz(preparedDoc);
          };

          const { saveObzToDrive } = await import('./driveSyncService');
          const result = await saveObzToDrive({
            getBytes,
            fileName,
            currentLink: driveLink,
            mode,
          });

          setNoticeMessage(null);
          setDriveConnected(true);

          if (result.status === 'conflict') {
            setConflictInfo(result.conflict);
            return;
          }

          if (result.status === 'not-found') {
            setConflictInfo(null);
            setConfirmRequest({
              title: strings.driveNotFoundTitle,
              body: strings.driveNotFoundBody(driveLink?.fileName ?? fileName),
              confirmLabel: strings.driveNotFoundSaveCopyBtn,
              cancelLabel: strings.cancelBtn,
              onConfirm: () => {
                void executeSave('save-copy');
              },
            });
            return;
          }

          setConflictInfo(null);
          setDriveLink(result.link);

          // Only commit the bumped revision & mark clean after remote PATCH/POST succeeds,
          // preserving the in-memory Undo/Redo stack and current viewport selection.
          dispatch({
            type: 'SYNC_EXPORTED_REVISION',
            exportedDoc: preparedDoc ?? docAtStart,
            sourceDoc: docAtStart,
          });

          const savedNotice = strings.driveSavedStatus(result.link.fileName);
          setNoticeMessage(savedNotice);
          setLiveStatus(savedNotice);
        } catch (err) {
          setNoticeMessage(null);
          const msg = formatDriveError(err, strings);
          if (msg) setErrorMessage(msg);
        } finally {
          setDriveBusy(false);
        }
      };

      await executeSave(initialMode);
    },
    [
      driveEnabled,
      driveBusy,
      state.doc,
      state.dirty,
      driveLink,
      strings,
      dispatch,
      setConfirmRequest,
      setErrorMessage,
      setNoticeMessage,
      setLiveStatus,
    ],
  );

  const handleSaveToDrive = useCallback(
    (mode: DriveSaveMode = 'save') => {
      void performSaveToDrive(mode);
    },
    [performSaveToDrive],
  );

  const handleResolveConflictReload = useCallback(() => {
    const targetLink = conflictInfo?.localLink ?? driveLink;
    if (!targetLink || driveBusy) return;
    setConflictInfo(null);
    setErrorMessage(null);
    setNoticeMessage(strings.driveBusyOpen);
    setDriveBusy(true);

    void (async () => {
      try {
        const { reloadBoardFromDrive } = await import('./driveSyncService');
        const reloaded = await reloadBoardFromDrive(targetLink);
        const parsed = decodeObzOrObf(reloaded.bytes, reloaded.fileName);
        if (state.doc) {
          onBeforeDriveReload?.();
        }
        onBeforeDocumentLoad();
        setDriveLink(reloaded.driveLink);
        dispatch({ type: 'LOAD_DOCUMENT', doc: parsed, dirty: false });
        onDocumentOpened?.(parsed, reloaded.driveLink);
        const msg = strings.driveReloadedStatus(reloaded.fileName);
        setNoticeMessage(msg);
        setLiveStatus(msg);
      } catch (err) {
        setNoticeMessage(null);
        const msg = formatDriveError(err, strings);
        if (msg) setErrorMessage(msg);
      } finally {
        setDriveBusy(false);
      }
    })();
  }, [
    conflictInfo,
    driveLink,
    driveBusy,
    strings,
    dispatch,
    state.doc,
    onBeforeDocumentLoad,
    onBeforeDriveReload,
    onDocumentOpened,
    setErrorMessage,
    setNoticeMessage,
    setLiveStatus,
  ]);

  const handleResolveConflictSaveCopy = useCallback(() => {
    setConflictInfo(null);
    void performSaveToDrive('save-copy');
  }, [performSaveToDrive]);

  const handleResolveConflictOverwrite = useCallback(() => {
    setConflictInfo(null);
    void performSaveToDrive('overwrite');
  }, [performSaveToDrive]);

  const handleDismissConflict = useCallback(() => {
    setConflictInfo(null);
  }, []);

  const handleDisconnectDrive = useCallback(() => {
    if (!driveEnabled || driveBusy) return;
    void (async () => {
      try {
        const { disconnectDriveSession } = await import('./driveSyncService');
        await disconnectDriveSession();
      } catch {
        // Ignore revoke network errors; local session is still cleared.
      } finally {
        setDriveConnected(false);
        setDriveLink(null);
        setConflictInfo(null);
        setNoticeMessage(strings.driveDisconnectedNotice);
        setLiveStatus(strings.driveDisconnectedNotice);
      }
    })();
  }, [driveEnabled, driveBusy, strings, setNoticeMessage, setLiveStatus]);

  return {
    driveEnabled,
    driveLink,
    driveConnected,
    driveBusy,
    conflictInfo,
    setDriveLink,
    clearDriveLink,
    handleOpenFromDrive,
    handleSaveToDrive,
    handleResolveConflictReload,
    handleResolveConflictSaveCopy,
    handleResolveConflictOverwrite,
    handleDismissConflict,
    handleDisconnectDrive,
  };
}
