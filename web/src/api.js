const STORAGE_KEY = 'pos_web_auth_v1';
const BASE_URL_KEY = 'pos_web_base_url_v1';

const listeners = new Set();

export const state = {
  baseUrl: localStorage.getItem(BASE_URL_KEY) || '/api/v1',
  accessToken: '',
  refreshToken: '',
  user: null,
  activeView: 'storefront',
  unreadNotifications: 0
};

try {
  const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || 'null');
  if (saved) {
    state.accessToken = saved.accessToken || '';
    state.refreshToken = saved.refreshToken || '';
    state.user = saved.user || null;
  }
} catch {
  // ignore corrupted localStorage
}

export function subscribe(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}

export function notifyState() {
  listeners.forEach((fn) => fn(state));
}

export function setAuthSession({ accessToken, refreshToken, user, notify = true }) {
  state.accessToken = accessToken || '';
  state.refreshToken = refreshToken || '';
  state.user = user || null;
  localStorage.setItem(STORAGE_KEY, JSON.stringify({
    accessToken: state.accessToken,
    refreshToken: state.refreshToken,
    user: state.user
  }));
  if (notify) notifyState();
}

export function clearAuthSession() {
  state.accessToken = '';
  state.refreshToken = '';
  state.user = null;
  state.unreadNotifications = 0;
  localStorage.removeItem(STORAGE_KEY);
  notifyState();
}

export function setBaseUrl(url) {
  state.baseUrl = (url || '/api/v1').replace(/\/+$/, '');
  localStorage.setItem(BASE_URL_KEY, state.baseUrl);
  notifyState();
}

export function hasRole(...roles) {
  const userRoles = state.user?.roles || (state.user?.role ? [state.user.role] : []);
  return roles.some((r) => userRoles.some((ur) => String(ur).toUpperCase() === r.toUpperCase()));
}

export function resolveFileUrl(url) {
  if (!url) return '';
  if (/^https?:\/\//i.test(url) || url.startsWith('data:')) return url;
  if (url.startsWith('/api/v1/')) {
    return state.baseUrl.startsWith('http')
      ? state.baseUrl.replace(/\/api\/v1$/, '') + url
      : url;
  }
  return url;
}

function buildUrl(path, query) {
  const normalized = path.startsWith('/') ? path : `/${path}`;
  const full = `${state.baseUrl}${normalized}`;
  if (!query) return full;
  const params = new URLSearchParams();
  Object.entries(query).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== '') {
      params.set(k, String(v));
    }
  });
  const qs = params.toString();
  return qs ? `${full}${full.includes('?') ? '&' : '?'}${qs}` : full;
}

let pendingRefresh = null;

async function tryRefreshToken() {
  if (!state.refreshToken) return false;
  if (pendingRefresh) return pendingRefresh;
  pendingRefresh = (async () => {
    try {
      const res = await fetch(buildUrl('/auth/refresh'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: state.refreshToken }),
        signal: typeof AbortSignal !== 'undefined' && AbortSignal.timeout ? AbortSignal.timeout(15000) : undefined
      });
      if (!res.ok) return false;
      const data = await res.json();
      if (data.accessToken) {
        setAuthSession({
          accessToken: data.accessToken,
          refreshToken: data.refreshToken || state.refreshToken,
          user: state.user,
          notify: false
        });
        return true;
      }
    } catch {
      return false;
    }
    return false;
  })();
  try {
    return await pendingRefresh;
  } finally {
    pendingRefresh = null;
  }
}

export async function apiRequest(path, options = {}) {
  const {
    method = 'GET',
    body,
    query,
    auth = true,
    formData,
    rawResponse = false
  } = options;

  const doFetch = async () => {
    const headers = {};
    if (auth && state.accessToken) {
      headers.Authorization = `Bearer ${state.accessToken}`;
    }
    let payload;
    if (formData) {
      payload = formData;
    } else if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
      payload = typeof body === 'string' ? body : JSON.stringify(body);
    }
    return fetch(buildUrl(path, query), {
      method,
      headers,
      body: payload,
      signal: typeof AbortSignal !== 'undefined' && AbortSignal.timeout ? AbortSignal.timeout(20000) : undefined
    });
  };

  let res = await doFetch();
  if ((res.status === 401 || res.status === 403) && auth && !path.includes('/auth/')) {
    const refreshed = state.refreshToken ? await tryRefreshToken() : false;
    if (refreshed) {
      res = await doFetch();
    } else if (res.status === 401 && state.accessToken) {
      clearAuthSession();
    }
  }

  if (rawResponse) {
    return res;
  }

  const contentType = res.headers.get('content-type') || '';
  if (res.status === 204) {
    return null;
  }

  let data;
  if (contentType.includes('application/json')) {
    data = await res.json();
  } else {
    data = await res.text();
  }

  if (!res.ok) {
    const msg = (data && typeof data === 'object' && (data.message || data.error))
      || (typeof data === 'string' && data)
      || `HTTP ${res.status}`;
    const err = new Error(msg);
    err.status = res.status;
    err.data = data;
    err.payload = data;
    throw err;
  }

  return data;
}

export async function downloadFile(path, fallbackFilename = 'download.bin', opts = {}) {
  const res = await apiRequest(path, { ...opts, method: 'GET', rawResponse: true });
  if (!res.ok) {
    const text = await res.text().catch(() => '');
    let msg = `HTTP ${res.status}`;
    try {
      const parsed = JSON.parse(text);
      msg = parsed.message || parsed.error || msg;
    } catch {
      if (text) msg = text;
    }
    const err = new Error(msg);
    err.status = res.status;
    throw err;
  }

  const disp = res.headers.get('content-disposition') || '';
  const match = disp.match(/filename\*?=(?:UTF-8'')?["']?([^"';]+)["']?/i);
  const filename = match ? decodeURIComponent(match[1].trim()) : fallbackFilename;

  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return filename;
}

export const api = {
  request: (path, opts = {}) => apiRequest(path, opts),
  get: (path, query, opts = {}) => apiRequest(path, { ...opts, method: 'GET', query }),
  post: (path, body, opts = {}) => apiRequest(path, { ...opts, method: 'POST', body }),
  put: (path, body, opts = {}) => apiRequest(path, { ...opts, method: 'PUT', body }),
  patch: (path, body, opts = {}) => apiRequest(path, { ...opts, method: 'PATCH', body }),
  del: (path, opts = {}) => apiRequest(path, { ...opts, method: 'DELETE' }),
  upload: (path, formData, opts = {}) => apiRequest(path, { method: 'POST', ...opts, formData }),
  download: (path, fallbackFilename, opts = {}) => downloadFile(path, fallbackFilename, opts)
};
