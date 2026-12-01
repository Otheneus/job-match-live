// Tiny fetch wrapper. Errors from the API are RFC 9457 ProblemDetail JSON.
// The JWT from sign-up / log-in lives in localStorage and goes out as a Bearer token.
const TOKEN_KEY = 'jobmatch.token';

export const auth = {
  token: () => localStorage.getItem(TOKEN_KEY),
  save: (t) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
  onExpired: () => {},
};

async function request(method, path, body) {
  const headers = {};
  if (body) headers['Content-Type'] = 'application/json';
  const token = auth.token();
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  if (res.status === 204 || res.status === 202) return null;
  const data = await res.json().catch(() => null);
  if (res.status === 401 && token && !path.startsWith('/api/auth/')) {
    auth.clear();
    auth.onExpired();
  }
  if (!res.ok) {
    const err = new Error(data?.detail || data?.title || `HTTP ${res.status}`);
    err.status = res.status;
    err.reason = data?.reason;
    throw err;
  }
  return data;
}

export const api = {
  config: () => request('GET', '/api/config'),
  signup: (email, password) => request('POST', '/api/auth/signup', { email, password }),
  login: (email, password) => request('POST', '/api/auth/login', { email, password }),
  me: () => request('GET', '/api/me'),
  deleteAccount: () => request('DELETE', '/api/me'),
  feedback: (rating, message, page) => request('POST', '/api/feedback', { rating, message, page }),
  clientError: (message) => request('POST', '/api/client-errors', { message }),
  adminStats: () => request('GET', '/api/admin/stats'),
  adminFeedback: () => request('GET', '/api/admin/feedback'),

  llm: () => request('GET', '/api/llm'),
  analyze: (jobText, cvText) => request('POST', '/api/analyses', { jobText, cvText }),
  analyses: () => request('GET', '/api/analyses'),
  analysis: (id) => request('GET', `/api/analyses/${id}`),
  deleteAnalysis: (id) => request('DELETE', `/api/analyses/${id}`),

  applications: (status) => request('GET', '/api/applications' + (status ? `?status=${status}` : '')),
  application: (id) => request('GET', `/api/applications/${id}`),
  stats: () => request('GET', '/api/applications/stats'),
  createApplication: (body) => request('POST', '/api/applications', body),
  updateApplication: (id, body) => request('PUT', `/api/applications/${id}`, body),
  changeStatus: (id, status, note) => request('PATCH', `/api/applications/${id}/status`, { status, note }),
  deleteApplication: (id) => request('DELETE', `/api/applications/${id}`),
};

export const STATUSES = ['APPLIED', 'TEST', 'INTERVIEW', 'OFFER', 'REJECTED'];
