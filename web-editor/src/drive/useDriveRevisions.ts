import { useCallback, useState, type Dispatch } from 'react';
import { decodeObzOrObf } from '../codec/obzCodec';
import type { UiStrings } from '../i18n';
import type { WorkspaceAction } from '../state/workspaceTypes';
import { extractDriveErrorCode, formatDriveError } from './driveErrors';
import type { DriveFileLink, DriveRevisionMetadata } from './driveTypes';

interface UseDriveRevisionsParams {
  driveEnabled: boolean;
  driveLink: DriveFileLink | null;
  driveBusy: boolean;
  hasOpenDoc: boolean;
  strings: UiStrings;
  dispatch: Dispatch<WorkspaceAction>;
  setDriveBusy: (busy: boolean) => void;
  setDriveConnected: (connected: boolean) => void;
  setNoticeMessage: (message: string | null) => void;
  setErrorMessage: (message: string | null) => void;
  setLiveStatus: (status: string) => void;
  onBeforeDocumentLoad: () => void;
  onBeforeDriveRevisionRestore?: () => Promise<void>;
}

export interface UseDriveRevisionsResult {
  driveRevisions: DriveRevisionMetadata[];
  driveRevisionsLoading: boolean;
  driveRevisionsError: string | null;
  clearDriveRevisionsCache: () => void;
  handleLoadDriveRevisions: () => void;
  handleRestoreDriveRevision: (
    revision: DriveRevisionMetadata,
    onRestored?: () => void,
  ) => void;
}

export function useDriveRevisions({
  driveEnabled,
  driveLink,
  driveBusy,
  hasOpenDoc,
  strings,
  dispatch,
  setDriveBusy,
  setDriveConnected,
  setNoticeMessage,
  setErrorMessage,
  setLiveStatus,
  onBeforeDocumentLoad,
  onBeforeDriveRevisionRestore,
}: UseDriveRevisionsParams): UseDriveRevisionsResult {
  const [revisionsCache, setRevisionsCache] = useState<{
    fileId: string | null;
    items: DriveRevisionMetadata[];
    error: string | null;
  }>({ fileId: null, items: [], error: null });
  const [driveRevisionsLoading, setDriveRevisionsLoading] = useState(false);

  const driveRevisions =
    driveLink && revisionsCache.fileId === driveLink.fileId ? revisionsCache.items : [];
  const driveRevisionsError =
    driveLink && revisionsCache.fileId === driveLink.fileId ? revisionsCache.error : null;

  const clearDriveRevisionsCache = useCallback(() => {
    setRevisionsCache({ fileId: null, items: [], error: null });
  }, []);

  const handleLoadDriveRevisions = useCallback(() => {
    if (!driveEnabled || !driveLink || driveRevisionsLoading) return;
    const targetLink = driveLink;
    setDriveRevisionsLoading(true);
    setRevisionsCache((prev) =>
      prev.fileId === targetLink.fileId
        ? { ...prev, error: null }
        : { fileId: targetLink.fileId, items: [], error: null },
    );

    void (async () => {
      try {
        const { listDriveBoardRevisions } = await import('./driveSyncService');
        const list = await listDriveBoardRevisions(targetLink);
        setDriveConnected(true);
        setRevisionsCache({ fileId: targetLink.fileId, items: list, error: null });
      } catch (err) {
        const code = extractDriveErrorCode(err);
        const errorText =
          code === 'AUTH_CANCELLED'
            ? null
            : code === 'FORBIDDEN'
              ? strings.driveRevisionsErrorForbidden
              : (formatDriveError(err, strings) ?? strings.driveErrorUnknown);
        setRevisionsCache((prev) => ({
          fileId: targetLink.fileId,
          items: prev.fileId === targetLink.fileId ? prev.items : [],
          error: errorText,
        }));
      } finally {
        setDriveRevisionsLoading(false);
      }
    })();
  }, [driveEnabled, driveLink, driveRevisionsLoading, strings, setDriveConnected]);

  const handleRestoreDriveRevision = useCallback(
    (revision: DriveRevisionMetadata, onRestored?: () => void) => {
      if (!driveEnabled || !driveLink || driveBusy) return;
      const targetLink = driveLink;

      setErrorMessage(null);
      setRevisionsCache((prev) =>
        prev.fileId === targetLink.fileId ? { ...prev, error: null } : prev,
      );
      setNoticeMessage(strings.driveBusyOpen);
      setDriveBusy(true);

      void (async () => {
        try {
          const { restoreDriveBoardRevision } = await import('./driveSyncService');
          const restored = await restoreDriveBoardRevision(targetLink, revision);
          const parsed = decodeObzOrObf(restored.bytes, restored.fileName);

          if (hasOpenDoc) {
            await onBeforeDriveRevisionRestore?.();
          }

          onBeforeDocumentLoad();
          setDriveConnected(true);
          if (restored.pinnedKeepForever) {
            setRevisionsCache((prev) =>
              prev.fileId === targetLink.fileId
                ? {
                    ...prev,
                    items: prev.items.map((item) =>
                      item.id === revision.id ? { ...item, keepForever: true } : item,
                    ),
                  }
                : prev,
            );
          }
          // Load restored version as dirty while preserving driveLink for explicit user review & save.
          dispatch({ type: 'LOAD_DOCUMENT', doc: parsed, dirty: true });
          window.location.hash = '#/edit';
          onRestored?.();
          setNoticeMessage(strings.historyRestoredNotice);
          setLiveStatus(strings.historyRestoredNotice);
        } catch (err) {
          setNoticeMessage(null);
          const code = extractDriveErrorCode(err);
          if (code === 'FORBIDDEN') {
            setRevisionsCache((prev) => ({
              fileId: targetLink.fileId,
              items: prev.fileId === targetLink.fileId ? prev.items : [],
              error: strings.driveRevisionsErrorForbidden,
            }));
            setErrorMessage(strings.driveRevisionsErrorForbidden);
          } else {
            const msg = formatDriveError(err, strings);
            if (msg) {
              setRevisionsCache((prev) => ({
                fileId: targetLink.fileId,
                items: prev.fileId === targetLink.fileId ? prev.items : [],
                error: msg,
              }));
              setErrorMessage(msg);
            }
          }
        } finally {
          setDriveBusy(false);
        }
      })();
    },
    [
      driveEnabled,
      driveLink,
      driveBusy,
      hasOpenDoc,
      strings,
      dispatch,
      setDriveBusy,
      setDriveConnected,
      onBeforeDocumentLoad,
      onBeforeDriveRevisionRestore,
      setErrorMessage,
      setNoticeMessage,
      setLiveStatus,
    ],
  );

  return {
    driveRevisions,
    driveRevisionsLoading,
    driveRevisionsError,
    clearDriveRevisionsCache,
    handleLoadDriveRevisions,
    handleRestoreDriveRevision,
  };
}
