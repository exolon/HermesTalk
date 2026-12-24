import { useId } from 'react';
import { ModalDialog } from './ModalDialog';

export interface ConfirmDialogRequest {
  title: string;
  body: string;
  confirmLabel: string;
  cancelLabel: string;
  danger?: boolean;
  secondaryLabel?: string;
  onSecondary?: () => void;
  onConfirm: () => void;
}

interface ConfirmModalProps {
  request: ConfirmDialogRequest | null;
  closeLabel: string;
  onClose: () => void;
}

export function ConfirmModal({ request, closeLabel, onClose }: ConfirmModalProps) {
  const titleId = useId();
  if (!request) return null;

  return (
    <ModalDialog
      open
      title={request.title}
      titleId={titleId}
      closeLabel={closeLabel}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn" autoFocus onClick={onClose}>
            {request.cancelLabel}
          </button>
          {request.secondaryLabel && request.onSecondary && (
            <button
              type="button"
              className="btn"
              onClick={() => {
                request.onSecondary?.();
              }}
            >
              {request.secondaryLabel}
            </button>
          )}
          <button
            type="button"
            className={request.danger ? 'btn btn-danger' : 'btn btn-primary'}
            onClick={() => {
              request.onConfirm();
              onClose();
            }}
          >
            {request.confirmLabel}
          </button>
        </>
      }
    >
      <p style={{ margin: 0 }}>{request.body}</p>
    </ModalDialog>
  );
}
