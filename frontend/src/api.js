// All communication with the Java backend goes through this file.
// The UI never calculates business rules itself – the backend does.

const BASE_URL = import.meta.env.VITE_API_URL || '/api';

/** Error thrown for any failed request; carries the backend's exception name and message. */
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
      headers: body ? { 'Content-Type': 'application/json' } : undefined,
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('NetworkError', `Cannot reach the backend at ${BASE_URL}. Is it running?`, 0);
  }

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    // Backend errors look like { "error": "ExceptionName", "message": "..." }
    throw new ApiError(data?.error || 'Error', data?.message || `Request failed (${response.status})`, response.status);
  }
  return data;
}

const q = (employeeId) => (employeeId ? `?employeeId=${encodeURIComponent(employeeId)}` : '');

export const api = {
  login: (username, password) => request('/login', { method: 'POST', body: { username, password } }),

  dashboard: () => request('/dashboard'),

  employees: () => request('/employees'),
  employee: (id) => request(`/employees/${id}`),
  grades: () => request('/employees/grades'),
  createEmployee: (data) => request('/employees', { method: 'POST', body: data }),
  updateEmployee: (id, data) => request(`/employees/${id}`, { method: 'PUT', body: data }),
  deactivate: (id) => request(`/employees/${id}/deactivate`, { method: 'POST' }),
  activate: (id) => request(`/employees/${id}/activate`, { method: 'POST' }),

  reviews: (employeeId) => request(`/reviews${q(employeeId)}`),
  addReview: (data) => request('/reviews', { method: 'POST', body: data }),

  leave: (employeeId) => request(`/leave${q(employeeId)}`),
  addLeave: (data) => request('/leave', { method: 'POST', body: data }),

  checkPromotion: (id) => request(`/promotions/check/${id}`),
  promote: (id, newSalary, note) => request(`/promotions/${id}`, { method: 'POST', body: { newSalary, note } }),
  promotions: (employeeId) => request(`/promotions${q(employeeId)}`),

  progress: (period) => request(`/progress?period=${encodeURIComponent(period)}`),
  personProgress: (id, period) => request(`/progress/${id}?period=${encodeURIComponent(period)}`),

  aiReport: (id) => request(`/ai/promotion-report/${id}`),
  aiCompare: (employeeIds) => request('/ai/compare', { method: 'POST', body: { employeeIds } }),
};
