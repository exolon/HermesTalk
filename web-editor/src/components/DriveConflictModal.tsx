import { useId } from 'react';
import type { DriveConflictInfo } from '../drive/driveTypes';
import type { UiLocale, UiStrings } from '../i18n';
import { ModalDialog } from './ModalDialog';

interface DriveConflictModalProps {
  conflict: DriveConflictInfo | null;
  busy: boolean;
  locale: UiLocale;
  strings: UiStrings;
  onClose: () => void;
  onReload: () => void;
  onSaveCopy: () => void;
  onOverwrite: () => void;
}

function formatIsoTime(iso: string | null, locale: UiLocale, fallback: string): string {
  if (!iso) return fallback;
  const parsed = Date.parse(iso);
  if (Number.isNaN(parsed)) return fallback;
  try {
    return new Intl.DateTimeFormat(locale === 'el' ? 'el-GR' : 'en-US', {
      dateStyle: 'short',
      timeStyle: 'short',
    }).format(new Date(parsed));
  } catch {
    return iso;
  }
}

export function DriveConflictModal({
  conflict,
  busy,
  locale,
  strings,
  onClose,
  onReload,
  onSaveCopy,
  onOverwrite,
}: DriveConflictModalProps) {
  const titleId = useId();
  if (!conflict) return null;

  const localTime = formatIsoTime(
    conflict.localLink.modifiedTime,
    locale,
    strings.driveConflictUnknownTime,
  );
  const remoteTime = formatIsoTime(
    conflict.remoteModifiedTime,
    locale,
    strings.driveConflictUnknownTime,
  );

  return (
    <ModalDialog
      open
      title={strings.driveConflictTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn" autoFocus disabled={busy} onClick={onClose}>
            {strings.cancelBtn}
          </button>
          <button type="button" className="btn" disabled={busy} onClick={onReload}>
            {strings.driveConflictReloadBtn}
          </button>
          <button type="button" className="btn btn-primary" disabled={busy} onClick={onSaveCopy}>
            {strings.driveConflictSaveCopyBtn}
          </button>
          <button type="button" className="btn btn-danger" disabled={busy} onClick={onOverwrite}>
            {strings.driveConflictOverwriteBtn}
          </button>
        </>
      }
    >
      <p style={{ margin: 0 }}>{strings.driveConflictBody(conflict.remoteFileName)}</p>
      <dl className="info-stats-grid" style={{ marginTop: 12 }}>
        <div className="info-stat">
          <dt>{strings.driveConflictLocalTimeLabel}</dt>
          <dd style={{ fontSize: 13 }}>{localTime}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.driveConflictRemoteTimeLabel}</dt>
          <dd style={{ fontSize: 13 }}>{remoteTime}</dd>
        </div>
      </dl>
      <p className="drive-conflict-note">{strings.driveConflictVersionNote}</p>
    </ModalDialog>
  );
}
