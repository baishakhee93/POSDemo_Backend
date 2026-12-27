import { api, state, subscribe, clearAuthSession, setBaseUrl, hasRole } from './api.js';
import { esc, toast, avatarImg } from './ui.js';
import { ALL_ENDPOINTS } from './endpoints.js';
import { renderStorefront } from './views/storefront.js';
import { renderAuth } from './views/auth.js';
import { renderAdmin } from './views/admin.js';
import { renderVendor } from './views/vendor.js';
import { renderCustomer } from './views/customer.js';
import { renderPos } from './views/pos.js';
import { renderCatalogInventory } from './views/catalog_inventory.js';
import { renderAnalyticsSystem } from './views/analytics_system.js';
import { renderApiExplorer } from './views/api_explorer.js';

const NAV_ITEMS = [
  { id: 'storefront', label: 'Guest Storefront', badge: 'Public', roles: null, render: renderStorefront },
  { id: 'auth', label: 'Auth & My Profile', badge: 'Account', roles: null, render: renderAuth },
  { id: 'admin', label: 'Super Admin Portal', badge: 'Admin', roles: ['SUPER_ADMIN', 'ADMIN'], render: renderAdmin },
  { id: 'vendor', label: 'Vendor Portal', badge: 'Vendor', roles: ['SUPER_ADMIN', 'ADMIN', 'VENDOR', 'VENDOR_STAFF'], render: renderVendor },
  { id: 'customer', label: 'Customer Cart & Orders', badge: 'Shopper', roles: ['SUPER_ADMIN', 'ADMIN', 'CUSTOMER'], render: renderCustomer },
  { id: 'pos', label: 'POS Register & Billing', badge: 'Cashier', roles: ['SUPER_ADMIN', 'ADMIN', 'CASHIER', 'MANAGER'], render: renderPos },
  { id: 'catalog', label: 'Catalog, Inventory & GST', badge: 'Ops', roles: ['SUPER_ADMIN', 'ADMIN', 'VENDOR', 'VENDOR_STAFF', 'CASHIER', 'MANAGER'], render: renderCatalogInventory },
  { id: 'analytics', label: 'Reports, Sync & Health', badge: 'System', roles: ['SUPER_ADMIN', 'ADMIN', 'CASHIER', 'MANAGER'], render: renderAnalyticsSystem },
  { id: 'explorer', label: 'All API Explorer', badge: `${ALL_ENDPOINTS.length} APIs`, roles: null, render: renderApiExplorer },
];

function getVisibleNavItems() {
  return NAV_ITEMS.filter((item) => {
    if (!item.roles) return true;
    if (!state.user) return false;
    return item.roles.some((r) => hasRole(r) || hasRole(`ROLE_${r}`));
  });
}

function getActiveNav(visibleNavs) {
  const activeNav = visibleNavs.find((n) => n.id === state.activeView)
    || visibleNavs.find((n) => n.id === 'storefront')
    || visibleNavs[0];
  if (activeNav && state.activeView !== activeNav.id) {
    state.activeView = activeNav.id;
  }
  return activeNav;
}

const appEl = document.getElementById('app');

function renderShell() {
  const user = state.user;
  const visibleNavs = getVisibleNavItems();
  const activeNav = getActiveNav(visibleNavs);

  appEl.innerHTML = `
    <div class="layout">
      <aside class="sidebar">
        <div class="brand-box">
          <div class="brand-logo">POS</div>
          <div>
            <strong>Multi-Store POS</strong>
            <div class="small muted">37 Modules • ${ALL_ENDPOINTS.length} APIs</div>
          </div>
        </div>

        <nav class="nav-list">
          ${visibleNavs.map((item) => `
            <button class="nav-item ${item.id === activeNav.id ? 'active' : ''}" data-view="${esc(item.id)}">
              <span>${esc(item.label)}</span>
              <span class="nav-pill">${esc(item.badge)}</span>
            </button>
          `).join('')}
        </nav>

        <div class="sidebar-footer">
          <label class="field">
            <span class="small muted">API Base URL</span>
            <input id="base-url-input" value="${esc(state.baseUrl)}" />
          </label>
          <button class="btn secondary small mt-8 w-full" id="save-base-url">Apply Base URL</button>
        </div>
      </aside>

      <div class="main-col">
        <header class="topbar">
          <div class="flex-row gap-8">
            <h1 class="topbar-title">${esc(activeNav.label)}</h1>
          </div>
          <div class="flex-row gap-12">
            <button class="btn secondary small" id="tb-health">Backend Health</button>
            ${user ? `
              <div class="user-chip">
                ${avatarImg(user.imageUrl, user.fullName || user.email, 32)}
                <div>
                  <div class="small"><strong>${esc(user.fullName || user.email)}</strong></div>
                  <div class="tiny muted">${esc((user.roles || []).join(', '))}</div>
                </div>
              </div>
              <button class="btn danger small" id="tb-logout">Logout</button>
            ` : `
              <button class="btn primary small" id="tb-login">Sign In</button>
            `}
          </div>
        </header>

        <main id="view-root" class="view-root"></main>
      </div>
    </div>
  `;

  appEl.querySelectorAll('.nav-item').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.activeView = btn.dataset.view;
      renderApp();
    });
  });

  appEl.querySelector('#save-base-url').addEventListener('click', () => {
    const val = appEl.querySelector('#base-url-input').value;
    setBaseUrl(val);
    toast(`API Base URL set to ${state.baseUrl}`, 'success');
    renderApp();
  });

  appEl.querySelector('#tb-health').addEventListener('click', async () => {
    try {
      const h = await api.get('/health', null, { auth: false });
      toast(`Backend Online: ${JSON.stringify(h)}`, 'success');
    } catch (err) {
      toast(`Backend unreachable at ${state.baseUrl}: ${err.message}`, 'error');
    }
  });

  appEl.querySelector('#tb-login')?.addEventListener('click', () => {
    state.activeView = 'auth';
    renderApp();
  });

  appEl.querySelector('#tb-logout')?.addEventListener('click', async () => {
    try { await api.post('/auth/logout', {}); } catch { /* ignore */ }
    clearAuthSession();
    toast('Signed out.', 'info');
  });
}

let renderSeq = 0;

async function renderApp() {
  const seq = ++renderSeq;
  renderShell();
  const root = document.getElementById('view-root');
  if (!root || seq !== renderSeq) return;
  const visibleNavs = getVisibleNavItems();
  const activeNav = getActiveNav(visibleNavs);
  try {
    await activeNav.render(root);
  } catch (err) {
    if (seq === renderSeq && root) {
      root.innerHTML = `<div class="card error-box">Failed to load view: ${esc(err?.message || String(err))}</div>`;
    }
  }
}

subscribe(() => {
  renderApp();
});

renderApp();
