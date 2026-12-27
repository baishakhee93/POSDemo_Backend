import { api, state, resolveFileUrl } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, openModal, closeModal,
  formValues, numOrNull, strOrNull, renderDataTable, renderJsonBox, avatarImg,
} from '../ui.js';

export async function renderAdmin(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Super Admin & Platform Control Center</h2>
        <p class="muted">Manage vendor approvals (with Category, Owner, Address, Store Value, Password & Image), vendor products, users, deletions, orders, disputes, payouts, RBAC, stores, devices, audit logs, settings & SaaS plans.</p>
      </div>
      <button class="btn secondary" id="adm-reload">Refresh Tab</button>
    </div>

    <div class="tabs" id="adm-tabs">
      <button class="tab active" data-tab="overview">Dashboard & Activity</button>
      <button class="tab" data-tab="vendors">Vendors & Vendor Products</button>
      <button class="tab" data-tab="customers">Customer Approvals</button>
      <button class="tab" data-tab="ops">Deletions, Orders, Disputes & Payouts</button>
      <button class="tab" data-tab="users">Users & Roles/Permissions</button>
      <button class="tab" data-tab="infra">Orgs, Stores, Devices & Terminals</button>
      <button class="tab" data-tab="platform">Audit, Settings & SaaS Plans</button>
    </div>

    <div id="adm-body"></div>
  `;

  let currentTab = 'overview';
  const body = root.querySelector('#adm-body');
  const tabs = root.querySelectorAll('#adm-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#adm-reload').addEventListener('click', loadTab);

  async function loadTab() {
    if (!state.accessToken) {
      body.innerHTML = '<div class="card">Please sign in as <strong>Super Admin</strong> (`admin@pos.local` / `Admin@123`) to access this portal.</div>';
      return;
    }
    body.innerHTML = '<div class="card">Loading...</div>';

    if (currentTab === 'overview') {
      try {
        const [dash, activity] = await Promise.all([
          api.get('/admin/dashboard'),
          api.get('/admin/activity').catch(() => []),
        ]);
        const actList = Array.isArray(activity) ? activity : (activity?.content || []);
        const kpis = [
          ['Total Vendors', dash.vendorTotal ?? dash.totalVendors ?? dash.vendorsCount ?? '-'],
          ['Total Customers', dash.userTotal ?? dash.totalUsers ?? dash.usersCount ?? '-'],
          ['Pending Approvals', dash.pendingApprovals ?? dash.pendingVendors ?? '-'],
          ['Sales Total', dash.salesTotal != null ? money(dash.salesTotal) : (dash.totalRevenue != null ? money(dash.totalRevenue) : '-')],
        ];
        const recentRows = actList.length ? actList : (Array.isArray(dash.recentActivity) ? dash.recentActivity : []);
        body.innerHTML = `
          <div class="kpi-grid">${kpis.map(([label, val]) => `
            <div class="card kpi-card"><div class="muted small">${esc(label)}</div><div class="kpi-val">${esc(val)}</div></div>
          `).join('')}</div>
          <div class="card mt-16">
            <h3>Recent Platform Activity</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'type', label: 'Type', render: (r) => esc(r.type || r.action || r.entityType || '-') },
              { key: 'description', label: 'Details', render: (r) => esc(r.description || r.summary || r.details || r.message || '-') },
              { key: 'actorEmail', label: 'Actor', render: (r) => esc(r.actorEmail || r.userEmail || r.actor || '-') },
              { key: 'createdAt', label: 'Time', render: (r) => fmtDate(r.createdAt || r.timestamp) },
            ], recentRows, 'No recent activity.')}
          </div>
          <div class="card mt-16">
            <h4>Raw Dashboard Snapshot</h4>
            ${renderJsonBox(dash)}
          </div>
        `;
      } catch (err) {
        body.innerHTML = `<div class="card error-box">Failed to load admin overview: ${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'vendors') {
      try {
        const res = await api.get('/admin/vendors');
        const vendors = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="card">
            <div class="flex-between mb-12">
              <h3>Vendors (${vendors.length})</h3>
              <span class="small muted">Click "Review & Products" to inspect Password, Category, Owner, Address, Store Value, Image, and Vendor Products.</span>
            </div>
            ${renderDataTable([
              { key: 'image', label: 'Avatar', render: (r) => avatarImg(r.imageUrl || r.storeImageUrl, r.storeName || r.ownerName || r.email, 34) },
              { key: 'id', label: 'ID' },
              { key: 'storeName', label: 'Store', render: (r) => `<strong>${esc(r.storeName || r.fullName || '-')}</strong>` },
              { key: 'ownerName', label: 'Owner', render: (r) => esc(r.ownerName || r.fullName || '-') },
              { key: 'category', label: 'Category', render: (r) => esc(r.category || r.businessCategory || '-') },
              { key: 'email', label: 'Email' },
              { key: 'phone', label: 'Phone' },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.approvalStatus || r.status || (r.active ? 'ACTIVE' : 'PENDING')) },
              {
                key: 'actions',
                label: 'Actions',
                render: (r) => `
                  <div class="btn-row">
                    <button class="btn small primary v-review" data-id="${esc(r.id)}">Review & Products</button>
                    <button class="btn small secondary v-approve" data-id="${esc(r.id)}">Approve</button>
                    <button class="btn small danger v-del" data-id="${esc(r.id)}">Delete</button>
                  </div>`,
              },
            ], vendors, 'No vendors registered.')}
          </div>
        `;

        body.querySelectorAll('.v-review').forEach((b) => b.addEventListener('click', () => openVendorReviewModal(b.dataset.id)));
        body.querySelectorAll('.v-approve').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.post(`/admin/vendors/${b.dataset.id}/decisions`, { status: 'APPROVED', reason: 'Approved from Admin Portal' });
            toast('Vendor approved!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.v-del').forEach((b) => b.addEventListener('click', async () => {
          if (!confirm(`Delete vendor #${b.dataset.id}?`)) return;
          try {
            await api.del(`/admin/vendors/${b.dataset.id}`);
            toast('Vendor deleted.', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'customers') {
      try {
        const res = await api.get('/admin/users');
        const users = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="card">
            <h3>Customer / User Approvals (${users.length})</h3>
            ${renderDataTable([
              { key: 'image', label: 'Photo', render: (r) => avatarImg(r.imageUrl, r.name || r.fullName || r.email, 32) },
              { key: 'id', label: 'ID' },
              { key: 'name', label: 'Full Name', render: (r) => esc(r.name || r.fullName || '-') },
              { key: 'email', label: 'Email' },
              { key: 'phone', label: 'Phone' },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.status || r.approvalStatus || r.accountStatus || (r.active ? 'ACTIVE' : 'PENDING')) },
              {
                key: 'actions',
                label: 'Actions',
                render: (r) => `<div class="btn-row">
                  <button class="btn small primary cu-detail" data-id="${esc(r.id)}">View / Password / Image</button>
                  <button class="btn small secondary cu-approve" data-id="${esc(r.id)}">Approve</button>
                  <button class="btn small danger cu-del" data-id="${esc(r.id)}">Delete</button>
                </div>`,
              },
            ], users)}
          </div>
        `;
        body.querySelectorAll('.cu-detail').forEach((b) => b.addEventListener('click', () => openCustomerAdminModal(b.dataset.id)));
        body.querySelectorAll('.cu-approve').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.post(`/admin/users/${b.dataset.id}/decisions`, { status: 'APPROVED', reason: 'Approved' });
            toast('User approved!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.cu-del').forEach((b) => b.addEventListener('click', async () => {
          if (!confirm(`Delete user #${b.dataset.id}?`)) return;
          try {
            await api.del(`/admin/users/${b.dataset.id}`);
            toast('User deleted.', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'ops') {
      try {
        const [delRes, ordRes, dispRes, payRes] = await Promise.all([
          api.get('/admin/deletion-requests').catch(() => []),
          api.get('/admin/orders').catch(() => []),
          api.get('/admin/disputes').catch(() => []),
          api.get('/admin/payouts').catch(() => []),
        ]);
        const dels = Array.isArray(delRes) ? delRes : (delRes?.content || []);
        const ords = Array.isArray(ordRes)
          ? ordRes
          : [
              ...(Array.isArray(ordRes?.marketplaceOrders) ? ordRes.marketplaceOrders : []),
              ...(Array.isArray(ordRes?.posOrders?.content) ? ordRes.posOrders.content : []),
            ];
        const disps = Array.isArray(dispRes) ? dispRes : (dispRes?.content || []);
        const pays = Array.isArray(payRes) ? payRes : (payRes?.content || []);

        body.innerHTML = `
          <div class="stack">
            <div class="card">
              <h3>Deletion Requests (${dels.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'userEmail', label: 'Account', render: (r) => esc(r.userEmail || r.email || r.userId || '-') },
                { key: 'reason', label: 'Reason' },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Decide', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small primary del-decide" data-id="${esc(r.id)}" data-dec="APPROVED">Approve</button>
                    <button class="btn small danger del-decide" data-id="${esc(r.id)}" data-dec="REJECTED">Reject</button>
                  </div>` },
              ], dels)}
            </div>

            <div class="card">
              <h3>Marketplace Orders (${ords.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'orderNumber', label: 'Order #' },
                { key: 'customerEmail', label: 'Customer', render: (r) => esc(r.customerEmail || r.customerName || '-') },
                { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'createdAt', label: 'Created', render: (r) => fmtDate(r.createdAt) },
              ], ords)}
            </div>

            <div class="card">
              <h3>Disputes (${disps.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'orderId', label: 'Order ID' },
                { key: 'reason', label: 'Reason', render: (r) => esc(r.reason || r.title || '-') },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Update', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small primary disp-resolve" data-id="${esc(r.id)}" data-st="RESOLVED">Resolve</button>
                    <button class="btn small secondary disp-resolve" data-id="${esc(r.id)}" data-st="DISPUTED">Mark Disputed</button>
                  </div>` },
              ], disps)}
            </div>

            <div class="card">
              <h3>Vendor Payouts (${pays.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'vendorId', label: 'Vendor / Store', render: (r) => esc(r.storeName || r.vendorName || r.vendorId || '-') },
                { key: 'amount', label: 'Amount', render: (r) => money(r.amount) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Transfer', render: (r) => `<button class="btn small primary payout-xfer" data-id="${esc(r.id)}">Mark Transferred</button>` },
              ], pays)}
            </div>
          </div>
        `;

        body.querySelectorAll('.del-decide').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.post(`/admin/deletion-requests/${b.dataset.id}/decisions`, { status: b.dataset.dec, reason: 'Reviewed by Super Admin' });
            toast(`Deletion request ${b.dataset.dec}`, 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.disp-resolve').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.patch(`/admin/disputes/${b.dataset.id}`, { status: b.dataset.st, resolution: 'Updated from Admin Portal' });
            toast(`Dispute -> ${b.dataset.st}`, 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.payout-xfer').forEach((b) => b.addEventListener('click', async () => {
          const ref = prompt('Bank transfer reference number:', `UTR-${Date.now()}`);
          if (!ref) return;
          try {
            await api.post(`/admin/payouts/${b.dataset.id}/transfer`, { transferReference: ref, referenceNumber: ref });
            toast('Payout transfer recorded!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'users') {
      try {
        const [uRes, rRes, pRes] = await Promise.all([
          api.get('/users'),
          api.get('/roles').catch(() => []),
          api.get('/permissions').catch(() => []),
        ]);
        const users = Array.isArray(uRes) ? uRes : (uRes?.content || []);
        const roles = Array.isArray(rRes) ? rRes : (rRes?.content || []);
        const perms = Array.isArray(pRes) ? pRes : (pRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Create System User (/users)</h3>
              <form id="create-user-form" class="grid-2">
                <label class="field"><span>Full Name *</span><input name="fullName" required /></label>
                <label class="field"><span>Email *</span><input name="email" type="email" required /></label>
                <label class="field"><span>Phone</span><input name="phone" /></label>
                <label class="field"><span>Password *</span><input name="password" type="password" required /></label>
                <label class="field"><span>PIN Code</span><input name="pin" placeholder="1234" /></label>
                <label class="field"><span>Role</span>
                  <select name="roleId">
                    <option value="">-- Optional --</option>
                    ${roles.map((r) => `<option value="${esc(r.id)}">${esc(r.name)}</option>`).join('')}
                  </select>
                </label>
                <div class="col-span-2"><button class="btn primary" type="submit">Create User</button></div>
              </form>
            </div>
            <div class="card">
              <h3>Create Role (/roles)</h3>
              <form id="create-role-form" class="grid-2">
                <label class="field"><span>Role Name *</span><input name="name" required placeholder="MANAGER" /></label>
                <label class="field"><span>Description</span><input name="description" placeholder="Store Manager" /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Create Role</button></div>
              </form>
              <hr />
              <p class="small muted">Available Permissions (${perms.length}): ${perms.slice(0, 12).map((p) => esc(p.code || p.name)).join(', ')}${perms.length > 12 ? '...' : ''}</p>
            </div>
          </div>
          <div class="card mt-16">
            <h3>All System Users (${users.length})</h3>
            ${renderDataTable([
              { key: 'photo', label: 'Photo', render: (r) => avatarImg(r.imageUrl, r.fullName || r.email, 32) },
              { key: 'id', label: 'ID' },
              { key: 'fullName', label: 'Name' },
              { key: 'email', label: 'Email' },
              { key: 'roles', label: 'Roles', render: (r) => esc((r.roles || []).join(', ')) },
              { key: 'active', label: 'Status', render: (r) => statusBadge(r.active ? 'ACTIVE' : 'INACTIVE') },
              { key: 'actions', label: 'Manage', render: (r) => `
                <div class="btn-row">
                  <button class="btn small secondary u-toggle" data-id="${esc(r.id)}" data-active="${!r.active}">${r.active ? 'Disable' : 'Enable'}</button>
                  <button class="btn small secondary u-pass" data-id="${esc(r.id)}">Password</button>
                  <button class="btn small secondary u-pin" data-id="${esc(r.id)}">Reset PIN</button>
                  <button class="btn small danger u-del" data-id="${esc(r.id)}">Delete</button>
                </div>` },
            ], users)}
          </div>
          <div class="card mt-16">
            <h3>Roles (${roles.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'name', label: 'Name' },
              { key: 'description', label: 'Description' },
              { key: 'actions', label: 'Permissions', render: (r) => `<button class="btn small secondary r-perms" data-id="${esc(r.id)}">View Perms</button>` },
            ], roles)}
          </div>
        `;

        body.querySelector('#create-user-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/users', {
              fullName: v.fullName,
              email: v.email,
              phone: strOrNull(v.phone),
              password: v.password,
              pin: strOrNull(v.pin),
              roleIds: v.roleId ? [Number(v.roleId)] : [],
            });
            toast('User created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });

        body.querySelector('#create-role-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/roles', v);
            toast('Role created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });

        body.querySelectorAll('.u-toggle').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.patch(`/users/${b.dataset.id}/status`, { active: b.dataset.active === 'true' });
            toast('Status updated', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.u-pass').forEach((b) => b.addEventListener('click', async () => {
          const newPassword = prompt('New password for user:');
          if (!newPassword) return;
          try {
            await api.put(`/users/${b.dataset.id}/password`, { newPassword });
            toast('Password updated!', 'success');
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.u-pin').forEach((b) => b.addEventListener('click', async () => {
          const pin = prompt('New 4-digit PIN:', '1234');
          if (!pin) return;
          try {
            await api.post(`/users/${b.dataset.id}/reset-pin`, { newPin: pin });
            toast('PIN reset!', 'success');
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.u-del').forEach((b) => b.addEventListener('click', async () => {
          if (!confirm(`Delete user #${b.dataset.id}?`)) return;
          try {
            await api.del(`/users/${b.dataset.id}`);
            toast('User deleted', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.r-perms').forEach((b) => b.addEventListener('click', async () => {
          try {
            const rp = await api.get(`/roles/${b.dataset.id}/permissions`);
            openModal(`Role #${b.dataset.id} Permissions`, renderJsonBox(rp));
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'infra') {
      try {
        const [orgRes, storeRes, devRes, termRes] = await Promise.all([
          api.get('/organizations').catch(() => []),
          api.get('/stores').catch(() => []),
          api.get('/devices').catch(() => []),
          api.get('/terminals').catch(() => []),
        ]);
        const orgs = Array.isArray(orgRes) ? orgRes : (orgRes?.content || []);
        const stores = Array.isArray(storeRes) ? storeRes : (storeRes?.content || []);
        const devs = Array.isArray(devRes) ? devRes : (devRes?.content || []);
        const terms = Array.isArray(termRes) ? termRes : (termRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Organizations (${orgs.length})</h3>
              <form id="org-form" class="grid-2 mb-12">
                <label class="field"><span>Name *</span><input name="name" required /></label>
                <label class="field"><span>Code *</span><input name="code" required /></label>
                <label class="field"><span>Tax ID / GSTIN</span><input name="taxIdGstin" /></label>
                <label class="field"><span>Currency</span><input name="currencyCode" value="INR" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Organization</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'code', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'currencyCode', label: 'Curr' }], orgs)}
            </div>

            <div class="card">
              <h3>Stores (${stores.length})</h3>
              <form id="store-form" class="grid-2 mb-12">
                <label class="field"><span>Organization ID *</span><input name="organizationId" type="number" required value="${esc(orgs[0]?.id || 1)}" /></label>
                <label class="field"><span>Store Code *</span><input name="code" required placeholder="STR-02" /></label>
                <label class="field"><span>Store Name *</span><input name="name" required /></label>
                <label class="field"><span>Address / City</span><input name="address" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Store</button></div>
              </form>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'code', label: 'Code' },
                { key: 'name', label: 'Name' },
                { key: 'active', label: 'Status', render: (r) => statusBadge(r.active ? 'ACTIVE' : 'INACTIVE') },
                { key: 'summary', label: 'Summary', render: (r) => `<button class="btn small secondary st-sum" data-id="${esc(r.id)}">Summary</button>` },
              ], stores)}
            </div>
          </div>

          <div class="grid-2 mt-16">
            <div class="card">
              <h3>POS Devices (${devs.length})</h3>
              <form id="dev-form" class="grid-2 mb-12">
                <label class="field"><span>Device Name *</span><input name="deviceName" required /></label>
                <label class="field"><span>Device UUID *</span><input name="deviceUuid" required value="POS-${Date.now()}" /></label>
                <label class="field"><span>Store ID *</span><input name="storeId" type="number" value="${esc(stores[0]?.id || 1)}" /></label>
                <label class="field"><span>Platform *</span><input name="platform" required value="DESKTOP" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Register Device</button></div>
              </form>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'deviceName', label: 'Name' },
                { key: 'deviceUuid', label: 'UUID' },
                { key: 'actions', label: 'Actions', render: (r) => `<button class="btn small secondary dev-hb" data-id="${esc(r.id)}">Heartbeat</button>` },
              ], devs)}
            </div>

            <div class="card">
              <h3>Payment Terminals (${terms.length})</h3>
              <form id="term-form" class="grid-2 mb-12">
                <label class="field"><span>Terminal Name *</span><input name="name" required /></label>
                <label class="field"><span>Code *</span><input name="terminalCode" required /></label>
                <label class="field"><span>Store ID *</span><input name="storeId" type="number" value="${esc(stores[0]?.id || 1)}" /></label>
                <label class="field"><span>Provider</span><input name="provider" value="PAYTM" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Terminal</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'terminalCode', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'provider', label: 'Provider' }], terms)}
            </div>
          </div>
        `;

        body.querySelector('#org-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.post('/organizations', formValues(e.target)); toast('Organization created', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#store-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try { await api.post('/stores', { ...v, organizationId: Number(v.organizationId) }); toast('Store created', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#dev-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try { await api.post('/devices/register', { ...v, storeId: Number(v.storeId) }); toast('Device registered', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#term-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try { await api.post('/terminals', { ...v, storeId: Number(v.storeId) }); toast('Terminal created', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.st-sum').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Store #${b.dataset.id} Summary`, renderJsonBox(await api.get(`/stores/${b.dataset.id}/summary`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.dev-hb').forEach((b) => b.addEventListener('click', async () => {
          try { await api.post(`/devices/${b.dataset.id}/heartbeat`, {}); toast('Heartbeat sent!', 'success'); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'platform') {
      try {
        const [auditRes, setRes, planRes, curSubRes, featRes] = await Promise.all([
          api.get('/audit-logs').catch(() => []),
          api.get('/settings').catch(() => ({})),
          api.get('/plans').catch(() => []),
          api.get('/subscriptions/current').catch(() => null),
          api.get('/settings/features').catch(() => ({})),
        ]);
        const logs = Array.isArray(auditRes) ? auditRes : (auditRes?.content || []);
        const plans = Array.isArray(planRes) ? planRes : (planRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Global Settings & Feature Flags</h3>
              <form id="settings-form">
                <label class="field"><span>Settings JSON</span><textarea name="json" rows="6">${esc(JSON.stringify(setRes, null, 2))}</textarea></label>
                <button class="btn primary small mt-8" type="submit">Save Settings (/settings)</button>
              </form>
              <hr />
              <p class="small muted">Features: ${esc(JSON.stringify(featRes))}</p>
            </div>
            <div class="card">
              <h3>SaaS Subscription Plans (${plans.length})</h3>
              <p class="small">Current Subscription: ${curSubRes ? statusBadge(curSubRes.status) + ' ' + esc(curSubRes.planName || curSubRes.plan?.name || '') : 'None'}</p>
              <form id="plan-form" class="grid-2 mt-8 mb-12">
                <label class="field"><span>Plan Code *</span><input name="code" required placeholder="PRO" /></label>
                <label class="field"><span>Plan Name *</span><input name="name" required placeholder="Pro Plan" /></label>
                <label class="field"><span>Monthly Price *</span><input name="monthlyPrice" type="number" step="0.01" required /></label>
                <label class="field"><span>Max Stores</span><input name="maxStores" type="number" value="10" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Create Plan</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'code', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'monthlyPrice', label: 'Price', render: (r) => money(r.monthlyPrice) }], plans)}
            </div>
          </div>
          <div class="card mt-16">
            <div class="flex-between mb-12">
              <h3>Audit Logs (${logs.length})</h3>
              <button class="btn small secondary" id="adm-audit-export" type="button">Export CSV</button>
            </div>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'action', label: 'Action' },
              { key: 'entityType', label: 'Entity' },
              { key: 'actorEmail', label: 'Actor', render: (r) => esc(r.actorEmail || r.username || '-') },
              { key: 'createdAt', label: 'Time', render: (r) => fmtDate(r.createdAt) },
            ], logs)}
          </div>
        `;
        body.querySelector('#adm-audit-export')?.addEventListener('click', async () => {
          try {
            const name = await api.download('/audit-logs/export', 'audit-logs.csv');
            toast(`Downloaded ${name}`, 'success');
          } catch (err) { toast(`Export failed: ${err.message}`, 'error'); }
        });
        body.querySelector('#settings-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            const payload = JSON.parse(new FormData(e.target).get('json'));
            await api.put('/settings', payload);
            toast('Settings saved!', 'success');
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#plan-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/plans', { ...v, monthlyPrice: Number(v.monthlyPrice), maxStores: Number(v.maxStores) });
            toast('Plan created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    }
  }

  async function openVendorReviewModal(vendorId) {
    try {
      const [detail, vProducts, cats, brands] = await Promise.all([
        api.get(`/admin/vendors/${vendorId}`),
        api.get(`/admin/vendors/${vendorId}/products`).catch(() => []),
        api.get('/categories').catch(() => []),
        api.get('/brands').catch(() => []),
      ]);
      const prodList = Array.isArray(vProducts) ? vProducts : (vProducts?.content || []);
      const catOpts = (Array.isArray(cats) ? cats : cats?.content || []).map((c) => `<option value="${esc(c.id)}">${esc(c.name)}</option>`).join('');
      const brandOpts = (Array.isArray(brands) ? brands : brands?.content || []).map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('');

      const modal = openModal(`Vendor Review — ${detail.storeName || detail.ownerName || detail.email}`, `
        <div class="vendor-review-header card subcard">
          <div class="flex-row gap-12">
            ${avatarImg(detail.imageUrl || detail.storeImageUrl, detail.storeName || detail.ownerName, 56)}
            <div>
              <h3>${esc(detail.storeName || detail.ownerName || '-')}</h3>
              <div class="mt-4">${statusBadge(detail.approvalStatus || detail.status)}</div>
            </div>
          </div>
          <div class="review-detail-list mt-12">
            <div><span class="label">Category</span><strong>${esc(detail.category || detail.businessCategory || '-')}</strong></div>
            <div><span class="label">Owner Name</span><strong>${esc(detail.ownerName || detail.fullName || '-')}</strong></div>
            <div><span class="label">Phone</span><strong>${esc(detail.phone || '-')}</strong></div>
            <div><span class="label">Email</span><strong>${esc(detail.email || '-')}</strong></div>
            <div><span class="label">Business Address</span><strong>${esc(detail.businessAddress || detail.address || '-')}</strong></div>
            <div><span class="label">Store Value (Est.)</span><strong>${detail.storeValue != null || detail.estimatedStoreValue != null ? money(detail.storeValue ?? detail.estimatedStoreValue) : '-'}</strong></div>
            <div><span class="label">Password</span><strong>${esc(detail.password || detail.plainPassword || '(hidden)')}</strong></div>
            <div><span class="label">Requested On</span><strong>${fmtDate(detail.createdAt || detail.requestedOn)}</strong></div>
          </div>
          <div class="btn-row mt-12">
            <button class="btn primary vr-dec" data-dec="APPROVED">Approve</button>
            <button class="btn danger vr-dec" data-dec="REJECTED">Reject</button>
            <button class="btn secondary vr-dec" data-dec="SUSPENDED">Suspend</button>
          </div>
        </div>

        <div class="grid-2 mt-12">
          <form id="vr-pass-form" class="card subcard">
            <h4>Change Vendor Password</h4>
            <label class="field"><span>New Password</span><input name="newPassword" type="password" required /></label>
            <button class="btn secondary small mt-8" type="submit">Update Password</button>
          </form>
          <form id="vr-img-form" class="card subcard">
            <h4>Upload Vendor Image</h4>
            <input type="file" name="file" accept="image/*" required />
            <button class="btn secondary small mt-8" type="submit">Upload Image</button>
          </form>
        </div>

        <div class="card subcard mt-12">
          <div class="flex-between mb-8">
            <h4>Vendor Products (${prodList.length})</h4>
          </div>
          <form id="vr-add-prod" class="grid-3 mb-12">
            <label class="field"><span>Product Name *</span><input name="name" required /></label>
            <label class="field"><span>SKU *</span><input name="sku" required /></label>
            <label class="field"><span>Barcode</span><input name="barcode" /></label>
            <label class="field"><span>Price *</span><input name="price" type="number" step="0.01" required /></label>
            <label class="field"><span>Stock *</span><input name="stockQuantity" type="number" value="10" required /></label>
            <label class="field"><span>Category</span><select name="categoryId"><option value="">-- Optional --</option>${catOpts}</select></label>
            <label class="field"><span>Brand</span><select name="brandId"><option value="">-- Optional --</option>${brandOpts}</select></label>
            <label class="field"><span>Image Link (optional)</span><input name="imageUrl" placeholder="Empty or https://..." /></label>
            <label class="field"><span>Or Upload File (optional)</span><input name="file" type="file" accept="image/*" /></label>
            <div class="field align-end"><button class="btn primary small" type="submit">+ Add Product to Vendor</button></div>
          </form>
          ${renderDataTable([
            { key: 'img', label: 'Img', render: (r) => avatarImg(r.imageUrl || r.imageUrls, r.name, 32) },
            { key: 'id', label: 'ID' },
            { key: 'name', label: 'Product' },
            { key: 'sku', label: 'SKU' },
            { key: 'brandName', label: 'Brand', render: (r) => esc(r.brandName || r.brand?.name || '-') },
            { key: 'price', label: 'Price', render: (r) => money(r.price) },
            { key: 'stockQuantity', label: 'Stock' },
            { key: 'actions', label: 'Delete', render: (r) => `<button class="btn danger small vr-del-prod" data-pid="${esc(r.id)}">Delete</button>` },
          ], prodList, 'This vendor has no products yet.')}
        </div>
      `, '860px');

      modal.querySelectorAll('.vr-dec').forEach((b) => b.addEventListener('click', async () => {
        try {
          await api.post(`/admin/vendors/${vendorId}/decisions`, { status: b.dataset.dec, reason: `Action: ${b.dataset.dec}` });
          toast(`Vendor -> ${b.dataset.dec}`, 'success');
          closeModal();
          loadTab();
        } catch (err) { toast(err.message, 'error'); }
      }));

      modal.querySelector('#vr-pass-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api.put(`/admin/vendors/${vendorId}/password`, { newPassword: formValues(e.target).newPassword });
          toast('Vendor password updated!', 'success');
          openVendorReviewModal(vendorId);
        } catch (err) { toast(err.message, 'error'); }
      });

      modal.querySelector('#vr-img-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api.upload(`/admin/vendors/${vendorId}/image`, new FormData(e.target));
          toast('Vendor image uploaded!', 'success');
          openVendorReviewModal(vendorId);
        } catch (err) { toast(err.message, 'error'); }
      });

      modal.querySelector('#vr-add-prod').addEventListener('submit', async (e) => {
        e.preventDefault();
        const form = e.target;
        const v = formValues(form);
        const fileInput = form.querySelector('input[name="file"]');
        try {
          if (fileInput?.files?.length) {
            const fd = new FormData();
            fd.append('name', v.name);
            fd.append('sku', v.sku);
            if (v.barcode) fd.append('barcode', v.barcode);
            fd.append('price', v.price);
            fd.append('stockQuantity', v.stockQuantity);
            if (v.categoryId) fd.append('categoryId', v.categoryId);
            if (v.brandId) fd.append('brandId', v.brandId);
            fd.append('active', 'true');
            fd.append('file', fileInput.files[0]);
            await api.upload(`/admin/vendors/${vendorId}/products`, fd);
          } else {
            await api.post(`/admin/vendors/${vendorId}/products`, {
              name: v.name,
              sku: v.sku,
              barcode: strOrNull(v.barcode),
              price: Number(v.price),
              stockQuantity: Number(v.stockQuantity),
              categoryId: numOrNull(v.categoryId),
              brandId: numOrNull(v.brandId),
              imageUrl: strOrNull(v.imageUrl),
              active: true,
            });
          }
          toast('Product added for vendor!', 'success');
          openVendorReviewModal(vendorId);
        } catch (err) { toast(err.message, 'error'); }
      });

      modal.querySelectorAll('.vr-del-prod').forEach((b) => b.addEventListener('click', async () => {
        try {
          await api.del(`/admin/vendors/${vendorId}/products/${b.dataset.pid}`);
          toast('Vendor product deleted.', 'success');
          openVendorReviewModal(vendorId);
        } catch (err) { toast(err.message, 'error'); }
      }));
    } catch (err) {
      toast(`Could not load vendor review: ${err.message}`, 'error');
    }
  }

  async function openCustomerAdminModal(userId) {
    try {
      const u = await api.get(`/admin/users/${userId}`);
      const modal = openModal(`Customer Detail — ${u.name || u.fullName || u.email}`, `
        <div class="flex-row gap-12 mb-12">
          ${avatarImg(u.imageUrl, u.name || u.fullName || u.email, 56)}
          <div>
            <strong>${esc(u.name || u.fullName || '-')}</strong>
            <div class="muted">${esc(u.email)} • ${esc(u.phone || '-')}</div>
            <div class="small">Password: <code>${esc(u.password || '(hidden)')}</code> • ${statusBadge(u.status || u.approvalStatus || u.accountStatus || (u.active ? 'ACTIVE' : 'PENDING'))}</div>
          </div>
        </div>
        <div class="btn-row mb-12">
          <button class="btn primary cu-dec" data-dec="APPROVED">Approve</button>
          <button class="btn danger cu-dec" data-dec="REJECTED">Reject</button>
          <button class="btn secondary cu-dec" data-dec="SUSPENDED">Suspend</button>
        </div>
        <div class="grid-2">
          <form id="cu-pass-form" class="card subcard">
            <h4>Change Password</h4>
            <label class="field"><span>New Password</span><input name="newPassword" type="password" required /></label>
            <button class="btn secondary small mt-8" type="submit">Update Password</button>
          </form>
          <form id="cu-img-form" class="card subcard">
            <h4>Upload Image</h4>
            <input type="file" name="file" accept="image/*" required />
            <button class="btn secondary small mt-8" type="submit">Upload Photo</button>
          </form>
        </div>
      `);
      modal.querySelectorAll('.cu-dec').forEach((b) => b.addEventListener('click', async () => {
        try {
          await api.post(`/admin/users/${userId}/decisions`, { status: b.dataset.dec, reason: `Admin ${b.dataset.dec}` });
          toast(`User -> ${b.dataset.dec}`, 'success');
          closeModal();
          loadTab();
        } catch (err) { toast(err.message, 'error'); }
      }));
      modal.querySelector('#cu-pass-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api.put(`/admin/users/${userId}/password`, { newPassword: formValues(e.target).newPassword });
          toast('Customer password updated!', 'success');
          openCustomerAdminModal(userId);
        } catch (err) { toast(err.message, 'error'); }
      });
      modal.querySelector('#cu-img-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api.upload(`/admin/users/${userId}/image`, new FormData(e.target));
          toast('Customer image uploaded!', 'success');
          openCustomerAdminModal(userId);
        } catch (err) { toast(err.message, 'error'); }
      });
    } catch (err) {
      toast(err.message, 'error');
    }
  }

  await loadTab();
}
