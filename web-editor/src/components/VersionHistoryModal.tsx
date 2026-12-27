import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { AlertCircle, Cloud, History, Pin, RefreshCw, RotateCcw, Trash2 } from 'lucide-react';
import type { DriveRevisionMetadata } from '../drive/driveTypes';
import type { UiLocale, UiStrings } from '../i18n';
import type { SnapshotReason, SnapshotSummary } from '../storage/snapshotStore';
import { ModalDialog } from './ModalDialog';

export type VersionHistoryTabId = 'local' | 'drive';

interface VersionHistoryModalProps {
  open: boolean;
  snapshots: SnapshotSummary[];
  loading: boolean;
  busy: boolean;
  locale: UiLocale;
  strings: UiStrings;
  onClose: () => void;
  onRestoreSnapshot: (snapshotId: string) => void;
  onClearHistory: () => void;
  driveEnabled?: boolean;
  hasDriveLink?: boolean;
  headRevisionId?: string | null;
  driveRevisions?: DriveRevisionMetadata[];
  driveRevisionsLoading?: boolean;
  driveRevisionsError?: string | null;
  onLoadDriveRevisions?: () => void;
  onRestoreDriveRevision?: (revision: DriveRevisionMetadata) => void;
  initialTab?: VersionHistoryTabId;
}

function formatTimestamp(ts: number, locale: UiLocale): string {
  if (!Number.isFinite(ts)) return '';
  try {
    return new Intl.DateTimeFormat(locale === 'el' ? 'el-GR' : 'en-US', {
      dateStyle: 'short',
      timeStyle: 'short',
    }).format(new Date(ts));
  } catch {
    return new Date(ts).toISOString();
  }
}

function formatByteSize(rawSize?: string): string | null {
  if (!rawSize) return null;
  const bytes = Number(rawSize);
  if (!Number.isFinite(bytes) || bytes < 0) return null;
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb < 10 ? kb.toFixed(1) : Math.round(kb)} KB`;
  const mb = kb / 1024;
  return `${mb.toFixed(1)} MB`;
}

function getReasonLabel(reason: SnapshotReason, strings: UiStrings): string {
  switch (reason) {
    case 'on-open':
      return strings.historyReasonOnOpen;
    case 'pre-delete':
      return strings.historyReasonPreDelete;
    case 'pre-resize':
      return strings.historyReasonPreResize;
    case 'pre-replace':
      return strings.historyReasonPreReplace;
    case 'pre-drive-reload':
      return strings.historyReasonPreDriveReload;
    case 'pre-restore':
      return strings.historyReasonPreRestore;
    case 'periodic':
      return strings.historyReasonPeriodic;
  }
}

export function VersionHistoryModal({
  open,
  snapshots,
  loading,
  busy,
  locale,
  strings,
  onClose,
  onRestoreSnapshot,
  onClearHistory,
  driveEnabled = false,
  hasDriveLink = false,
  headRevisionId = null,
  driveRevisions = [],
  driveRevisionsLoading = false,
  driveRevisionsError = null,
  onLoadDriveRevisions,
  onRestoreDriveRevision,
  initialTab = 'local',
}: VersionHistoryModalProps) {
  const titleId = useId();
  const localTabId = useId();
  const driveTabId = useId();
  const showDriveTab = driveEnabled && hasDriveLink;

  const [activeTab, setActiveTab] = useState<VersionHistoryTabId>(
    initialTab === 'drive' && showDriveTab ? 'drive' : 'local',
  );
  const tabRefs = useRef<Array<HTMLButtonElement | null>>([]);
  const driveFetchedRef = useRef(false);

  const effectiveTab: VersionHistoryTabId =
    activeTab === 'drive' && showDriveTab ? 'drive' : 'local';

  const handleClose = () => {
    driveFetchedRef.current = false;
    setActiveTab('local');
    onClose();
  };

  useEffect(() => {
    if (!open) {
      driveFetchedRef.current = false;
      return;
    }
    if (effectiveTab === 'drive' && !driveFetchedRef.current) {
      driveFetchedRef.current = true;
      onLoadDriveRevisions?.();
    }
  }, [open, effectiveTab, onLoadDriveRevisions]);

  const tabs: Array<{ id: VersionHistoryTabId; domId: string; label: string }> = showDriveTab
    ? [
        { id: 'local', domId: localTabId, label: strings.historyLocalTab },
        { id: 'drive', domId: driveTabId, label: strings.historyDriveTab },
      ]
    : [{ id: 'local', domId: localTabId, label: strings.historyLocalTab }];

  const selectTab = (nextId: VersionHistoryTabId) => {
    setActiveTab(nextId);
  };

  const handleTabKeyDown = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
    if (tabs.length <= 1) return;
    let nextIndex: number | null = null;
    if (event.key === 'ArrowRight') {
      nextIndex = (index + 1) % tabs.length;
    } else if (event.key === 'ArrowLeft') {
      nextIndex = (index - 1 + tabs.length) % tabs.length;
    } else if (event.key === 'Home') {
      nextIndex = 0;
    } else if (event.key === 'End') {
      nextIndex = tabs.length - 1;
    }
    if (nextIndex !== null) {
      event.preventDefault();
      const target = tabs[nextIndex]!;
      selectTab(target.id);
      tabRefs.current[nextIndex]?.focus();
    }
  };

  return (
    <ModalDialog
      open={open}
      title={strings.historyModalTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      className="version-history-dialog"
      onClose={handleClose}
      footer={
        effectiveTab === 'local' ? (
          <div className="file-info-foot">
            <button
              type="button"
              className="btn btn-sm"
              disabled={busy || loading || snapshots.length === 0}
              onClick={onClearHistory}
            >
              <Trash2 size={13} aria-hidden="true" />
              <span>{strings.historyClearBtn}</span>
            </button>
            <button type="button" className="btn" disabled={busy} onClick={handleClose}>
              {strings.closeBtn}
            </button>
          </div>
        ) : (
          <button type="button" className="btn" disabled={busy} onClick={handleClose}>
            {strings.closeBtn}
          </button>
        )
      }
    >
      <div className="history-tablist" role="tablist" aria-label={strings.historyTabsLabel}>
        {tabs.map((tab, index) => {
          const selected = effectiveTab === tab.id;
          return (
            <button
              key={tab.id}
              ref={(el) => {
                tabRefs.current[index] = el;
              }}
              id={tab.domId}
              type="button"
              role="tab"
              className="history-tab"
              aria-selected={selected}
              tabIndex={selected ? 0 : -1}
              onClick={() => selectTab(tab.id)}
              onKeyDown={(e) => handleTabKeyDown(e, index)}
            >
              {tab.id === 'drive' ? (
                <Cloud size={14} aria-hidden="true" />
              ) : (
                <History size={14} aria-hidden="true" />
              )}
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      <div
        role="tabpanel"
        aria-labelledby={localTabId}
        hidden={effectiveTab !== 'local'}
        tabIndex={effectiveTab === 'local' && snapshots.length === 0 ? 0 : undefined}
      >
        <div className="history-panel-inner">
          <p className="history-intro">{strings.historyLocalIntro}</p>

          {loading ? (
            <div className="history-empty">{strings.historyLoading}</div>
          ) : snapshots.length === 0 ? (
            <div className="history-empty">{strings.historyEmptyLocal}</div>
          ) : (
            <ul className="history-list">
              {snapshots.map((snap) => (
                <li key={snap.id} className="history-row">
                  <div className="history-row-main">
                    <div className="history-row-top">
                      <span className="history-row-time">
                        {formatTimestamp(snap.createdAt, locale)}
                      </span>
                      <span
                        className={`history-reason-badge${snap.pinned ? ' is-pinned' : ''}`}
                      >
                        {snap.pinned && <Pin size={11} aria-hidden="true" />}
                        <span>{getReasonLabel(snap.reason, strings)}</span>
                      </span>
                    </div>
                    <div className="history-row-sub">
                      <span className="history-row-title">{snap.title}</span>
                      <span aria-hidden="true">·</span>
                      <span>{strings.historyItemCounts(snap.boardCount, snap.tileCount)}</span>
                    </div>
                  </div>
                  <button
                    type="button"
                    className="btn btn-sm history-restore-btn"
                    disabled={busy}
                    onClick={() => onRestoreSnapshot(snap.id)}
                  >
                    <RotateCcw size={13} aria-hidden="true" />
                    <span>{strings.historyRestoreBtn}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>

      {showDriveTab && (
        <div
          role="tabpanel"
          aria-labelledby={driveTabId}
          hidden={effectiveTab !== 'drive'}
          tabIndex={effectiveTab === 'drive' && driveRevisions.length === 0 ? 0 : undefined}
        >
          <div className="history-panel-inner">
            <p className="history-intro">{strings.historyDriveIntro}</p>

            {driveRevisionsLoading ? (
              <div className="history-empty">{strings.historyDriveLoading}</div>
            ) : driveRevisionsError ? (
              <div className="history-error-box" role="alert">
                <AlertCircle size={15} aria-hidden="true" style={{ flexShrink: 0 }} />
                <span>{driveRevisionsError}</span>
                {onLoadDriveRevisions && (
                  <button
                    type="button"
                    className="btn btn-sm"
                    disabled={busy}
                    onClick={onLoadDriveRevisions}
                  >
                    <RefreshCw size={12} aria-hidden="true" />
                    <span>{strings.historyDriveRetryBtn}</span>
                  </button>
                )}
              </div>
            ) : driveRevisions.length === 0 ? (
              <div className="history-empty">{strings.historyDriveEmpty}</div>
            ) : (
              <ul className="history-list">
                {driveRevisions.map((rev) => {
                  const latestRemoteId = driveRevisions[0]?.id ?? headRevisionId;
                  const isCurrent = latestRemoteId !== null && rev.id === latestRemoteId;
                  const author = rev.lastModifyingUser?.displayName?.trim() || null;
                  const sizeText = formatByteSize(rev.size);
                  const ts = Date.parse(rev.modifiedTime);

                  return (
                    <li key={rev.id} className="history-row">
                      <div className="history-row-main">
                        <div className="history-row-top">
                          <span className="history-row-time">
                            {Number.isNaN(ts) ? rev.modifiedTime : formatTimestamp(ts, locale)}
                          </span>
                          {isCurrent && (
                            <span className="history-current-badge">
                              {strings.historyDriveCurrentBadge}
                            </span>
                          )}
                          {rev.keepForever && (
                            <span className="history-reason-badge is-pinned">
                              <Pin size={11} aria-hidden="true" />
                              <span>{strings.historyDrivePinnedBadge}</span>
                            </span>
                          )}
                        </div>
                        {(author || sizeText) && (
                          <div className="history-row-sub">
                            {author && <span className="history-row-title">{author}</span>}
                            {author && sizeText && <span aria-hidden="true">·</span>}
                            {sizeText && <span>{sizeText}</span>}
                          </div>
                        )}
                      </div>
                      {onRestoreDriveRevision && (
                        <button
                          type="button"
                          className="btn btn-sm history-restore-btn"
                          disabled={busy}
                          onClick={() => onRestoreDriveRevision(rev)}
                        >
                          <RotateCcw size={13} aria-hidden="true" />
                          <span>{strings.historyRestoreBtn}</span>
                        </button>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        </div>
      )}
    </ModalDialog>
  );
}
