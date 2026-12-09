import { useEffect, useRef, useState } from 'react';
import { ACCEPTED_FILE_TYPES, formatBytes } from './api.js';

/* ---------- vocabulary shared by every screen ---------- */

export const STATUS_LABEL = {
  SUBMITTED: 'Submitted',
  UNDER_REVIEW: 'Under review',
  INFO_REQUESTED: 'Needs info',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  PAID: 'Paid',
};

export const TYPE_LABEL = { AUTO: 'Auto', HOME: 'Home', HEALTH: 'Health', LIFE: 'Life' };

const ACTION = {
  UNDER_REVIEW: { choice: 'Start review', submit: 'Start review', done: 'Review started' },
  APPROVED: { choice: 'Approve', submit: 'Approve claim', done: 'Claim approved' },
  REJECTED: { choice: 'Reject', submit: 'Reject claim', done: 'Claim rejected' },
  INFO_REQUESTED: { choice: 'Request info', submit: 'Send request', done: 'Information requested' },
  PAID: { choice: 'Mark as paid', submit: 'Mark as paid', done: 'Marked as paid' },
};
export const actionDoneMessage = (status) => ACTION[status]?.done || 'Status updated';

/* The journey every claim travels: Filed -> In review -> Decision -> Paid. */
export const JOURNEY = ['Filed', 'In review', 'Decision', 'Paid'];
const STAGE = { SUBMITTED: 0, UNDER_REVIEW: 1, INFO_REQUESTED: 1, APPROVED: 2, REJECTED: 2, PAID: 3 };

export function journeySteps(status) {
  const stage = STAGE[status] ?? 0;
  return JOURNEY.map((label, i) => {
    let state = i < stage ? 'done' : i === stage ? 'current' : 'upcoming';
    if (status === 'PAID') state = 'done';
    let shown = label;
    let tone = 'brand';
    if (i === 1 && status === 'INFO_REQUESTED') { shown = 'Needs info'; tone = 'amber'; }
    if (i === 2 && (status === 'APPROVED' || status === 'PAID')) { shown = 'Approved'; tone = 'green'; state = 'done'; }
    if (i === 2 && status === 'REJECTED') { shown = 'Rejected'; tone = 'red'; state = 'done'; }
    if (i === 3 && status === 'APPROVED') state = 'current'; // approved, waiting for payment
    if (i === 3 && status === 'REJECTED') { shown = 'Closed'; state = 'skipped'; }
    return { label: shown, state, tone };
  });
}

/* ---------- small pieces ---------- */

export function Icon({ name, size = 18 }) {
  const paths = {
    close: 'M6 6l12 12M18 6L6 18',
    search: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zm9 16l-4.3-4.3',
    plus: 'M12 5v14M5 12h14',
    upload: 'M12 16V4m0 0L7 9m5-5l5 5M5 20h14',
    file: 'M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zm0 0v5h5',
    check: 'M5 12.5l4.5 4.5L19 7',
    back: 'M15 18l-6-6 6-6',
  };
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={paths[name]} />
    </svg>
  );
}

export function StatusBadge({ status }) {
  return <span className={`badge badge-${status.toLowerCase()}`}>{STATUS_LABEL[status] || status}</span>;
}

export function Money({ value }) {
  if (value === null || value === undefined) return <span className="muted">—</span>;
  return <>{Number(value).toLocaleString('en-US', { style: 'currency', currency: 'USD' })}</>;
}

export function formatDate(iso, withTime = false) {
  if (!iso) return '—';
  const d = new Date(iso.length === 10 ? `${iso}T12:00:00` : iso);
  return d.toLocaleString('en-US', withTime
    ? { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }
    : { month: 'short', day: 'numeric', year: 'numeric' });
}

/* ---------- the journey tracker (the signature element) ---------- */

export function JourneyTracker({ status, dates = [] }) {
  const steps = journeySteps(status);
  return (
    <ol className="journey" aria-label={`Claim progress: ${STATUS_LABEL[status]}`}>
      {steps.map((s, i) => (
        <li key={JOURNEY[i]} className={`step step-${s.state} tone-${s.tone}`}
          aria-current={s.state === 'current' ? 'step' : undefined}>
          <span className="dot">{s.state === 'done' && <Icon name="check" size={14} />}</span>
          <span className="step-label">{s.label}</span>
          <span className="step-date">{dates[i] ? formatDate(dates[i], true) : ''}</span>
        </li>
      ))}
    </ol>
  );
}

export function MiniTrack({ status }) {
  const steps = journeySteps(status);
  return (
    <span className="mini" aria-hidden="true">
      {steps.map((s, i) => <span key={i} className={`seg seg-${s.state} tone-${s.tone}`} />)}
    </span>
  );
}

/* ---------- sign in ---------- */

const DEMO = [
  { username: 'customer1', name: 'Sam Customer', role: 'Customer', does: 'Files claims and uploads evidence' },
  { username: 'adjuster1', name: 'Jordan Adjuster', role: 'Adjuster', does: 'Reviews and decides assigned claims' },
  { username: 'admin', name: 'Alex Admin', role: 'Admin', does: 'Assigns adjusters and releases payment' },
];

export function LoginForm({ onLogin, onRegister, error, busy }) {
  const [mode, setMode] = useState('login');
  const [form, setForm] = useState({ username: '', password: '', fullName: '', email: '' });
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = (e) => {
    e.preventDefault();
    if (mode === 'login') onLogin(form.username, form.password);
    else onRegister(form);
  };

  return (
    <div className="auth">
      <section className="auth-story" aria-hidden="true">
        <div className="brand brand-light"><span className="brand-mark" />Harborline Claims</div>
        <div className="story-body">
          <h1>From first report to payment, every step in plain view.</h1>
          <p>Customers see where their claim stands. Adjusters see what needs a decision.
            Admins see the whole book of claims.</p>
          <div className="story-card">
            <div className="story-card-head">
              <span>CLM-20261128-7KQ2MX</span><span>Auto · $2,500.00</span>
            </div>
            <JourneyTracker status="UNDER_REVIEW" dates={['2026-11-28T14:02:00Z', '2026-11-28T15:10:00Z']} />
          </div>
        </div>
        <p className="story-foot">Spring Boot · PostgreSQL · React · JWT</p>
      </section>

      <section className="auth-panel">
        <form className="auth-form" onSubmit={submit} aria-label={mode === 'login' ? 'Sign in' : 'Register'}>
          <h2>{mode === 'login' ? 'Sign in' : 'Create a customer account'}</h2>
          <p className="muted">{mode === 'login'
            ? 'Use your portal account, or pick a demo account below.'
            : 'Customers can file and track their own claims.'}</p>

          <label className="field">Username
            <input value={form.username} onChange={set('username')} autoComplete="username" required />
          </label>
          <label className="field">Password
            <input type="password" value={form.password} onChange={set('password')}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'} required />
          </label>
          {mode === 'register' && (
            <>
              <label className="field">Full name<input value={form.fullName} onChange={set('fullName')} required /></label>
              <label className="field">Email<input type="email" value={form.email} onChange={set('email')} required /></label>
            </>
          )}
          {error && <p className="alert" role="alert">{error}</p>}
          <button type="submit" className="btn btn-primary btn-block" disabled={busy}>
            {mode === 'login' ? 'Sign in' : 'Create account'}
          </button>
          <button type="button" className="btn-link" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? 'New customer? Create an account' : 'Already have an account? Sign in'}
          </button>
        </form>

        {mode === 'login' && (
          <div className="demo">
            <h3>Demo accounts</h3>
            <p className="muted small">All use the password Password123!</p>
            <div className="demo-list">
              {DEMO.map((d) => (
                <button key={d.username} type="button" className="demo-card"
                  onClick={() => setForm({ ...form, username: d.username, password: 'Password123!' })}>
                  <span className={`avatar avatar-${d.role.toLowerCase()}`}>{d.name[0]}</span>
                  <span className="demo-text">
                    <strong>{d.role}</strong>
                    <span>{d.does}</span>
                  </span>
                  <span className="demo-user">{d.username}</span>
                </button>
              ))}
            </div>
          </div>
        )}
      </section>
    </div>
  );
}

/* ---------- forms ---------- */

const today = () => new Date().toISOString().slice(0, 10);

export function ClaimForm({ initial, onSubmit, onCancel, editing = false, busy }) {
  const [form, setForm] = useState(
    initial || { policyNumber: '', type: 'AUTO', description: '', amountClaimed: '', incidentDate: today() },
  );
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = (e) => {
    e.preventDefault();
    onSubmit({ ...form, amountClaimed: Number(form.amountClaimed) });
  };

  return (
    <form className="claim-form" onSubmit={submit} aria-label="Claim form">
      {!editing && (
        <>
          <fieldset className="type-pick">
            <legend>What kind of claim is it?</legend>
            {Object.entries(TYPE_LABEL).map(([value, label]) => (
              <label key={value} className={form.type === value ? 'on' : ''}>
                <input type="radio" name="type" value={value} checked={form.type === value} onChange={set('type')} />
                {label}
              </label>
            ))}
          </fieldset>
          <div className="grid-2">
            <label className="field">Policy number
              <input placeholder="POL-123456" value={form.policyNumber} onChange={set('policyNumber')}
                pattern="POL-\d{6}" title="POL- followed by 6 digits" required />
            </label>
            <label className="field">Incident date
              <input type="date" max={today()} value={form.incidentDate} onChange={set('incidentDate')} required />
            </label>
          </div>
        </>
      )}
      <label className="field">Description
        <textarea rows={4} value={form.description} onChange={set('description')} required minLength={10}
          placeholder="What happened, where, and what was damaged" />
      </label>
      <label className="field field-money">Amount claimed (USD)
        <input type="number" min="0.01" step="0.01" value={form.amountClaimed} onChange={set('amountClaimed')}
          placeholder="0.00" required />
      </label>
      <div className="form-actions">
        <button type="button" className="btn btn-quiet" onClick={onCancel}>Cancel</button>
        <button type="submit" className="btn btn-primary" disabled={busy}>{editing ? 'Save changes' : 'Submit claim'}</button>
      </div>
    </form>
  );
}

export function StatusActions({ actions, onChange, busy }) {
  const [status, setStatus] = useState(actions[0] || '');
  const [note, setNote] = useState('');
  const [amount, setAmount] = useState('');
  if (!actions.length) return null;

  const needsNote = status === 'REJECTED' || status === 'INFO_REQUESTED';
  const submit = (e) => {
    e.preventDefault();
    const payload = { status, note: note || undefined };
    if (status === 'APPROVED') payload.approvedAmount = Number(amount);
    onChange(payload);
    setNote('');
    setAmount('');
  };

  return (
    <form className="decide" onSubmit={submit} aria-label="Change status">
      {actions.length > 1 && (
        <div className="choices" role="radiogroup" aria-label="New status">
          {actions.map((a) => (
            <button type="button" key={a} role="radio" aria-checked={status === a}
              className={`choice choice-${a.toLowerCase()}`} onClick={() => setStatus(a)}>
              {ACTION[a]?.choice || a}
            </button>
          ))}
        </div>
      )}
      {status === 'APPROVED' && (
        <label className="field field-money">Approved amount (USD)
          <input type="number" min="0.01" step="0.01" placeholder="Approved amount" value={amount}
            onChange={(e) => setAmount(e.target.value)} required />
        </label>
      )}
      <label className="field">{needsNote ? (status === 'REJECTED' ? 'Reason for rejection' : 'What do you need from the customer?') : 'Note (optional)'}
        <textarea rows={2} value={note} onChange={(e) => setNote(e.target.value)} required={needsNote}
          placeholder={needsNote ? 'The customer will see this' : 'Visible in the activity log'} />
      </label>
      <button type="submit" className={`btn ${status === 'REJECTED' ? 'btn-danger' : 'btn-primary'}`} disabled={busy}>
        {ACTION[status]?.submit || 'Update status'}
      </button>
    </form>
  );
}

/* ---------- documents ---------- */

export function Documents({ documents, canUpload, onUpload, onDownload }) {
  const [over, setOver] = useState(false);
  return (
    <section aria-label="Documents" className="docs">
      {documents.length === 0 && <p className="muted small">No documents yet.</p>}
      <ul className="doc-list">
        {documents.map((d) => (
          <li key={d.id}>
            <span className="doc-icon"><Icon name="file" /></span>
            <span className="doc-text">
              <button type="button" className="btn-link doc-name" onClick={() => onDownload(d)}>{d.fileName}</button>
              <span className="muted small">{formatBytes(d.sizeBytes)} · added by {d.uploadedBy}</span>
            </span>
          </li>
        ))}
      </ul>
      {canUpload && (
        <label className={`drop ${over ? 'over' : ''}`}
          onDragOver={(e) => { e.preventDefault(); setOver(true); }}
          onDragLeave={() => setOver(false)}
          onDrop={(e) => {
            e.preventDefault();
            setOver(false);
            const file = e.dataTransfer.files?.[0];
            if (file) onUpload(file);
          }}>
          <input type="file" className="visually-hidden" accept={ACCEPTED_FILE_TYPES} aria-label="Attach document"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) onUpload(file);
              e.target.value = '';
            }} />
          <Icon name="upload" />
          <span><strong>Add a document</strong> or drop it here</span>
          <span className="muted small">PDF, JPEG or PNG, max 10 MB</span>
        </label>
      )}
    </section>
  );
}

/* ---------- activity ---------- */

export function Activity({ history }) {
  return (
    <ol className="activity">
      {[...history].reverse().map((h, i) => (
        <li key={i}>
          <span className={`pip pip-${h.toStatus.toLowerCase()}`} />
          <div>
            <p><strong>{STATUS_LABEL[h.toStatus]}</strong> <span className="muted">by {h.changedBy}</span></p>
            {h.note && <p className="activity-note">{h.note}</p>}
            <time className="muted small">{formatDate(h.changedAt, true)}</time>
          </div>
        </li>
      ))}
    </ol>
  );
}

/* ---------- overlays ---------- */

function useEscape(onClose) {
  useEffect(() => {
    const onKey = (e) => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);
}

export function Drawer({ label, onClose, children }) {
  const ref = useRef(null);
  useEscape(onClose);
  useEffect(() => { ref.current?.focus(); }, []);
  return (
    <div className="scrim" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <aside className="drawer" role="dialog" aria-modal="true" aria-label={label} tabIndex={-1} ref={ref}>
        {children}
      </aside>
    </div>
  );
}

export function Modal({ title, onClose, children }) {
  const ref = useRef(null);
  useEscape(onClose);
  useEffect(() => { ref.current?.querySelector('input,textarea,select')?.focus(); }, []);
  return (
    <div className="scrim scrim-center" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title} ref={ref}>
        <header className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close"><Icon name="close" /></button>
        </header>
        {children}
      </div>
    </div>
  );
}

export function Toasts({ toasts }) {
  return (
    <div className="toasts" role="status" aria-live="polite">
      {toasts.map((t) => <div key={t.id} className={`toast toast-${t.kind}`}>{t.text}</div>)}
    </div>
  );
}
