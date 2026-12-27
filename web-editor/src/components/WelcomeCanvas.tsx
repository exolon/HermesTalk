import { Cloud, FolderOpen, History, Plus, RotateCcw, Trash2 } from 'lucide-react';
import type { UiLocale, UiStrings } from '../i18n';
import { APP_VERSION, PLAY_STORE_URL, PRIVACY_POLICY_URL, SITE_URL } from '../links';
import type { DraftSummary } from '../storage/draftStore';

interface WelcomeCanvasProps {
  strings: UiStrings;
  locale: UiLocale;
  draft: DraftSummary | null;
  onOpenFileClick: () => void;
  onNewBoardClick: () => void;
  onContinueDraft: () => void;
  onClearDraft: () => void;
  driveEnabled?: boolean;
  driveBusy?: boolean;
  onOpenDriveClick?: () => void;
  hasLocalHistory?: boolean;
  onOpenLocalHistory?: () => void;
}

function formatDraftTime(ts: number, locale: UiLocale): string {
  try {
    return new Intl.DateTimeFormat(locale === 'el' ? 'el-GR' : 'en-US', {
      dateStyle: 'short',
      timeStyle: 'short',
    }).format(new Date(ts));
  } catch {
    return '';
  }
}

export function WelcomeCanvas({
  strings,
  locale,
  draft,
  onOpenFileClick,
  onNewBoardClick,
  onContinueDraft,
  onClearDraft,
  driveEnabled = false,
  driveBusy = false,
  onOpenDriveClick,
  hasLocalHistory = false,
  onOpenLocalHistory,
}: WelcomeCanvasProps) {
  return (
    <main id="main-content" className="welcome-canvas" tabIndex={-1}>
      <section className="welcome-card" aria-labelledby="welcome-heading">
        <img
          src="./hermestalk-icon.png"
          alt=""
          width={52}
          height={52}
          className="welcome-app-icon"
        />

        <h1 id="welcome-heading">{strings.welcomeTitle}</h1>
        <p className="welcome-subtitle">
          {driveEnabled ? strings.welcomeSubtitleWithDrive : strings.welcomeSubtitle}
        </p>

        <div className="welcome-actions">
          <button type="button" className="btn btn-primary btn-lg" onClick={onOpenFileClick}>
            <FolderOpen size={17} aria-hidden="true" />
            {strings.openObzObfBtn}
          </button>
          <button type="button" className="btn btn-lg" onClick={onNewBoardClick}>
            <Plus size={17} aria-hidden="true" />
            {strings.newBoardBtn}
          </button>
          {driveEnabled && onOpenDriveClick && (
            <button
              type="button"
              className="btn btn-lg"
              disabled={driveBusy}
              onClick={onOpenDriveClick}
            >
              <Cloud size={17} aria-hidden="true" />
              {strings.driveOpenBtn}
            </button>
          )}
        </div>

        <p className="welcome-formats-hint">{strings.welcomeFormatsHint}</p>

        {hasLocalHistory && onOpenLocalHistory && (
          <button
            type="button"
            className="btn btn-sm welcome-history-btn"
            onClick={onOpenLocalHistory}
          >
            <History size={14} aria-hidden="true" />
            <span>{strings.welcomeRestoreLocalHistoryBtn}</span>
          </button>
        )}

        {draft && (
          <div className="welcome-draft">
            <div className="welcome-draft-meta">
              <span className="welcome-draft-title">{draft.title}</span>
              <span className="welcome-draft-time">
                {strings.draftSavedAt(formatDraftTime(draft.savedAt, locale))}
              </span>
            </div>
            <div className="welcome-draft-btns">
              <button type="button" className="btn btn-sm btn-primary" onClick={onContinueDraft}>
                <RotateCcw size={14} aria-hidden="true" />
                {strings.continueDraftBtn}
              </button>
              <button type="button" className="btn btn-sm" onClick={onClearDraft}>
                <Trash2 size={14} aria-hidden="true" />
                {strings.clearDraftBtn}
              </button>
            </div>
          </div>
        )}

        <div className="welcome-links">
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
          <span aria-hidden="true">·</span>
          <a
            href={PRIVACY_POLICY_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="sidebar-site-link"
          >
            {strings.privacyPolicyLabel}
          </a>
          <span aria-hidden="true">·</span>
          <span>{APP_VERSION}</span>
        </div>
      </section>
    </main>
  );
}
