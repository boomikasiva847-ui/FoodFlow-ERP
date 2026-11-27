const API = import.meta.env.VITE_API_URL || '/api';
let token = sessionStorage.getItem('foodflow.auth') || '';
export function setCredentials(username, password) {
  token = btoa(`${username}:${password}`);
  sessionStorage.setItem('foodflow.auth', token);
}
export function clearCredentials() { token = ''; sessionStorage.removeItem('foodflow.auth'); }
export function hasCredentials() { return Boolean(token); }
export async function api(path, options = {}) {
  const isPublic = path.startsWith('/public/');
  const headers = { ...(options.body ? { 'Content-Type': 'application/json' } : {}), ...(!isPublic && token ? { Authorization: `Basic ${token}` } : {}), ...(options.headers || {}) };
  const response = await fetch(`${API}${path}`, { ...options, headers, body: options.body && typeof options.body !== 'string' ? JSON.stringify(options.body) : options.body });
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try { const body = await response.json(); message = body.error || body.message || message; } catch { /* ignore */ }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  const type = response.headers.get('content-type') || '';
  if (type.includes('application/pdf') || type.includes('spreadsheet') || type.includes('text/csv') || type.includes('application/xml')) return response.blob();
  return response.json();
}
export async function download(path, filename) {
  const blob = await api(path);
  const url = URL.createObjectURL(blob); const a = document.createElement('a'); a.href = url; a.download = filename; a.click(); URL.revokeObjectURL(url);
}
export function queueOfflineOrder(order) {
  const current = JSON.parse(localStorage.getItem('foodflow.offline.orders') || '[]');
  current.push({ ...order, idempotencyKey: order.idempotencyKey || crypto.randomUUID(), localId: crypto.randomUUID(), queuedAt: new Date().toISOString() });
  localStorage.setItem('foodflow.offline.orders', JSON.stringify(current));
  return current.length;
}
export async function syncOfflineOrders() {
  const current = JSON.parse(localStorage.getItem('foodflow.offline.orders') || '[]');
  const remaining = [];
  for (const item of current) {
    const { localId, queuedAt, ...payload } = item;
    try { await api('/orders', { method: 'POST', body: payload }); } catch { remaining.push(item); }
  }
  localStorage.setItem('foodflow.offline.orders', JSON.stringify(remaining));
  return { sent: current.length - remaining.length, remaining: remaining.length };
}
export function pendingOfflineCount() { return JSON.parse(localStorage.getItem('foodflow.offline.orders') || '[]').length; }

export function localToday() { const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10); }
