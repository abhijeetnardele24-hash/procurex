import React, { useEffect, useId, useRef } from 'react';
import { X } from 'lucide-react';

export interface ModalDialogProps {
  isOpen: boolean;
  title: string;
  subtitle?: string;
  onClose: () => void;
  children: React.ReactNode;
  footer?: React.ReactNode;
  maxWidth?: string;
  closeDisabled?: boolean;
  titleClassName?: string;
}

/**
 * Accessible Warm Precision Liquid Glass modal dialog with Escape handling,
 * backdrop click dismissal, initial focus, and focus restoration.
 */
export const ModalDialog: React.FC<ModalDialogProps> = ({
  isOpen,
  title,
  subtitle,
  onClose,
  children,
  footer,
  maxWidth = '560px',
  closeDisabled = false,
  titleClassName = '',
}) => {
  const titleId = useId();
  const cardRef = useRef<HTMLDivElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!isOpen) return;

    previousFocusRef.current = document.activeElement as HTMLElement | null;

    const focusTimer = window.setTimeout(() => {
      const container = cardRef.current;
      if (!container) return;
      const firstFocusable = container.querySelector<HTMLElement>(
        'input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), button:not([disabled]), [tabindex]:not([tabindex="-1"])'
      );
      if (firstFocusable) {
        firstFocusable.focus();
      } else {
        container.focus();
      }
    }, 0);

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !closeDisabled) {
        e.preventDefault();
        onClose();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.clearTimeout(focusTimer);
      window.removeEventListener('keydown', handleKeyDown);
      if (previousFocusRef.current && typeof previousFocusRef.current.focus === 'function') {
        previousFocusRef.current.focus();
      }
    };
  }, [isOpen, onClose, closeDisabled]);

  if (!isOpen) return null;

  return (
    <div
      className="modal-backdrop-px"
      role="presentation"
      onClick={(e) => {
        if (e.target === e.currentTarget && !closeDisabled) {
          onClose();
        }
      }}
    >
      <div
        ref={cardRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className="modal-card-px"
        style={{ maxWidth, maxHeight: '90vh', overflowY: 'auto' }}
      >
        <div className="modal-header-px d-flex align-items-start justify-content-between gap-3 border-bottom pb-3">
          <div>
            <h2 id={titleId} className={`modal-title-px h5 mb-0 ${titleClassName}`}>
              {title}
            </h2>
            {subtitle && <p className="text-muted small mb-0 mt-1">{subtitle}</p>}
          </div>
          <button
            type="button"
            className="btn-px btn-px-ghost btn-px-sm p-1"
            onClick={onClose}
            disabled={closeDisabled}
            aria-label="Close dialog"
            style={{ minWidth: '32px', height: '32px' }}
          >
            <X size={18} />
          </button>
        </div>

        <div className="py-2">{children}</div>

        {footer && (
          <div className="d-flex justify-content-end gap-2 pt-3 mt-3 border-top">
            {footer}
          </div>
        )}
      </div>
    </div>
  );
};

export interface ConfirmDialogProps {
  isOpen: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  variant?: 'primary' | 'danger' | 'success';
  isConfirming?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export const ConfirmDialog: React.FC<ConfirmDialogProps> = ({
  isOpen,
  title,
  message,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  variant = 'primary',
  isConfirming = false,
  onConfirm,
  onCancel,
}) => {
  const variantClass =
    variant === 'danger'
      ? 'btn-px-danger'
      : variant === 'success'
      ? 'btn-px-success'
      : 'btn-px-primary';

  return (
    <ModalDialog
      isOpen={isOpen}
      title={title}
      onClose={onCancel}
      closeDisabled={isConfirming}
      maxWidth="460px"
      footer={
        <>
          <button
            type="button"
            className="btn-px btn-px-sm btn-px-secondary"
            onClick={onCancel}
            disabled={isConfirming}
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            className={`btn-px btn-px-sm ${variantClass}`}
            onClick={onConfirm}
            disabled={isConfirming}
          >
            {isConfirming ? 'Processing...' : confirmLabel}
          </button>
        </>
      }
    >
      <p className="mb-0 text-dark" style={{ fontSize: '0.925rem', lineHeight: 1.5 }}>
        {message}
      </p>
    </ModalDialog>
  );
};
