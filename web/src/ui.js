export function esc(val) {
  if (val === null || val === undefined) return '';
  return String(val)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function money(val, currency = '₹') {
  if (val === null || val === undefined || val === '') return `${currency}0.00`;
  const num = Number(val);
  if (Number.isNaN(num)) return `${currency}${val}`;
  return `${currency}${num.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

export function fmtDate(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('en-IN', {
    weekday: 'short', month: 'short', day: 'numeric',
    hour: 'numeric', minute: '2-digit'
  });
}

export function statusBadge(status) {
  const s = String(status || 'UNKNOWN').toUpperCase();
  let cls = 'badge-neutral';
  if (['APPROVED', 'ACTIVE', 'COMPLETED', 'DELIVERED', 'PAID', 'RESOLVED', 'UP', 'SUCCESS'].includes(s)) cls = 'badge-success';
  else if (['PENDING', 'PLACED', 'PROCESSING', 'OPEN', 'DRAFT', 'COD_PENDING'].includes(s)) cls = 'badge-warn';
  else if (['REJECTED', 'SUSPENDED', 'CANCELLED', 'VOIDED', 'FAILED', 'DISPUTED', 'CLOSED'].includes(s)) cls = 'badge-danger';
  else if (['SHIPPED', 'IN_TRANSIT', 'IN_PROGRESS', 'REFUNDED'].includes(s)) cls = 'badge-info';
  return `<span class="badge ${cls}">${esc(s)}</span>`;
}

export function toast(message, type = 'info') {
  const container = document.getElementById('toast-container');
  if (!container) return;
  const el = document.createElement('div');
  el.className = `toast toast-${type}`;
  el.textContent = message;
  container.appendChild(el);
  setTimeout(() => {
    el.classList.add('fade-out');
    setTimeout(() => el.remove(), 300);
  }, 3400);
}

export function openModal(title, bodyHtml, width = '640px') {
  const root = document.getElementById('modal-root');
  if (!root) return;
  root.innerHTML = `
    <div class="modal-backdrop" data-close-modal>
      <div class="modal-card" style="max-width:${esc(width)}" onclick="event.stopPropagation()">
        <div class="modal-header">
          <h3>${esc(title)}</h3>
          <button class="btn-icon" type="button" data-close-modal aria-label="Close">✕</button>
        </div>
        <div class="modal-body">${bodyHtml}</div>
      </div>
    </div>
  `;
  root.querySelectorAll('[data-close-modal]').forEach((el) => {
    el.addEventListener('click', closeModal);
  });
  return root.querySelector('.modal-body');
}

export function closeModal() {
  const root = document.getElementById('modal-root');
  if (root) root.innerHTML = '';
}

export function formValues(form) {
  const data = {};
  const fd = new FormData(form);
  for (const [k, v] of fd.entries()) {
    if (v instanceof File) continue;
    data[k] = v;
  }
  form.querySelectorAll('input[type="checkbox"]').forEach((cb) => {
    data[cb.name] = cb.checked;
  });
  return data;
}

export function numOrNull(val) {
  if (val === undefined || val === null || String(val).trim() === '') return null;
  const n = Number(val);
  return Number.isNaN(n) ? null : n;
}

export function strOrNull(val) {
  if (val === undefined || val === null) return null;
  const s = String(val).trim();
  return s === '' ? null : s;
}

export function renderJsonBox(data) {
  return `<pre class="json-box">${esc(typeof data === 'string' ? data : JSON.stringify(data, null, 2))}</pre>`;
}

export function renderDataTable(columns, rows, emptyText = 'No records found') {
  if (!rows || !rows.length) {
    return `<div class="empty-state">${esc(emptyText)}</div>`;
  }
  return `
    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>${columns.map((c) => `<th>${esc(c.label)}</th>`).join('')}</tr>
        </thead>
        <tbody>
          ${rows.map((r) => `<tr>${columns.map((c) => `<td>${c.render ? c.render(r) : esc(r[c.key] ?? '—')}</td>`).join('')}</tr>`).join('')}
        </tbody>
      </table>
    </div>
  `;
}

export function avatarImg(url, label = '?', size = 40) {
  if (url) {
    return `<img class="avatar-img" src="${esc(url)}" alt="${esc(label)}" style="width:${size}px;height:${size}px" onerror="this.style.display='none';this.nextElementSibling.style.display='inline-flex'" /><span class="avatar-fallback" style="display:none;width:${size}px;height:${size}px">${esc(String(label || '?').slice(0, 2).toUpperCase())}</span>`;
  }
  return `<span class="avatar-fallback" style="width:${size}px;height:${size}px">${esc(String(label || '?').slice(0, 2).toUpperCase())}</span>`;
}
