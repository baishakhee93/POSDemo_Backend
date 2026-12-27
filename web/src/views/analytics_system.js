import { api, state, resolveFileUrl } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, formValues, renderDataTable, renderJsonBox,
} from '../ui.js';

const REPORT_TYPES = [
  ['daily-sales', 'Daily Sales'],
  ['weekly-sales', 'Weekly Sales'],
  ['monthly-sales', 'Monthly Sales'],
  ['annual-sales', 'Annual Sales'],
  ['product-sales', 'Product Sales'],
  ['category-sales', 'Category Sales'],
  ['store-sales', 'Store Sales'],
  ['cashier-sales', 'Cashier Sales'],
  ['inventory', 'Inventory Summary'],
  ['stock-movements', 'Stock Movements'],
  ['purchases', 'Purchases'],
  ['profit-loss', 'Profit & Loss'],
  ['tax', 'Tax Report'],
  ['expenses', 'Expenses'],
  ['payments', 'Payments'],
  ['returns', 'Returns'],
  ['daily-summary', 'Daily Summary'],
  ['low-stock', 'Low Stock'],
];

export async function renderAnalyticsSystem(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Analytics, Reports, Notifications, Sync, Files & System Health</h2>
        <p class="muted">Real-time executive dashboard, all 19 report endpoints, notifications inbox & preferences, offline sync engine, file storage, health & webhook simulator.</p>
      </div>
      <button class="btn secondary" id="as-reload">Refresh Tab</button>
    </div>

    <div class="tabs" id="as-tabs">
      <button class="tab active" data-tab="dash">Dashboard & 19 Reports</button>
      <button class="tab" data-tab="notif">Notifications & Preferences</button>
      <button class="tab" data-tab="sync">Offline Sync Engine</button>
      <button class="tab" data-tab="files">File Storage (/files)</button>
      <button class="tab" data-tab="system">Health, Version & Webhooks</button>
    </div>

    <div id="as-body"></div>
  `;

  let currentTab = 'dash';
  const body = root.querySelector('#as-body');
  const tabs = root.querySelectorAll('#as-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#as-reload').addEventListener('click', loadTab);

  async function loadTab() {
    body.innerHTML = '<div class="card">Loading...</div>';

    if (currentTab === 'dash') {
      if (!state.accessToken) {
        body.innerHTML = '<div class="card">Please sign in to inspect Dashboard metrics and run Reports.</div>';
        return;
      }
      try {
        const [sum, top, alerts, recent] = await Promise.all([
          api.get('/dashboard/summary').catch(() => ({})),
          api.get('/dashboard/top-products').catch(() => []),
          api.get('/dashboard/stock-alerts').catch(() => []),
          api.get('/dashboard/recent-transactions').catch(() => []),
        ]);
        const topList = Array.isArray(top) ? top : (top?.content || top?.items || []);
        const alertList = Array.isArray(alerts) ? alerts : (alerts?.content || alerts?.items || []);
        const recList = Array.isArray(recent) ? recent : (recent?.content || recent?.items || []);

        body.innerHTML = `
          <div class="card mb-16">
            <h3>Dashboard Summary</h3>
            ${renderJsonBox(sum)}
          </div>
          <div class="grid-3 mb-16">
            <div class="card"><h4>Top Products</h4>${renderJsonBox(topList)}</div>
            <div class="card"><h4>Stock Alerts</h4>${renderJsonBox(alertList)}</div>
            <div class="card"><h4>Recent Transactions</h4>${renderJsonBox(recList)}</div>
          </div>
          <div class="card">
            <div class="flex-between mb-12">
              <h3>Interactive Report Runner (19 Endpoints)</h3>
              <button class="btn small secondary" id="rep-export-btn" type="button">Export Report</button>
            </div>
            <div class="flex-row gap-8 mb-12">
              <select id="rep-select">
                ${REPORT_TYPES.map(([k, label]) => `<option value="${esc(k)}">${esc(label)} (/reports/${esc(k)})</option>`).join('')}
              </select>
              <button class="btn primary" id="rep-run">Run Report</button>
            </div>
            <div id="rep-out"><p class="muted">Select a report above and click Run Report.</p></div>
          </div>
        `;
        body.querySelector('#rep-export-btn')?.addEventListener('click', async () => {
          try {
            const name = await api.download('/reports/export', 'sales-report.csv');
            toast(`Downloaded ${name}`, 'success');
          } catch (err) { toast(`Export failed: ${err.message}`, 'error'); }
        });
        body.querySelector('#rep-run').addEventListener('click', async () => {
          const slug = body.querySelector('#rep-select').value;
          try {
            const out = await api.get(`/reports/${slug}`);
            body.querySelector('#rep-out').innerHTML = renderJsonBox(out);
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'notif') {
      if (!state.accessToken) {
        body.innerHTML = '<div class="card">Please sign in to read notifications and preferences.</div>';
        return;
      }
      try {
        const [nRes, cntRes, prefRes] = await Promise.all([
          api.get('/notifications').catch(() => []),
          api.get('/notifications/unread-count').catch(() => ({ count: 0 })),
          api.get('/notifications/preferences').catch(() => ({})),
        ]);
        const list = Array.isArray(nRes) ? nRes : (nRes?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <div class="flex-between mb-12">
                <h3>Notifications (Unread: ${esc(cntRes.count ?? cntRes.unreadCount ?? 0)})</h3>
                <button class="btn small secondary" id="notif-read-all">Mark All Read</button>
              </div>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'title', label: 'Title' },
                { key: 'message', label: 'Message' },
                { key: 'read', label: 'Read', render: (r) => statusBadge(r.read ? 'READ' : 'UNREAD') },
                { key: 'actions', label: 'Action', render: (r) => `<button class="btn small secondary n-read" data-id="${esc(r.id)}">Mark Read</button>` },
              ], list)}
            </div>
            <div class="card">
              <h3>Notification Preferences & Device Token</h3>
              <form id="notif-pref-form">
                <label class="field"><span>Preferences JSON</span><textarea name="json" rows="5">${esc(JSON.stringify(prefRes, null, 2))}</textarea></label>
                <button class="btn primary small mt-8" type="submit">Update Preferences</button>
              </form>
              <hr />
              <form id="notif-tok-form" class="flex-row gap-8">
                <input name="token" placeholder="FCM / APNS device token..." required />
                <button class="btn secondary small" type="submit">Register Token</button>
              </form>
            </div>
          </div>
        `;
        body.querySelector('#notif-read-all').addEventListener('click', async () => {
          try { await api.patch('/notifications/read-all', {}); toast('All notifications marked read', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.n-read').forEach((b) => b.addEventListener('click', async () => {
          try { await api.patch(`/notifications/${b.dataset.id}/read`, {}); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelector('#notif-pref-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.put('/notifications/preferences', JSON.parse(new FormData(e.target).get('json'))); toast('Preferences saved', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#notif-tok-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.post('/notifications/device-token', { token: new FormData(e.target).get('token'), platform: 'WEB' }); toast('Device token registered', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'sync') {
      if (!state.accessToken) {
        body.innerHTML = '<div class="card">Please sign in to inspect Offline Sync state.</div>';
        return;
      }
      try {
        const [st, cp, conf] = await Promise.all([
          api.get('/sync/status').catch(() => ({})),
          api.get('/sync/checkpoint').catch(() => ({})),
          api.get('/sync/conflicts').catch(() => []),
        ]);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Sync Operations</h3>
              <div class="btn-row mb-12">
                <button class="btn primary small" id="sync-boot">Bootstrap (/sync/bootstrap)</button>
                <button class="btn secondary small" id="sync-pull">Pull Delta (/sync/pull)</button>
              </div>
              <div id="sync-out">${renderJsonBox({ status: st, checkpoint: cp })}</div>
            </div>
            <div class="card">
              <h3>Push Offline Batch & Conflicts</h3>
              <form id="sync-push-form">
                <label class="field"><span>Push Payload JSON</span><textarea name="json" rows="5">{"deviceId":"WEB-1","events":[]}</textarea></label>
                <button class="btn primary small mt-8" type="submit">Push (/sync/push)</button>
              </form>
              <hr />
              <h4>Conflicts</h4>
              ${renderJsonBox(conf)}
            </div>
          </div>
        `;
        body.querySelector('#sync-boot').addEventListener('click', async () => {
          try { body.querySelector('#sync-out').innerHTML = renderJsonBox(await api.get('/sync/bootstrap')); toast('Bootstrap loaded', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sync-pull').addEventListener('click', async () => {
          try { body.querySelector('#sync-out').innerHTML = renderJsonBox(await api.get('/sync/pull')); toast('Pull completed', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sync-push-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            const res = await api.post('/sync/push', JSON.parse(new FormData(e.target).get('json')));
            body.querySelector('#sync-out').innerHTML = renderJsonBox(res);
            toast('Sync push completed', 'success');
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'files') {
      body.innerHTML = `
        <div class="grid-2">
          <div class="card">
            <h3>Upload File (/files/upload)</h3>
            <form id="file-up-form" class="flex-row gap-8">
              <input type="file" name="file" required />
              <button class="btn primary" type="submit">Upload File</button>
            </form>
            <div id="file-up-res" class="mt-12"></div>
          </div>
          <div class="card">
            <h3>Fetch / Delete File by ID (/files/{id})</h3>
            <div class="flex-row gap-8">
              <input id="file-lookup-id" placeholder="File ID" type="number" />
              <button class="btn secondary" id="file-get-btn">Preview URL</button>
              <button class="btn danger" id="file-del-btn">Delete File</button>
            </div>
            <div id="file-preview" class="mt-12"></div>
          </div>
        </div>
      `;
      body.querySelector('#file-up-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          const res = await api.upload('/files/upload', new FormData(e.target));
          body.querySelector('#file-up-res').innerHTML = renderJsonBox(res);
          toast('File uploaded!', 'success');
        } catch (err) { toast(err.message, 'error'); }
      });
      body.querySelector('#file-get-btn').addEventListener('click', async () => {
        const id = body.querySelector('#file-lookup-id').value;
        if (!id) return;
        try {
          const name = await api.download(`/files/${id}`, `file-${id}`);
          body.querySelector('#file-preview').innerHTML = `<span class="small muted">Downloaded ${esc(name)}</span>`;
          toast(`Downloaded ${name}`, 'success');
        } catch (err) { toast(`Download failed: ${err.message}`, 'error'); }
      });
      body.querySelector('#file-del-btn').addEventListener('click', async () => {
        const id = body.querySelector('#file-lookup-id').value;
        if (!id) return;
        try { await api.del(`/files/${id}`); toast(`File #${id} deleted`, 'info'); } catch (err) { toast(err.message, 'error'); }
      });
    } else if (currentTab === 'system') {
      try {
        const [h, v, cfg, upd, mnt] = await Promise.all([
          api.get('/health', null, { auth: false }).catch((e) => ({ error: e.message })),
          api.get('/version', null, { auth: false }).catch(() => ({})),
          api.get('/app/config', null, { auth: false }).catch(() => ({})),
          api.get('/app/update-check', null, { auth: false }).catch(() => ({})),
          api.get('/app/maintenance-status', null, { auth: false }).catch(() => ({})),
        ]);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Backend Health, Version & App Config</h3>
              ${renderJsonBox({ health: h, version: v, config: cfg, updateCheck: upd, maintenance: mnt })}
            </div>
            <div class="card">
              <h3>Payment Webhook Simulator (/webhooks/payments/{provider})</h3>
              <form id="wh-form">
                <label class="field"><span>Provider</span><select name="provider"><option value="paytm">paytm</option><option value="razorpay">razorpay</option><option value="stripe">stripe</option></select></label>
                <label class="field"><span>Webhook JSON Payload</span><textarea name="json" rows="6">{"event":"PAYMENT_SUCCESS","transactionId":"TXN-DEMO-1","amount":100.0,"status":"SUCCESS"}</textarea></label>
                <button class="btn primary mt-8" type="submit">Send Webhook Event</button>
              </form>
              <div id="wh-res" class="mt-12"></div>
            </div>
          </div>
        `;
        body.querySelector('#wh-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v2 = formValues(e.target);
          try {
            const res = await api.post(`/webhooks/payments/${v2.provider}`, JSON.parse(v2.json), { auth: false });
            body.querySelector('#wh-res').innerHTML = renderJsonBox(res);
            toast('Webhook delivered!', 'success');
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    }
  }

  await loadTab();
}
