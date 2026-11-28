import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmDialog, ModalDialog } from './ModalDialog';

describe('ModalDialog & ConfirmDialog', () => {
  it('renders dialog semantics, handles Escape key, and respects closeDisabled', () => {
    const onClose = vi.fn();
    const { rerender } = render(
      <ModalDialog
        isOpen={true}
        title="Invite Supplier"
        subtitle="Select approved organizations"
        onClose={onClose}
      >
        <input aria-label="Vendor search" />
      </ModalDialog>,
    );

    const dialog = screen.getByRole('dialog');
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(screen.getByText('Invite Supplier')).toBeDefined();
    expect(screen.getByText('Select approved organizations')).toBeDefined();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);

    rerender(
      <ModalDialog
        isOpen={true}
        title="Invite Supplier"
        onClose={onClose}
        closeDisabled={true}
      >
        <div>Busy</div>
      </ModalDialog>,
    );

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('does not render when closed and handles ConfirmDialog actions', () => {
    const onConfirm = vi.fn();
    const onCancel = vi.fn();

    const { rerender } = render(
      <ConfirmDialog
        isOpen={false}
        title="Submit Sealed Bid"
        message="Freeze commercial pricing?"
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    expect(screen.queryByRole('dialog')).toBeNull();

    rerender(
      <ConfirmDialog
        isOpen={true}
        title="Submit Sealed Bid"
        message="Freeze commercial pricing?"
        confirmLabel="Submit Sealed Bid"
        isConfirming={false}
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Submit Sealed Bid' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(onCancel).toHaveBeenCalledTimes(1);

    rerender(
      <ConfirmDialog
        isOpen={true}
        title="Submit Sealed Bid"
        message="Freeze commercial pricing?"
        isConfirming={true}
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );

    const busyBtn = screen.getByRole('button', { name: 'Processing...' }) as HTMLButtonElement;
    expect(busyBtn.disabled).toBe(true);
  });
});
