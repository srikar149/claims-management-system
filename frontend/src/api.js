// Thin wrapper around fetch for the Claims API (JWT Bearer tokens).

export class ApiError extends Error {
  constructor(status, body) {
    super(body?.message || `Request failed with status ${status}`);
    this.status = status;
    this.body = body;
  }
}

export function bearer(accessToken) {
  return accessToken ? `Bearer ${accessToken}` : null;
}

export function formatError(err) {
  if (!(err instanceof ApiError)) return 'Network error. Is the backend running on port 8080?';
  if (err.status === 401) return err.body?.message || 'Your session has expired. Please sign in again.';
  if (err.status === 429) return 'Too many failed attempts. The account is locked for 15 minutes.';
  const fields = err.body?.fieldErrors;
  if (fields && Object.keys(fields).length) {
    return Object.entries(fields).map(([f, m]) => `${f}: ${m}`).join(' · ');
  }
  return err.message;
}

export function createClient(token, fetchImpl = (...args) => fetch(...args)) {
  async function send(method, path, { json, form } = {}) {
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = token;
    let body;
    if (json !== undefined) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(json);
    } else if (form !== undefined) {
      body = form; // browser sets the multipart boundary header itself
    }
    return fetchImpl(path, { method, headers, body });
  }

  async function request(method, path, json) {
    const res = await send(method, path, { json });
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) throw new ApiError(res.status, data);
    return data;
  }

  return {
    login: (username, password) => request('POST', '/api/auth/login', { username, password }),
    me: () => request('GET', '/api/auth/me'),
    register: (account) => request('POST', '/api/auth/register', account),
    listClaims: (status) => request('GET', `/api/claims?size=100${status ? `&status=${status}` : ''}`),
    getClaim: (id) => request('GET', `/api/claims/${id}`),
    history: (id) => request('GET', `/api/claims/${id}/history`),
    submitClaim: (claim) => request('POST', '/api/claims', claim),
    updateClaim: (id, claim) => request('PUT', `/api/claims/${id}`, claim),
    assign: (id, adjusterId) => request('POST', `/api/claims/${id}/assign`, { adjusterId }),
    changeStatus: (id, payload) => request('POST', `/api/claims/${id}/status`, payload),
    adjusters: () => request('GET', '/api/admin/users?role=ADJUSTER'),
    documents: (id) => request('GET', `/api/claims/${id}/documents`),
    uploadDocument: async (id, file) => {
      const form = new FormData();
      form.append('file', file);
      const res = await send('POST', `/api/claims/${id}/documents`, { form });
      const text = await res.text();
      const data = text ? JSON.parse(text) : null;
      if (!res.ok) throw new ApiError(res.status, data);
      return data;
    },
    downloadDocument: async (id, docId) => {
      const res = await send('GET', `/api/claims/${id}/documents/${docId}`);
      if (!res.ok) throw new ApiError(res.status, await res.json().catch(() => null));
      return res.blob();
    },
  };
}

// Mirrors ClaimStatus.allowedNext() on the backend.
export const NEXT_STATUSES = {
  SUBMITTED: ['UNDER_REVIEW'],
  UNDER_REVIEW: ['APPROVED', 'REJECTED', 'INFO_REQUESTED'],
  INFO_REQUESTED: ['UNDER_REVIEW'],
  APPROVED: ['PAID'],
  REJECTED: [],
  PAID: [],
};

export const STATUSES = Object.keys(NEXT_STATUSES);

export function allowedActions(claim, user) {
  if (!claim || !user) return [];
  if (user.role === 'CUSTOMER') return [];
  const next = NEXT_STATUSES[claim.status] || [];
  return next.filter((s) => {
    if (s === 'PAID') return user.role === 'ADMIN';
    return user.role === 'ADMIN' || claim.assignedAdjusterUsername === user.username;
  });
}

export const ACCEPTED_FILE_TYPES = 'application/pdf,image/jpeg,image/png';

export function formatBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / 1024 / 1024).toFixed(1)} MB`;
}
