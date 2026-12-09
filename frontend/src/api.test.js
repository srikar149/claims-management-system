import { describe, expect, it, vi } from 'vitest';
import { allowedActions, ApiError, bearer, createClient, formatBytes, formatError } from './api.js';

const claim = (status, adjuster = 'adjuster1') => ({ id: 1, status, assignedAdjusterUsername: adjuster });

describe('allowedActions', () => {
  it('gives customers no status actions', () => {
    expect(allowedActions(claim('SUBMITTED'), { role: 'CUSTOMER', username: 'sam' })).toEqual([]);
  });

  it('lets the assigned adjuster decide a claim under review', () => {
    expect(allowedActions(claim('UNDER_REVIEW'), { role: 'ADJUSTER', username: 'adjuster1' }))
      .toEqual(['APPROVED', 'REJECTED', 'INFO_REQUESTED']);
  });

  it('gives an unassigned adjuster nothing', () => {
    expect(allowedActions(claim('UNDER_REVIEW'), { role: 'ADJUSTER', username: 'adjuster2' })).toEqual([]);
  });

  it('reserves PAID for admins', () => {
    expect(allowedActions(claim('APPROVED'), { role: 'ADJUSTER', username: 'adjuster1' })).toEqual([]);
    expect(allowedActions(claim('APPROVED'), { role: 'ADMIN', username: 'admin' })).toEqual(['PAID']);
  });

  it('has no actions for terminal claims', () => {
    expect(allowedActions(claim('PAID'), { role: 'ADMIN', username: 'admin' })).toEqual([]);
  });
});

describe('api client', () => {
  it('builds a bearer header', () => {
    expect(bearer('abc.def.ghi')).toBe('Bearer abc.def.ghi');
    expect(bearer(null)).toBeNull();
  });

  it('logs in with username and password', async () => {
    const fetchImpl = vi.fn().mockResolvedValue({ ok: true, text: () => Promise.resolve('{"accessToken":"t"}') });
    await createClient(null, fetchImpl).login('sam', 'pw');
    const [url, opts] = fetchImpl.mock.calls[0];
    expect(url).toBe('/api/auth/login');
    expect(opts.headers.Authorization).toBeUndefined();
    expect(JSON.parse(opts.body)).toEqual({ username: 'sam', password: 'pw' });
  });

  it('uploads documents as multipart without forcing a content type', async () => {
    const fetchImpl = vi.fn().mockResolvedValue({ ok: true, text: () => Promise.resolve('{"id":1}') });
    const file = new File(['%PDF-1.7'], 'estimate.pdf', { type: 'application/pdf' });
    await createClient('Bearer t', fetchImpl).uploadDocument(3, file);
    const [url, opts] = fetchImpl.mock.calls[0];
    expect(url).toBe('/api/claims/3/documents');
    expect(opts.body).toBeInstanceOf(FormData);
    expect(opts.headers['Content-Type']).toBeUndefined();
    expect(opts.headers.Authorization).toBe('Bearer t');
  });

  it('sends auth header and JSON body', async () => {
    const fetchImpl = vi.fn().mockResolvedValue({ ok: true, text: () => Promise.resolve('{"id":7}') });
    const api = createClient('Basic abc', fetchImpl);
    const result = await api.submitClaim({ policyNumber: 'POL-123456' });

    expect(result).toEqual({ id: 7 });
    const [url, opts] = fetchImpl.mock.calls[0];
    expect(url).toBe('/api/claims');
    expect(opts.method).toBe('POST');
    expect(opts.headers.Authorization).toBe('Basic abc');
    expect(JSON.parse(opts.body)).toEqual({ policyNumber: 'POL-123456' });
  });

  it('throws ApiError with the response body on failure', async () => {
    const body = { errorCode: 'CLAIM_NOT_FOUND', message: 'Claim 9 was not found' };
    const fetchImpl = vi.fn().mockResolvedValue({ ok: false, status: 404, text: () => Promise.resolve(JSON.stringify(body)) });
    await expect(createClient('t', fetchImpl).getClaim(9)).rejects.toMatchObject({ status: 404, body });
  });
});

describe('formatError', () => {
  it('lists field errors', () => {
    const err = new ApiError(400, { message: 'Request validation failed', fieldErrors: { policyNumber: 'must look like POL-123456' } });
    expect(formatError(err)).toBe('policyNumber: must look like POL-123456');
  });

  it('explains 401, lockout and network failures', () => {
    expect(formatError(new ApiError(401, { message: 'Invalid username or password' }))).toMatch(/Invalid username/);
    expect(formatError(new ApiError(401, null))).toMatch(/session has expired/);
    expect(formatError(new ApiError(429, null))).toMatch(/locked/);
    expect(formatError(new TypeError('fetch failed'))).toMatch(/Network error/);
  });

  it('formats file sizes', () => {
    expect(formatBytes(500)).toBe('500 B');
    expect(formatBytes(2048)).toBe('2.0 KB');
    expect(formatBytes(3 * 1024 * 1024)).toBe('3.0 MB');
  });
});
