import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { StatusBadge } from './StatusBadge';

describe('StatusBadge Component', () => {
  it('renders APPROVED badge with appropriate label and class', () => {
    render(<StatusBadge status="APPROVED" />);
    const badge = screen.getByText('APPROVED');
    expect(badge).toBeDefined();
    expect(badge.className).toContain('badge');
  });

  it('renders REJECTED badge with appropriate label and class', () => {
    render(<StatusBadge status="REJECTED" />);
    const badge = screen.getByText('REJECTED');
    expect(badge).toBeDefined();
    expect(badge.className).toContain('badge');
  });

  it('renders DRAFT badge with appropriate label and class', () => {
    render(<StatusBadge status="DRAFT" />);
    const badge = screen.getByText('DRAFT');
    expect(badge).toBeDefined();
    expect(badge.className).toContain('badge');
  });

  it('renders SUSPENDED vendor status badge', () => {
    render(<StatusBadge status="SUSPENDED" />);
    const badge = screen.getByText('SUSPENDED');
    expect(badge).toBeDefined();
    expect(badge.className).toContain('badge');
  });

  it('renders UNKNOWN fallback for undefined status gracefully', () => {
    render(<StatusBadge status="CUSTOM_NEW" />);
    const badge = screen.getByText('CUSTOM NEW');
    expect(badge).toBeDefined();
  });
});
