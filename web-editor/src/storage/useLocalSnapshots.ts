import { useCallback, useEffect, useRef, useState, type Dispatch } from 'react';
import type { ObzDocument } from '../codec/types';
import type { ConfirmDialogRequest } from '../components/ConfirmModal';
import type { DriveFileLink } from '../drive/driveTypes';
import type { UiStrings } from '../i18n';
import type { WorkspaceAction } from '../state/workspaceTypes';
import {
  clearSnapshotHistory,
  listSnapshots,
  loadSnapshotById,
  saveSnapshot,
  type SnapshotReason,
  type SnapshotSummary,
} from './snapshotStore';

export const PERIODIC_SNAPSHOT_INTERVAL_MS = 15 * 60 * 1000;

interface UseLocalSnapshotsParams {
  doc: ObzDocument | null;
  activeBoardId: string | null;
  dirty: boolean;
  driveLink: DriveFileLink | null;
  strings: UiStrings;
  dispatch: Dispatch<WorkspaceAction>;
  setNoticeMessage: (message: string | null) => void;
  setErrorMessage: (message: string | null) => void;
  setLiveStatus: (status: string) => void;
  setConfirmRequest: (request: ConfirmDialogRequest | null) => void;
}

export interface UseLocalSnapshotsResult {
  historyOpen: boolean;
  snapshots: SnapshotSummary[];
  historyLoading: boolean;
  historyBusy: boolean;
  captureSnapshot: (
    targetDoc: ObzDocument,
    targetActiveBoardId: string | null,
    reason: SnapshotReason,
    targetDriveLink?: DriveFileLink | null,
  ) => void;
  captureCurrentSnapshot: (reason: SnapshotReason) => void;
  ensureOnOpenSnapshotIfEmpty: (
    targetDoc: ObzDocument,
    targetActiveBoardId: string | null,
    targetDriveLink: DriveFileLink | null,
  ) => void;
  openHistoryModal: () => void;
  closeHistoryModal: () => void;
  restoreSnapshot: (snapshotId: string) => void;
  requestClearHistory: () => void;
}

export function useLocalSnapshots({
  doc,
  activeBoardId,
  dirty,
  driveLink,
  strings,
  dispatch,
  setNoticeMessage,
  setErrorMessage,
  setLiveStatus,
  setConfirmRequest,
}: UseLocalSnapshotsParams): UseLocalSnapshotsResult {
  const [historyOpen, setHistoryOpen] = useState(false);
  const [snapshots, setSnapshots] = useState<SnapshotSummary[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyBusy, setHistoryBusy] = useState(false);

  const queueRef = useRef<Promise<unknown>>(Promise.resolve());
  const historyOpenRef = useRef(false);
  const latestRef = useRef({ doc, activeBoardId, dirty, driveLink });

  useEffect(() => {
    historyOpenRef.current = historyOpen;
  }, [historyOpen]);

  useEffect(() => {
    latestRef.current = { doc, activeBoardId, dirty, driveLink };
  }, [doc, activeBoardId, dirty, driveLink]);

  const enqueue = useCallback(<T,>(task: () => Promise<T>): Promise<T | null> => {
    const next = queueRef.current.then(
      () => task(),
      () => task(),
    );
    queueRef.current = next.catch(() => undefined);
    return next.catch(() => null);
  }, []);

  const refreshList = useCallback(async () => {
    try {
      const list = await listSnapshots();
      setSnapshots(list);
    } catch {
      // Ignore storage read failure
    }
  }, []);

  const captureSnapshot = useCallback(
    (
      targetDoc: ObzDocument,
      targetActiveBoardId: string | null,
      reason: SnapshotReason,
      targetDriveLink: DriveFileLink | null = null,
    ) => {
      void enqueue(async () => {
        await saveSnapshot({
          doc: targetDoc,
          activeBoardId: targetActiveBoardId,
          reason,
          pinned: reason === 'on-open',
          driveLink: targetDriveLink,
        });
        if (historyOpenRef.current) {
          await refreshList();
        }
      });
    },
    [enqueue, refreshList],
  );

  const captureCurrentSnapshot = useCallback(
    (reason: SnapshotReason) => {
      const current = latestRef.current;
      if (!current.doc) return;
      captureSnapshot(current.doc, current.activeBoardId, reason, current.driveLink);
    },
    [captureSnapshot],
  );

  const ensureOnOpenSnapshotIfEmpty = useCallback(
    (
      targetDoc: ObzDocument,
      targetActiveBoardId: string | null,
      targetDriveLink: DriveFileLink | null,
    ) => {
      void enqueue(async () => {
        const existing = await listSnapshots();
        if (existing.length > 0) return;
        await saveSnapshot({
          doc: targetDoc,
          activeBoardId: targetActiveBoardId,
          reason: 'on-open',
          pinned: true,
          driveLink: targetDriveLink,
        });
      });
    },
    [enqueue],
  );

  // Periodic 15-minute checkpoint ONLY while a document is open and dirty.
  const periodicActive = doc !== null && dirty;
  useEffect(() => {
    if (!periodicActive) return;
    const timer = window.setInterval(() => {
      const current = latestRef.current;
      if (!current.doc || !current.dirty) return;
      captureSnapshot(current.doc, current.activeBoardId, 'periodic', current.driveLink);
    }, PERIODIC_SNAPSHOT_INTERVAL_MS);

    return () => window.clearInterval(timer);
  }, [periodicActive, captureSnapshot]);

  const openHistoryModal = useCallback(() => {
    setHistoryOpen(true);
    setHistoryLoading(true);
    void enqueue(async () => {
      try {
        const list = await listSnapshots();
        setSnapshots(list);
      } finally {
        setHistoryLoading(false);
      }
    });
  }, [enqueue]);

  const closeHistoryModal = useCallback(() => {
    setHistoryOpen(false);
  }, []);

  const restoreSnapshot = useCallback(
    (snapshotId: string) => {
      if (historyBusy) return;
      setHistoryBusy(true);
      setErrorMessage(null);

      void enqueue(async () => {
        try {
          const current = latestRef.current;
          if (current.doc) {
            await saveSnapshot({
              doc: current.doc,
              activeBoardId: current.activeBoardId,
              reason: 'pre-restore',
              pinned: false,
              driveLink: current.driveLink,
            });
          }

          const restored = await loadSnapshotById(snapshotId);
          if (!restored) {
            setErrorMessage(strings.historyRestoreError);
            return;
          }

          // Load restored board as dirty while preserving any existing Drive file link.
          dispatch({
            type: 'LOAD_DOCUMENT',
            doc: restored.doc,
            activeBoardId: restored.activeBoardId,
            dirty: true,
          });
          setHistoryOpen(false);
          setNoticeMessage(strings.historyRestoredNotice);
          setLiveStatus(strings.historyRestoredNotice);
        } catch {
          setErrorMessage(strings.historyRestoreError);
        } finally {
          setHistoryBusy(false);
        }
      });
    },
    [
      historyBusy,
      enqueue,
      dispatch,
      strings,
      setErrorMessage,
      setNoticeMessage,
      setLiveStatus,
    ],
  );

  const requestClearHistory = useCallback(() => {
    if (historyBusy) return;
    setConfirmRequest({
      title: strings.historyClearConfirmTitle,
      body: strings.historyClearConfirmBody,
      confirmLabel: strings.historyClearConfirmAction,
      cancelLabel: strings.cancelBtn,
      danger: true,
      onConfirm: () => {
        setHistoryBusy(true);
        void enqueue(async () => {
          try {
            await clearSnapshotHistory();
            setSnapshots([]);
            setNoticeMessage(strings.historyClearedNotice);
            setLiveStatus(strings.historyClearedNotice);
          } finally {
            setHistoryBusy(false);
          }
        });
      },
    });
  }, [historyBusy, enqueue, strings, setConfirmRequest, setNoticeMessage, setLiveStatus]);

  return {
    historyOpen,
    snapshots,
    historyLoading,
    historyBusy,
    captureSnapshot,
    captureCurrentSnapshot,
    ensureOnOpenSnapshotIfEmpty,
    openHistoryModal,
    closeHistoryModal,
    restoreSnapshot,
    requestClearHistory,
  };
}
