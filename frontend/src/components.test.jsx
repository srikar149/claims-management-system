import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { ClaimForm, Documents, JourneyTracker, StatusActions, StatusBadge, journeySteps } from './components.jsx';

describe('StatusBadge', () => {
  it('renders a readable label', () => {
    render(<StatusBadge status="UNDER_REVIEW" />);
    expect(screen.getByText('Under review')).toHaveClass('badge-under_review');
  });
});

describe('ClaimForm', () => {
  it('submits the amount as a number', () => {
    const onSubmit = vi.fn();
    render(<ClaimForm onSubmit={onSubmit} onCancel={() => {}} />);
    fireEvent.change(screen.getByLabelText('Policy number'), { target: { value: 'POL-123456' } });
    fireEvent.change(screen.getByLabelText('Description'), { target: { value: 'Hail damage to the roof' } });
    fireEvent.change(screen.getByLabelText('Amount claimed (USD)'), { target: { value: '1500.25' } });
    fireEvent.submit(screen.getByRole('form', { name: 'Claim form' }));
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ policyNumber: 'POL-123456', amountClaimed: 1500.25 }));
  });
});

describe('StatusActions', () => {
  it('requires an approved amount when approving', () => {
    const onChange = vi.fn();
    render(<StatusActions actions={['APPROVED', 'REJECTED']} onChange={onChange} />);
    fireEvent.change(screen.getByPlaceholderText('Approved amount'), { target: { value: '900' } });
    fireEvent.submit(screen.getByRole('form', { name: 'Change status' }));
    expect(onChange).toHaveBeenCalledWith({ status: 'APPROVED', note: undefined, approvedAmount: 900 });
  });

  it('renders nothing when there are no actions', () => {
    const { container } = render(<StatusActions actions={[]} onChange={() => {}} />);
    expect(container).toBeEmptyDOMElement();
  });
});

describe('Documents', () => {
  const docs = [{ id: 1, fileName: 'estimate.pdf', sizeBytes: 2048, uploadedBy: 'sam' }];

  it('lists documents and downloads on click', () => {
    const onDownload = vi.fn();
    render(<Documents documents={docs} canUpload onUpload={() => {}} onDownload={onDownload} />);
    fireEvent.click(screen.getByText('estimate.pdf'));
    expect(onDownload).toHaveBeenCalledWith(docs[0]);
    expect(screen.getByText(/2.0 KB/)).toBeInTheDocument();
  });

  it('uploads the chosen file', () => {
    const onUpload = vi.fn();
    render(<Documents documents={[]} canUpload onUpload={onUpload} onDownload={() => {}} />);
    const file = new File(['%PDF'], 'photo.png', { type: 'image/png' });
    fireEvent.change(screen.getByLabelText('Attach document'), { target: { files: [file] } });
    expect(onUpload).toHaveBeenCalledWith(file);
  });

  it('hides upload on closed claims', () => {
    render(<Documents documents={[]} canUpload={false} onUpload={() => {}} onDownload={() => {}} />);
    expect(screen.queryByLabelText('Attach document')).toBeNull();
  });
});

describe('journey tracker', () => {
  it('marks earlier steps done and the current step active', () => {
    expect(journeySteps('UNDER_REVIEW').map((s) => s.state)).toEqual(['done', 'current', 'upcoming', 'upcoming']);
  });

  it('shows a waiting-on-customer step when information is requested', () => {
    expect(journeySteps('INFO_REQUESTED')[1]).toMatchObject({ label: 'Needs info', state: 'current', tone: 'amber' });
  });

  it('closes the journey after a rejection', () => {
    const steps = journeySteps('REJECTED');
    expect(steps[2]).toMatchObject({ label: 'Rejected', tone: 'red', state: 'done' });
    expect(steps[3]).toMatchObject({ label: 'Closed', state: 'skipped' });
  });

  it('completes every step once paid', () => {
    expect(journeySteps('PAID').every((s) => s.state === 'done')).toBe(true);
  });

  it('announces the current step to screen readers', () => {
    render(<JourneyTracker status="APPROVED" />);
    expect(screen.getByRole('list', { name: 'Claim progress: Approved' })).toBeInTheDocument();
    expect(screen.getByText('Paid').closest('li')).toHaveAttribute('aria-current', 'step');
  });
});

describe('StatusActions choices', () => {
  it('requires a reason when rejecting', () => {
    render(<StatusActions actions={['APPROVED', 'REJECTED']} onChange={() => {}} />);
    fireEvent.click(screen.getByRole('radio', { name: 'Reject' }));
    expect(screen.getByLabelText('Reason for rejection')).toBeRequired();
    expect(screen.getByRole('button', { name: 'Reject claim' })).toBeInTheDocument();
  });
});
