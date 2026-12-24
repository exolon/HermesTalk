import { useId } from 'react';
import { ExternalLink } from 'lucide-react';
import type { UiStrings } from '../i18n';
import { PLAY_STORE_URL, SITE_URL } from '../links';
import { ModalDialog } from './ModalDialog';

interface NarrowScreenModalProps {
  open: boolean;
  strings: UiStrings;
  onDismiss: () => void;
}

export function NarrowScreenModal({ open, strings, onDismiss }: NarrowScreenModalProps) {
  const titleId = useId();
  if (!open) return null;

  return (
    <ModalDialog
      open={open}
      title={strings.narrowScreenTitle}
      titleId={titleId}
      closeLabel={strings.closeBtn}
      onClose={onDismiss}
      footer={
        <div className="narrow-modal-foot-stack">
          <div className="narrow-modal-actions">
            <a
              href={PLAY_STORE_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="btn btn-primary"
              style={{ textDecoration: 'none' }}
            >
              <span>{strings.narrowScreenOpenPlay}</span>
              <ExternalLink size={13} aria-hidden="true" />
            </a>
            <button type="button" className="btn" onClick={onDismiss}>
              {strings.narrowScreenContinue}
            </button>
          </div>
          <a
            href={SITE_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="sidebar-site-link"
          >
            hermes-talk.gr
          </a>
        </div>
      }
    >
      <p style={{ margin: 0, lineHeight: 1.55 }}>{strings.narrowScreenBody}</p>
    </ModalDialog>
  );
}
