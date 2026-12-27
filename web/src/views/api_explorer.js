import { api, state } from '../api.js';
import { esc, toast, renderJsonBox } from '../ui.js';
import { MODULES, ALL_ENDPOINTS } from '../endpoints.js';

export async function renderApiExplorer(root) {
  let selected = ALL_ENDPOINTS[0];
  let filterText = '';
  let filterModule = 'ALL';

  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Full 37-Module / ${ALL_ENDPOINTS.length}-Endpoint Interactive API Explorer</h2>
        <p class="muted">Search, inspect, and invoke any backend endpoint live with custom path variables, query string, JSON body, or multipart file upload.</p>
      </div>
      <span class="badge badge-info">${ALL_ENDPOINTS.length} Endpoints Ready</span>
    </div>

    <div class="grid-explorer">
      <div class="card explorer-sidebar">
        <label class="field">
          <span>Search Method / Path / Description</span>
          <input id="exp-search" type="search" placeholder="e.g. /vendor/products or POST..." />
        </label>
        <label class="field mt-8">
          <span>Module Filter</span>
          <select id="exp-mod">
            <option value="ALL">All Modules (${ALL_ENDPOINTS.length})</option>
            ${MODULES.map((m) => `<option value="${esc(m.name)}">${esc(m.name)}</option>`).join('')}
          </select>
        </label>
        <div class="btn-row mt-8">
          <button class="btn secondary small exp-jump" type="button" data-jump="/products/bulk-import">Bulk: Master</button>
          <button class="btn secondary small exp-jump" type="button" data-jump="/vendor/products/bulk-import">Bulk: Vendor</button>
        </div>
        <div id="exp-list" class="explorer-list mt-12"></div>
      </div>

      <div class="card explorer-runner">
        <div id="exp-runner-head"></div>
        <form id="exp-run-form" class="mt-12">
          <div class="grid-3">
            <label class="field"><span>HTTP Method</span>
              <select name="method" id="exp-method">
                <option value="GET">GET</option>
                <option value="POST">POST</option>
                <option value="PUT">PUT</option>
                <option value="PATCH">PATCH</option>
                <option value="DELETE">DELETE</option>
              </select>
            </label>
            <label class="field col-span-2"><span>Resolved Endpoint Path</span>
              <input name="path" id="exp-path" required />
            </label>
          </div>
          <label class="field mt-8"><span>Query String (optional, e.g. q=coffee&page=0&size=10)</span>
            <input name="query" id="exp-query" placeholder="page=0&size=20" />
          </label>
          <div id="exp-structure-hint" class="small muted mt-8"></div>
          <label class="field mt-8"><span>JSON Body (optional)</span>
            <textarea name="body" id="exp-body" rows="8"></textarea>
          </label>
          <div class="grid-2 mt-8">
            <label class="field"><span>Multipart File (optional, overrides JSON if selected)</span>
              <input type="file" name="file" id="exp-file" />
            </label>
            <label class="field flex-row gap-8 align-end">
              <input type="checkbox" id="exp-auth" checked style="width:auto" />
              <span>Attach JWT Bearer Token</span>
            </label>
          </div>
          <div class="btn-row mt-12">
            <button class="btn primary" type="submit">Send Request</button>
            <button class="btn secondary" type="button" id="exp-clear-file">Clear File</button>
          </div>
        </form>
        <hr />
        <div class="flex-between mb-8">
          <h4>Response</h4>
          <span id="exp-meta" class="small muted">Idle</span>
        </div>
        <div id="exp-output"><p class="muted">Select an endpoint and click Send Request.</p></div>
      </div>
    </div>
  `;

  function renderList() {
    const listBox = root.querySelector('#exp-list');
    const q = filterText.trim().toLowerCase();
    const visibleMods = MODULES.filter((m) => filterModule === 'ALL' || m.name === filterModule);

    const html = visibleMods.map((m) => {
      const items = m.items.filter((it) => {
        if (!q) return true;
        return `${it.method} ${it.path} ${it.desc} ${it.module}`.toLowerCase().includes(q);
      });
      if (!items.length) return '';
      return `
        <div class="exp-group">
          <div class="exp-group-title">${esc(m.name)} (${items.length})</div>
          ${items.map((it) => {
            const active = selected && selected.method === it.method && selected.path === it.path;
            return `
              <button class="exp-item ${active ? 'active' : ''}" data-method="${esc(it.method)}" data-path="${esc(it.path)}">
                <span class="method-pill method-${esc(it.method)}">${esc(it.method)}</span>
                <span class="exp-item-meta">
                  <span class="exp-item-path">${esc(it.path)}</span>
                  <span class="exp-item-desc">${esc(it.desc)}</span>
                </span>
              </button>
            `;
          }).join('')}
        </div>
      `;
    }).join('') || '<p class="muted small">No endpoints match filter.</p>';

    listBox.innerHTML = html;
    listBox.querySelectorAll('.exp-item').forEach((btn) => {
      btn.addEventListener('click', () => {
        const found = ALL_ENDPOINTS.find((x) => x.method === btn.dataset.method && x.path === btn.dataset.path);
        if (found) selectEndpoint(found);
      });
    });
  }

  function selectEndpoint(ep) {
    selected = ep;
    root.querySelector('#exp-runner-head').innerHTML = `
      <div class="flex-between">
        <div>
          <span class="method-pill method-${esc(ep.method)}">${esc(ep.method)}</span>
          <strong class="ml-8">${esc(ep.path)}</strong>
        </div>
        <span class="small muted">${esc(ep.module)}</span>
      </div>
      <p class="muted small mt-4">${esc(ep.desc)}</p>
    `;
    root.querySelector('#exp-method').value = ep.method;
    root.querySelector('#exp-path').value = ep.path;
    root.querySelector('#exp-query').value = ep.path.includes('/search') ? 'q=test&page=0&size=10' : '';
    root.querySelector('#exp-body').value = ep.sample ? JSON.stringify(ep.sample, null, 2) : '';
    const hintEl = root.querySelector('#exp-structure-hint');
    if (ep.method === 'GET' || ep.method === 'DELETE') {
      hintEl.innerHTML = 'Request Structure: <code>No JSON body</code> (uses URL path & query parameters)';
    } else if (Array.isArray(ep.sample)) {
      hintEl.innerHTML = 'Request Structure: <code>JSON Array [ { ... }, { ... } ]</code> — add multiple objects inside the top-level square brackets.';
    } else if (ep.path.includes('/image') || ep.path.includes('/files/')) {
      hintEl.innerHTML = 'Request Structure: Select a <code>Multipart File</code> below or provide <code>{"imageUrl": "..."}</code> JSON.';
    } else {
      hintEl.innerHTML = 'Request Structure: <code>JSON Object { ... }</code>';
    }
    root.querySelector('#exp-auth').checked = !ep.isPublic || Boolean(state.accessToken);
    renderList();
  }

  root.querySelectorAll('.exp-jump').forEach((btn) => {
    btn.addEventListener('click', () => {
      const target = btn.dataset.jump;
      const ep = ALL_ENDPOINTS.find((x) => x.path === target);
      if (ep) {
        filterModule = 'ALL';
        filterText = target;
        root.querySelector('#exp-mod').value = 'ALL';
        root.querySelector('#exp-search').value = target;
        selectEndpoint(ep);
      }
    });
  });

  root.querySelector('#exp-search').addEventListener('input', (e) => {
    filterText = e.target.value;
    renderList();
  });
  root.querySelector('#exp-mod').addEventListener('change', (e) => {
    filterModule = e.target.value;
    renderList();
  });
  root.querySelector('#exp-clear-file').addEventListener('click', () => {
    root.querySelector('#exp-file').value = '';
  });

  root.querySelector('#exp-run-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const method = root.querySelector('#exp-method').value;
    const rawPath = root.querySelector('#exp-path').value.trim();
    const queryStr = root.querySelector('#exp-query').value.trim();
    const bodyText = root.querySelector('#exp-body').value.trim();
    const fileInput = root.querySelector('#exp-file');
    const useAuth = root.querySelector('#exp-auth').checked;
    const meta = root.querySelector('#exp-meta');
    const out = root.querySelector('#exp-output');

    if (rawPath.includes('{')) {
      toast('Replace {id} placeholders in Resolved Endpoint Path with actual numeric/string IDs before running.', 'warning');
      return;
    }

    const queryObj = {};
    if (queryStr) {
      new URLSearchParams(queryStr).forEach((v, k) => {
        queryObj[k] = v;
      });
    }

    const t0 = performance.now();
    meta.textContent = 'Running...';
    try {
      let res;
      if (fileInput.files && fileInput.files.length > 0) {
        const fd = new FormData();
        if (bodyText && method !== 'GET' && method !== 'DELETE') {
          try {
            const parsed = JSON.parse(bodyText);
            if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
              Object.entries(parsed).forEach(([k, val]) => {
                if (val !== null && val !== undefined && typeof val !== 'object') {
                  fd.append(k, String(val));
                }
              });
            }
          } catch { /* ignore non-JSON body when uploading file */ }
        }
        fd.append('file', fileInput.files[0]);
        res = await api.upload(rawPath, fd, { method, query: queryObj, auth: useAuth });
      } else {
        let parsedBody;
        if (bodyText && method !== 'GET' && method !== 'DELETE') {
          parsedBody = JSON.parse(bodyText);
        }
        res = await api.request(rawPath, { method, query: queryObj, body: parsedBody, auth: useAuth });
      }
      const ms = Math.round(performance.now() - t0);
      meta.textContent = `200 OK • ${ms} ms`;
      out.innerHTML = renderJsonBox(res);
    } catch (err) {
      const ms = Math.round(performance.now() - t0);
      meta.textContent = `Error (${err.status || 'ERR'}) • ${ms} ms`;
      out.innerHTML = `<div class="error-box mb-8">${esc(err.message)}</div>${err.payload ? renderJsonBox(err.payload) : ''}`;
    }
  });

  selectEndpoint(selected);
}
