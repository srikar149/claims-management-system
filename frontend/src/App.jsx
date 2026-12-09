import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { allowedActions, bearer, createClient, formatError, STATUSES } from './api.js';
import {
  Activity, ClaimForm, Documents, Drawer, Icon, JourneyTracker, LoginForm, MiniTrack, Modal, Money,
  STATUS_LABEL, StatusActions, StatusBadge, Toasts, TYPE_LABEL, actionDoneMessage, formatDate,
} from './components.jsx';

const OPEN = ['SUBMITTED', 'UNDER_REVIEW', 'INFO_REQUESTED', 'APPROVED'];
const sum = (list, key) => list.reduce((t, c) => t + Number(c[key] || 0), 0);

/* Work queues at the top of the page: each one is a shortcut that filters the table. */
function queuesFor(user, claims) {
  const by = (s) => claims.filter((c) => c.status === s);
  if (user.role === 'CUSTOMER') {
    return [
      { key: 'open', label: 'Open claims', value: claims.filter((c) => OPEN.includes(c.status)).length, filter: { open: true } },
      { key: 'info', label: 'Waiting on you', value: by('INFO_REQUESTED').length, filter: { status: 'INFO_REQUESTED' }, tone: 'amber' },
      { key: 'paid', label: 'Paid to you', money: sum(by('PAID'), 'amountApproved'), filter: { status: 'PAID' } },
    ];
  }
  if (user.role === 'ADJUSTER') {
    return [
      { key: 'new', label: 'Ready to review', value: by('SUBMITTED').length, filter: { status: 'SUBMITTED' } },
      { key: 'review', label: 'Needs your decision', value: by('UNDER_REVIEW').length, filter: { status: 'UNDER_REVIEW' }, tone: 'indigo' },
      { key: 'info', label: 'Waiting on customer', value: by('INFO_REQUESTED').length, filter: { status: 'INFO_REQUESTED' } },
    ];
  }
  return [
    { key: 'unassigned', label: 'Unassigned', value: claims.filter((c) => !c.assignedAdjusterUsername && OPEN.includes(c.status)).length, filter: { unassigned: true }, tone: 'amber' },
    { key: 'review', label: 'In review', value: by('UNDER_REVIEW').length + by('INFO_REQUESTED').length, filter: { inReview: true } },
    { key: 'pay', label: 'Approved, awaiting payment', money: sum(by('APPROVED'), 'amountApproved'), sub: `${by('APPROVED').length} ${by('APPROVED').length === 1 ? 'claim' : 'claims'}`, filter: { status: 'APPROVED' }, tone: 'green' },
    { key: 'exposure', label: 'Open claim value', money: sum(claims.filter((c) => OPEN.includes(c.status)), 'amountClaimed'), filter: { open: true } },
  ];
}

function nextStep(claim, user) {
  const role = user.role;
  const paid = <Money value={claim.amountApproved} />;
  switch (claim.status) {
    case 'SUBMITTED':
      if (role === 'CUSTOMER') return <>Your claim is waiting for an adjuster. You can still edit it or add documents.</>;
      if (role === 'ADMIN') return claim.assignedAdjusterUsername
        ? <>Assigned to {claim.assignedAdjusterUsername}. Waiting for the review to start.</>
        : <>Assign an adjuster to start the review.</>;
      return <>Start the review when you pick this claim up.</>;
    case 'UNDER_REVIEW':
      if (role === 'CUSTOMER') return <>An adjuster is reviewing your claim. The decision will appear here.</>;
      return <>Approve, reject, or ask the customer for more information.</>;
    case 'INFO_REQUESTED':
      if (role === 'CUSTOMER') return <>Your adjuster needs more information: <q>{claim.decisionNotes}</q> Update the claim or add a document. Saving your changes sends it back for review.</>;
      return <>Waiting on the customer. Updating the claim sends it back to review automatically.</>;
    case 'APPROVED':
      if (role === 'CUSTOMER') return <>Approved for {paid}. Payment is being released.</>;
      if (role === 'ADMIN') return <>Approved for {paid}. Mark it as paid once the payment is released.</>;
      return <>Approved for {paid}. An admin releases the payment.</>;
    case 'REJECTED':
      return <>This claim is closed. Reason: {claim.decisionNotes}</>;
    case 'PAID':
      return <>{paid} was paid. This claim is closed.</>;
    default:
      return null;
  }
}

/* Dates for each journey step, taken from the status history. */
function journeyDates(history) {
  const first = (pred) => history.find(pred)?.changedAt;
  return [
    first((h) => h.toStatus === 'SUBMITTED'),
    first((h) => h.toStatus === 'UNDER_REVIEW'),
    first((h) => h.toStatus === 'APPROVED' || h.toStatus === 'REJECTED'),
    first((h) => h.toStatus === 'PAID'),
  ];
}

export default function App() {
  const [token, setToken] = useState(null); // kept in memory only; refresh = sign out
  const [user, setUser] = useState(null);
  const [authError, setAuthError] = useState('');
  const [busy, setBusy] = useState(false);
  const [claims, setClaims] = useState([]);
  const [loaded, setLoaded] = useState(false);
  const [status, setStatus] = useState('');
  const [query, setQuery] = useState('');
  const [quick, setQuick] = useState(null);
  const [selected, setSelected] = useState(null);
  const [history, setHistory] = useState([]);
  const [documents, setDocuments] = useState([]);
  const [adjusters, setAdjusters] = useState([]);
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState(false);
  const [toasts, setToasts] = useState([]);
  const toastId = useRef(0);

  const api = useMemo(() => createClient(token), [token]);

  const toast = useCallback((text, kind = 'ok') => {
    const id = ++toastId.current;
    setToasts((t) => [...t, { id, text, kind }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4200);
  }, []);

  const run = async (fn, successMessage) => {
    setBusy(true);
    try {
      const result = await fn();
      if (successMessage) toast(successMessage);
      return result;
    } catch (e) {
      toast(formatError(e), 'error');
      return undefined;
    } finally {
      setBusy(false);
    }
  };

  const loadClaims = useCallback(async () => {
    if (!token) return;
    try {
      const page = await api.listClaims();
      setClaims(page.content);
      setLoaded(true);
    } catch (e) {
      toast(formatError(e), 'error');
    }
  }, [api, token, toast]);

  useEffect(() => { loadClaims(); }, [loadClaims]);

  useEffect(() => {
    if (user?.role === 'ADMIN') api.adjusters().then(setAdjusters).catch(() => setAdjusters([]));
  }, [api, user]);

  const openClaim = async (id) => {
    try {
      const [claim, hist, docs] = await Promise.all([api.getClaim(id), api.history(id), api.documents(id)]);
      setSelected(claim);
      setHistory(hist);
      setDocuments(docs);
      setEditing(false);
    } catch (e) {
      toast(formatError(e), 'error');
    }
  };
  const closeClaim = useCallback(() => { setSelected(null); setEditing(false); }, []);

  // JWT is kept in memory only (not localStorage), so it can't be read by injected scripts.
  const login = async (username, password) => {
    setAuthError('');
    setBusy(true);
    try {
      const res = await createClient(null).login(username.trim().toLowerCase(), password);
      setToken(bearer(res.accessToken));
      setUser(res.user);
    } catch (e) {
      setAuthError(formatError(e));
    } finally {
      setBusy(false);
    }
  };

  const register = async (form) => {
    setAuthError('');
    try {
      await createClient(null).register(form);
      await login(form.username, form.password);
    } catch (e) {
      setAuthError(formatError(e));
    }
  };

  const logout = () => {
    setToken(null); setUser(null); setClaims([]); setLoaded(false); setSelected(null);
    setStatus(''); setQuery(''); setQuick(null); setToasts([]);
  };

  const refresh = async (updated) => {
    if (!updated) return;
    await Promise.all([openClaim(updated.id), loadClaims()]);
  };

  if (!user) return <LoginForm onLogin={login} onRegister={register} error={authError} busy={busy} />;

  const staff = user.role !== 'CUSTOMER';
  const queues = queuesFor(user, claims);
  const counts = Object.fromEntries(STATUSES.map((s) => [s, claims.filter((c) => c.status === s).length]));

  const q = query.trim().toLowerCase();
  const visible = claims.filter((c) => {
    if (status && c.status !== status) return false;
    if (quick?.open && !OPEN.includes(c.status)) return false;
    if (quick?.unassigned && (c.assignedAdjusterUsername || !OPEN.includes(c.status))) return false;
    if (quick?.inReview && !['UNDER_REVIEW', 'INFO_REQUESTED'].includes(c.status)) return false;
    if (!q) return true;
    return [c.claimNumber, c.policyNumber, c.customerUsername, c.description, c.assignedAdjusterUsername]
      .some((v) => v && v.toLowerCase().includes(q));
  });

  const pickQueue = (queue) => {
    const same = quick?.key === queue.key;
    setQuick(same ? null : { key: queue.key, ...queue.filter });
    setStatus(same ? '' : queue.filter.status || '');
  };

  const actions = allowedActions(selected, user);
  const closed = selected && ['REJECTED', 'PAID'].includes(selected.status);
  const canEdit = selected && user.role === 'CUSTOMER' && ['SUBMITTED', 'INFO_REQUESTED'].includes(selected.status);

  return (
    <div className="shell">
      <header className="topbar">
        <div className="brand"><span className="brand-mark" />Harborline Claims</div>
        <div className="who">
          <span className={`avatar avatar-${user.role.toLowerCase()}`}>{user.fullName[0]}</span>
          <span className="who-text"><strong>{user.fullName}</strong><span>{user.role.toLowerCase()}</span></span>
          <button className="btn btn-quiet" onClick={logout}>Sign out</button>
        </div>
      </header>

      <main className="page">
        <div className="page-head">
          <div>
            <h1>{user.role === 'CUSTOMER' ? 'Your claims' : user.role === 'ADJUSTER' ? 'Your caseload' : 'All claims'}</h1>
            <p className="muted">{user.role === 'CUSTOMER'
              ? 'Track every claim you have filed and respond when an adjuster needs something.'
              : user.role === 'ADJUSTER'
                ? 'Claims assigned to you. Open one to review the evidence and decide.'
                : 'Assign adjusters, watch the queue, and release approved payments.'}</p>
          </div>
          {user.role === 'CUSTOMER' && (
            <button className="btn btn-primary" onClick={() => setShowForm(true)}><Icon name="plus" />File a claim</button>
          )}
        </div>

        <section className="queues" aria-label="Work queues">
          {queues.map((qq) => (
            <button key={qq.key} type="button" aria-pressed={quick?.key === qq.key}
              className={`queue ${qq.tone ? `queue-${qq.tone}` : ''}`} onClick={() => pickQueue(qq)}>
              <span className="queue-value">{qq.money !== undefined ? <Money value={qq.money} /> : qq.value}</span>
              <span className="queue-label">{qq.label}</span>
              {qq.sub && <span className="queue-sub">{qq.sub}</span>}
            </button>
          ))}
        </section>

        <section className="board" aria-label="Claims">
          <div className="board-tools">
            <div className="chips" role="group" aria-label="Filter by status">
              <button type="button" className="chip" aria-pressed={!status && !quick}
                onClick={() => { setStatus(''); setQuick(null); }}>
                All <span className="chip-count">{claims.length}</span>
              </button>
              {STATUSES.map((s) => (
                <button key={s} type="button" className={`chip chip-${s.toLowerCase()}`} aria-pressed={status === s}
                  onClick={() => { setStatus(status === s ? '' : s); setQuick(null); }}>
                  {STATUS_LABEL[s]} <span className="chip-count">{counts[s]}</span>
                </button>
              ))}
            </div>
            <label className="search">
              <Icon name="search" size={16} />
              <input type="search" placeholder="Search claim, policy or customer" value={query}
                onChange={(e) => setQuery(e.target.value)} aria-label="Search claims" />
            </label>
          </div>

          <div className={`table ${staff ? 'table-staff' : ''}`} role="table" aria-label="Claims list">
            <div className="tr th" role="row">
              <span role="columnheader">Claim</span>
              {staff && <span role="columnheader">Customer</span>}
              <span role="columnheader">Progress</span>
              <span role="columnheader" className="num">Claimed</span>
              {staff && <span role="columnheader">Adjuster</span>}
              <span role="columnheader">Updated</span>
            </div>
            {visible.map((c) => (
              <button key={c.id} type="button" role="row" onClick={() => openClaim(c.id)}
                className={`tr ${selected?.id === c.id ? 'active' : ''}`}>
                <span role="cell" className="cell-claim">
                  <strong>{c.claimNumber}</strong>
                  <span className="muted small">{TYPE_LABEL[c.type]} · {c.policyNumber}</span>
                </span>
                {staff && <span role="cell">{c.customerUsername}</span>}
                <span role="cell" className="cell-progress">
                  <MiniTrack status={c.status} />
                  <StatusBadge status={c.status} />
                </span>
                <span role="cell" className="num money"><Money value={c.amountClaimed} /></span>
                {staff && <span role="cell">{c.assignedAdjusterUsername || <span className="unassigned">Unassigned</span>}</span>}
                <span role="cell" className="muted">{formatDate(c.updatedAt)}</span>
              </button>
            ))}
            {loaded && visible.length === 0 && (
              <div className="empty">
                {claims.length === 0
                  ? (user.role === 'CUSTOMER'
                    ? <><p>You haven't filed a claim yet.</p><button className="btn btn-primary" onClick={() => setShowForm(true)}>File your first claim</button></>
                    : <p>No claims yet. New claims appear here as customers file them.</p>)
                  : <><p>No claims match these filters.</p><button className="btn btn-quiet" onClick={() => { setStatus(''); setQuick(null); setQuery(''); }}>Clear filters</button></>}
              </div>
            )}
          </div>
        </section>
      </main>

      {showForm && (
        <Modal title="File a claim" onClose={() => setShowForm(false)}>
          <ClaimForm busy={busy} onCancel={() => setShowForm(false)}
            onSubmit={async (claim) => {
              const created = await run(() => api.submitClaim(claim), 'Claim submitted');
              if (created) { setShowForm(false); await refresh(created); }
            }} />
        </Modal>
      )}

      {selected && (
        <Drawer label={`Claim ${selected.claimNumber}`} onClose={closeClaim}>
          <header className="drawer-head">
            <div>
              <p className="muted small">{TYPE_LABEL[selected.type]} claim · Policy {selected.policyNumber}</p>
              <h2>{selected.claimNumber}</h2>
            </div>
            <button type="button" className="icon-btn" onClick={closeClaim} aria-label="Close claim"><Icon name="close" /></button>
          </header>

          <div className="drawer-body">
            <JourneyTracker status={selected.status} dates={journeyDates(history)} />

            <div className={`next next-${selected.status.toLowerCase()}`}>
              <h3>What happens next</h3>
              <p>{nextStep(selected, user)}</p>
            </div>

            {user.role === 'ADMIN' && !closed && (
              <form className="assign" aria-label="Assign adjuster" onSubmit={async (e) => {
                e.preventDefault();
                const id = Number(new FormData(e.currentTarget).get('adjuster'));
                if (id) await refresh(await run(() => api.assign(selected.id, id), 'Adjuster assigned'));
              }}>
                <label className="field">Adjuster
                  <select name="adjuster" key={selected.id + (selected.assignedAdjusterUsername || '')}
                    defaultValue={adjusters.find((a) => a.username === selected.assignedAdjusterUsername)?.id || ''}>
                    <option value="" disabled>Choose an adjuster</option>
                    {adjusters.map((a) => <option key={a.id} value={a.id}>{a.fullName || a.username}</option>)}
                  </select>
                </label>
                <button className="btn btn-secondary" disabled={busy}>
                  {selected.assignedAdjusterUsername ? 'Reassign' : 'Assign'}
                </button>
              </form>
            )}

            {actions.length > 0 && (
              <section className="panel">
                <h3>Decision</h3>
                <StatusActions key={selected.id + selected.status} actions={actions} busy={busy}
                  onChange={async (payload) => refresh(await run(
                    () => api.changeStatus(selected.id, payload), actionDoneMessage(payload.status)))} />
              </section>
            )}

            {canEdit && !editing && (
              <button className="btn btn-secondary" onClick={() => setEditing(true)}>
                {selected.status === 'INFO_REQUESTED' ? 'Respond and update claim' : 'Edit claim'}
              </button>
            )}
            {editing && (
              <section className="panel">
                <h3>Update claim</h3>
                <ClaimForm editing busy={busy}
                  initial={{ description: selected.description, amountClaimed: selected.amountClaimed }}
                  onCancel={() => setEditing(false)}
                  onSubmit={async (c) => refresh(await run(
                    () => api.updateClaim(selected.id, { description: c.description, amountClaimed: c.amountClaimed }),
                    'Changes saved'))} />
              </section>
            )}

            <section className="facts">
              <div className="amounts">
                <div><span className="muted small">Claimed</span><span className="amount"><Money value={selected.amountClaimed} /></span></div>
                <div><span className="muted small">Approved</span><span className="amount"><Money value={selected.amountApproved} /></span></div>
              </div>
              <dl>
                <div><dt>Incident date</dt><dd>{formatDate(selected.incidentDate)}</dd></div>
                <div><dt>Filed</dt><dd>{formatDate(selected.createdAt)}</dd></div>
                {staff && <div><dt>Customer</dt><dd>{selected.customerUsername}</dd></div>}
                <div><dt>Adjuster</dt><dd>{selected.assignedAdjusterUsername || 'Not assigned yet'}</dd></div>
              </dl>
              <h3>What happened</h3>
              <p className="description">{selected.description}</p>
            </section>

            <section className="panel-plain">
              <h3>Documents <span className="muted">({documents.length})</span></h3>
              <Documents documents={documents} canUpload={!closed}
                onUpload={async (file) => {
                  const doc = await run(() => api.uploadDocument(selected.id, file), `Uploaded ${file.name}`);
                  if (doc) setDocuments(await api.documents(selected.id));
                }}
                onDownload={async (doc) => {
                  const blob = await run(() => api.downloadDocument(selected.id, doc.id));
                  if (!blob) return;
                  const url = URL.createObjectURL(blob);
                  const a = document.createElement('a');
                  a.href = url;
                  a.download = doc.fileName;
                  a.click();
                  URL.revokeObjectURL(url);
                }} />
            </section>

            <section className="panel-plain">
              <h3>Activity</h3>
              <Activity history={history} />
            </section>
          </div>
        </Drawer>
      )}

      <Toasts toasts={toasts} />
    </div>
  );
}
