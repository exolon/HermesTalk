import { useId, useMemo } from 'react';
import { inspectObzDocument } from '../codec/obzCodec';
import type { ObzDocument } from '../codec/types';
import type { UiStrings } from '../i18n';
import {
  APP_GIT_SHA,
  APP_VERSION,
  PLAY_STORE_URL,
  PRIVACY_POLICY_URL,
  SITE_URL,
  SOURCE_CODE_URL,
} from '../links';
import { ARASAAC_SITE_URL } from '../media/arasaac';
import { ModalDialog } from './ModalDialog';

interface FileInfoModalProps {
  open: boolean;
  doc: ObzDocument | null;
  strings: UiStrings;
  onClose: () => void;
}

export function FileInfoModal({ open, doc, strings, onClose }: FileInfoModalProps) {
  const titleId = useId();
  const summary = useMemo(() => (open && doc ? inspectObzDocument(doc) : null), [open, doc]);

  if (!open || !summary) return null;

  return (
    <ModalDialog
      open={open}
      title={strings.fileInfoTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={onClose}
      footer={
        <div className="file-info-foot">
          <div className="quiet-links">
            <span>
              {APP_VERSION} ({APP_GIT_SHA})
            </span>
            <span aria-hidden="true">·</span>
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
          </div>
          <button type="button" className="btn" onClick={onClose}>
            {strings.closeBtn}
          </button>
        </div>
      }
    >
      <div style={{ fontSize: 12.5, color: 'var(--ink-muted)' }}>
        <strong style={{ color: 'var(--ink)' }}>{summary.sourceFileName}</strong> ·{' '}
        {summary.sourceKind.toUpperCase()} · {summary.locale}
      </div>

      <dl className="info-stats-grid">
        <div className="info-stat">
          <dt>{strings.statBoards}</dt>
          <dd>{summary.boardCount}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.statTiles}</dt>
          <dd>{summary.tileCount}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.statHidden}</dt>
          <dd>{summary.hiddenTileCount}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.statImages}</dt>
          <dd>{summary.imageEntryCount}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.statSounds}</dt>
          <dd>{summary.soundEntryCount}</dd>
        </div>
        <div className="info-stat">
          <dt>{strings.statDrawables}</dt>
          <dd>{summary.virtualDrawableCount}</dd>
        </div>
      </dl>

      {summary.extraEntryCount > 0 && (
        <div className="field-hint">
          {strings.statExtraEntries}: {summary.extraEntryCount}
        </div>
      )}

      <div className="field">
        <span className="field-label">
          {strings.extensionsHeading} ({summary.extensionKeysDetected.length})
        </span>
        {summary.extensionKeysDetected.length === 0 ? (
          <p className="field-hint">{strings.noExtensionsFound}</p>
        ) : (
          <ul className="ext-chips">
            {summary.extensionKeysDetected.map((key) => (
              <li key={key} className="ext-chip">
                {key}
              </li>
            ))}
          </ul>
        )}
      </div>

      <hr className="inspector-divider" />

      <div className="info-about-section">
        <div className="field">
          <span className="field-label">
            {strings.aboutHeading} · {strings.aboutReleaseNoteTitle}
          </span>
          <p className="field-hint">{strings.aboutReleaseNoteBody}</p>
        </div>

        <div className="field">
          <span className="field-label">{strings.aboutCreditsHeading}</span>
          <p className="field-hint" style={{ marginBottom: 8 }}>
            {strings.aboutSourceCodePrefix}
            <a
              href={SOURCE_CODE_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="sidebar-site-link"
            >
              {strings.aboutSourceCodeLinkLabel}
            </a>
            {strings.aboutSourceCodeSuffix}
          </p>
          <div className="arasaac-credit-block">
            <div className="arasaac-logo-plate">
              <img
                src="./attribution/logo_ARASAAC.png"
                alt={strings.aboutArasaacLogoAlt}
                width={180}
                height={43}
              />
            </div>
            <p className="field-hint">
              {strings.aboutArasaacCreditPrefix}
              <a
                href={ARASAAC_SITE_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="sidebar-site-link"
              >
                {ARASAAC_SITE_URL}
              </a>
              {strings.aboutArasaacCreditSuffix}
            </p>
          </div>
          <p className="field-hint" style={{ marginTop: 8 }}>
            {strings.aboutProcessorsCreditPrefix}
            <a
              href="https://github.com/AACTools/AACProcessors-nodejs"
              target="_blank"
              rel="noopener noreferrer"
              className="sidebar-site-link"
            >
              @willwade/aac-processors
            </a>
            {strings.aboutProcessorsCreditSuffix}
          </p>
        </div>
      </div>
    </ModalDialog>
  );
}
