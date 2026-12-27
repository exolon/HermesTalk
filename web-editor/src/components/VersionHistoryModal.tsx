import { useId, useRef, useState, type KeyboardEvent } from 'react';
import { History, Pin, RotateCcw, Trash2 } from 'lucide-react';
import type { UiLocale, UiStrings } from '../i18n';
import type { SnapshotReason, SnapshotSummary } from '../storage/snapshotStore';
import { ModalDialog } from './ModalDialog';

export type VersionHistoryTabId = 'local';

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
}

function formatSnapshotTime(ts: number, locale: UiLocale): string {
  try {
    return new Intl.DateTimeFormat(locale === 'el' ? 'el-GR' : 'en-US', {
      dateStyle: 'short',
      timeStyle: 'short',
    }).format(new Date(ts));
  } catch {
    return new Date(ts).toISOString();
  }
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
}: VersionHistoryModalProps) {
  const titleId = useId();
  const localTabId = useId();
  const [activeTab, setActiveTab] = useState<VersionHistoryTabId>('local');
  const tabRefs = useRef<Array<HTMLButtonElement | null>>([]);

  // Structured as an extensible tab list so Drive Version History can plug in right beside Local.
  const tabs: Array<{ id: VersionHistoryTabId; domId: string; label: string }> = [
    { id: 'local', domId: localTabId, label: strings.historyLocalTab },
  ];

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
      setActiveTab(target.id);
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
      onClose={onClose}
      footer={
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
          <button type="button" className="btn" disabled={busy} onClick={onClose}>
            {strings.closeBtn}
          </button>
        </div>
      }
    >
      <div className="history-tablist" role="tablist" aria-label={strings.historyTabsLabel}>
        {tabs.map((tab, index) => {
          const selected = activeTab === tab.id;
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
              onClick={() => setActiveTab(tab.id)}
              onKeyDown={(e) => handleTabKeyDown(e, index)}
            >
              <History size={14} aria-hidden="true" />
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      <div
        role="tabpanel"
        aria-labelledby={localTabId}
        hidden={activeTab !== 'local'}
        tabIndex={activeTab === 'local' && snapshots.length === 0 ? 0 : undefined}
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
                        {formatSnapshotTime(snap.createdAt, locale)}
                      </span>
                      <span className="history-reason-badge">
                        {getReasonLabel(snap.reason, strings)}
                      </span>
                      {snap.pinned && (
                        <span className="history-pinned-badge">
                          <Pin size={11} aria-hidden="true" />
                          <span>{strings.historyPinnedBadge}</span>
                        </span>
                      )}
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
    </ModalDialog>
  );
}
