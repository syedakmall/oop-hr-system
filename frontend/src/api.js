// Every call to the Java backend goes through this file.
// The website never applies business rules itself; the backend does.

const BASE_URL = import.meta.env.VITE_API_URL || '/api';

// Thrown for a failed request, with the backend's exception name and message
export class ApiError extends Error {
  constructor(name, message, status) {
    super(message);
    this.errorName = name;
    this.status = status;
  }
}

async function request(path, { method = 'GET', body } = {}) {
  let response;
  try {
    response = await fetch(BASE_URL + path, {
      method,
      credentials: 'same-origin',
      headers: method === 'GET' ? undefined : { 'X-HR-Request': '1', 'Content-Type': 'application/json' },
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('NetworkError', `Cannot reach the backend at ${BASE_URL}. Is it running?`, 0);
  }

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && path !== '/login' && path !== '/session') {
      window.dispatchEvent(new Event('hr-session-ended'));
    }
    // backend error: { error, message }
    throw new ApiError(data?.error || 'Error', data?.message || `Request failed (${response.status})`, response.status);
  }
  return data;
}

const q = (employeeId) => (employeeId ? `?employeeId=${encodeURIComponent(employeeId)}` : '');

export const api = {
  // sign-in and accounts
  session: () => request('/session'),
  login: (username, password) => request('/login', { method: 'POST', body: { username, password } }),
  logout: () => request('/logout', { method: 'POST' }),
  verifyActivation: (body) => request('/activation/verify', { method: 'POST', body }),
  completeActivation: (body) => request('/activation/complete', { method: 'POST', body }),
  changePassword: (body) => request('/me/password', { method: 'POST', body }),
  changeAdminPassword: (body) => request('/admin/password', { method: 'POST', body }),
  accountStatus: (id) => request(`/accounts/${encodeURIComponent(id)}/status`),
  issueAccountCode: (id) => request(`/accounts/${encodeURIComponent(id)}/code`, { method: 'POST' }),

  // employee portal (the signed-in employee only)
  myOverview: () => request('/me/overview'),
  myPerformance: () => request('/me/performance'),
  myDevelopment: () => request('/me/development'),
  myCoach: () => request('/me/coach'),
  myRecordAsk: (question) => request('/me/ask', { method: 'POST', body: { question } }),

  // HR
  dashboard: () => request('/dashboard'),

  employees: () => request('/employees'),
  employeeDirectory: () => request('/employees?includeCounts=true'),
  employee: (id) => request(`/employees/${id}`),
  salaryRanges: () => request('/employees/grades?includeStipend=true'),
  createEmployee: (data) => request('/employees', { method: 'POST', body: data }),
  updateEmployee: (id, data) => request(`/employees/${id}`, { method: 'PUT', body: data }),
  deactivate: (id) => request(`/employees/${id}/deactivate`, { method: 'POST' }),
  activate: (id) => request(`/employees/${id}/activate`, { method: 'POST' }),

  reviews: (employeeId) => request(`/reviews${q(employeeId)}`),
  reviewPeriods: () => request('/reviews/periods'),
  previewReview: (scores) => request('/reviews/preview', { method: 'POST', body: scores }),
  addReview: (data) => request('/reviews', { method: 'POST', body: data }),

  leave: (employeeId) => request(`/leave${q(employeeId)}`),
  previewLeave: (draft) => request('/leave/preview', { method: 'POST', body: draft }),
  addLeave: (data) => request('/leave', { method: 'POST', body: data }),

  checkPromotion: (id) => request(`/promotions/check/${id}`),
  promote: (id, newSalary, note) => request(`/promotions/${id}`, { method: 'POST', body: { newSalary, note } }),
  promotions: (employeeId) => request(`/promotions${q(employeeId)}`),

  // AI
  aiReport: (id) => request(`/ai/promotion-report/${id}`),
  aiCompare: (employeeIds) => request('/ai/compare', { method: 'POST', body: { employeeIds } }),
  aiAsk: (question) => request('/ai/ask', { method: 'POST', body: { question } }),
};
