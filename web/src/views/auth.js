import { api, state, setAuthSession, clearAuthSession, notifyState } from '../api.js';
import { esc, fmtDate, statusBadge, toast, formValues, numOrNull, strOrNull, avatarImg, renderDataTable } from '../ui.js';

export async function renderAuth(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Authentication, Registration & My Profile</h2>
        <p class="muted">Sign in, quick-switch seeded roles, register customers or vendors, manage profile image/password, PIN verify, and active sessions.</p>
      </div>
    </div>

    <div class="tabs" id="auth-tabs">
      <button class="tab active" data-tab="login">Sign In & Quick Demo</button>
      <button class="tab" data-tab="reg-user">Customer Register</button>
      <button class="tab" data-tab="reg-vendor">Vendor + Store Register</button>
      <button class="tab" data-tab="profile">My Profile, Image & Password</button>
      <button class="tab" data-tab="security">Sessions, PIN & Reset Password</button>
    </div>

    <div id="auth-tab-body"></div>
  `;

  const tabBody = root.querySelector('#auth-tab-body');
  const tabs = root.querySelectorAll('#auth-tabs .tab');

  tabs.forEach((btn) => {
    btn.addEventListener('click', () => {
      tabs.forEach((t) => t.classList.remove('active'));
      btn.classList.add('active');
      showTab(btn.dataset.tab);
    });
  });

  function getDefaultViewForUser(user) {
    const rawRoles = user?.roles || (user?.role ? [user.role] : []);
    const roles = rawRoles.map((r) => String(r).toUpperCase().replace(/^ROLE_/, ''));
    if (roles.includes('SUPER_ADMIN') || roles.includes('ADMIN')) return 'admin';
    if (roles.includes('VENDOR') || roles.includes('VENDOR_STAFF')) return 'vendor';
    if (roles.includes('CASHIER') || roles.includes('MANAGER')) return 'pos';
    if (roles.includes('CUSTOMER')) return 'customer';
    return 'storefront';
  }

  async function doLogin(email, password) {
    try {
      const res = await api.post('/auth/login', { email, password }, { auth: false });
      const user = res.user || res;
      state.activeView = getDefaultViewForUser(user);
      toast(`Signed in as ${user?.email || email}`, 'success');
      setAuthSession({
        accessToken: res.accessToken || res.token,
        refreshToken: res.refreshToken,
        user,
      });
    } catch (err) {
      toast(`Login failed: ${err.message}`, 'error');
    }
  }

  async function showTab(tab) {
    if (tab === 'login') {
      tabBody.innerHTML = `
        <div class="grid-2">
          <div class="card">
            <h3>Sign In</h3>
            <form id="login-form">
              <label class="field"><span>Email</span><input name="email" type="email" required value="admin@pos.local" /></label>
              <label class="field"><span>Password</span><input name="password" type="password" required value="Admin@123" /></label>
              <div class="btn-row mt-12">
                <button class="btn primary" type="submit">Sign In</button>
                ${state.accessToken ? `<button class="btn danger" type="button" id="logout-btn">Logout Current Session</button>` : ''}
              </div>
            </form>
          </div>
          <div class="card">
            <h3>Seeded Demo Accounts</h3>
            <p class="muted small">Click any role below to authenticate immediately against your running Spring Boot server.</p>
            <div class="demo-grid mt-12">
              <button class="btn secondary quick-login" data-email="admin@pos.local" data-pass="Admin@123">Super Admin (admin@pos.local)</button>
              <button class="btn secondary quick-login" data-email="vendor@pos.local" data-pass="Vendor@123">Vendor Owner (vendor@pos.local)</button>
              <button class="btn secondary quick-login" data-email="cashier@pos.local" data-pass="Cashier@123">POS Cashier (cashier@pos.local)</button>
              <button class="btn secondary quick-login" data-email="customer@pos.local" data-pass="Customer@123">Customer (customer@pos.local)</button>
            </div>
            ${state.user ? `
              <div class="card subcard mt-12">
                <div class="flex-row gap-12">
                  ${avatarImg(state.user.imageUrl, state.user.fullName || state.user.email, 48)}
                  <div>
                    <strong>${esc(state.user.fullName || state.user.email)}</strong>
                    <div class="small muted">${esc(state.user.email)} • Roles: ${(state.user.roles || []).join(', ')}</div>
                  </div>
                </div>
              </div>
            ` : ''}
          </div>
        </div>
      `;

      tabBody.querySelector('#login-form').addEventListener('submit', (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        doLogin(v.email, v.password);
      });

      tabBody.querySelectorAll('.quick-login').forEach((btn) => {
        btn.addEventListener('click', () => doLogin(btn.dataset.email, btn.dataset.pass));
      });

      tabBody.querySelector('#logout-btn')?.addEventListener('click', async () => {
        try { await api.post('/auth/logout', {}); } catch { /* ignore */ }
        clearAuthSession();
        toast('Logged out.', 'info');
        showTab('login');
      });
    } else if (tab === 'reg-user') {
      tabBody.innerHTML = `
        <div class="card">
          <h3>Register New Customer / User</h3>
          <form id="reg-user-form" class="grid-2">
            <label class="field"><span>Full Name *</span><input name="fullName" required placeholder="Priya Sharma" /></label>
            <label class="field"><span>Email *</span><input name="email" type="email" required placeholder="priya@example.com" /></label>
            <label class="field"><span>Phone *</span><input name="phone" required placeholder="9876543210" /></label>
            <label class="field"><span>Password *</span><input name="password" type="password" required placeholder="Pass@123" /></label>
            <label class="field col-span-2"><span>Image URL (optional)</span><input name="imageUrl" placeholder="https://... or /uploads/..." /></label>
            <div class="col-span-2"><button class="btn primary" type="submit">Register Customer Account</button></div>
          </form>
        </div>
      `;
      tabBody.querySelector('#reg-user-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          const res = await api.post('/users/register', {
            fullName: v.fullName,
            email: v.email,
            phone: v.phone,
            password: v.password,
            imageUrl: strOrNull(v.imageUrl),
          }, { auth: false });
          toast(`Registered! Status: ${res.status || res.approvalStatus || 'Submitted'}`, 'success');
          e.target.reset();
        } catch (err) {
          toast(`Registration failed: ${err.message}`, 'error');
        }
      });
    } else if (tab === 'reg-vendor') {
      const DEFAULT_VENDOR_CATS = [
        'Grocery & Organics',
        'Food & Beverage',
        'Electronics',
        'Fashion & Apparel',
        'Pharmacy & Wellness',
        'Bakery & Cafe',
        'Home & Kitchen',
        'Beauty & Personal Care',
        'Stationery & Books',
        'Hardware & Tools',
      ];
      let remoteCats = [];
      try {
        const res = await api.get('/storefront/categories', null, { auth: false });
        const list = Array.isArray(res) ? res : (res?.content || []);
        remoteCats = list.map((c) => c.name).filter(Boolean);
      } catch { /* ignore */ }
      const allCatOptions = Array.from(new Set([...remoteCats, ...DEFAULT_VENDOR_CATS]));
      const selectedCats = new Set(['Grocery & Organics']);

      tabBody.innerHTML = `
        <div class="card">
          <h3>Register New Vendor & Store</h3>
          <p class="muted small">Select multiple business categories from the dropdown (or add custom ones), plus Owner Name, Address, Estimated Store Value, and Image.</p>
          <form id="reg-vendor-form" class="grid-3">
            <label class="field"><span>Owner Full Name *</span><input name="ownerName" required placeholder="Radhika Mehta" /></label>
            <label class="field"><span>Store Name *</span><input name="storeName" required placeholder="Radhika Fresh Mart" /></label>
            <div class="field">
              <span>Categories * (Select Multiple)</span>
              <div class="multi-dropdown" id="rv-cat-dd">
                <button class="multi-dropdown-btn" id="rv-cat-toggle" type="button">
                  <span id="rv-cat-label">Grocery &amp; Organics</span>
                  <span>▾</span>
                </button>
                <div class="multi-dropdown-menu" id="rv-cat-menu" style="display:none">
                  <div class="multi-opt-list" id="rv-cat-opts"></div>
                  <div class="flex-row gap-4 mt-8">
                    <input id="rv-cat-custom" type="text" placeholder="Add custom category..." />
                    <button class="btn secondary small" id="rv-cat-add" type="button">Add</button>
                  </div>
                </div>
              </div>
              <div class="multi-chip-list" id="rv-cat-chips"></div>
            </div>
            <label class="field"><span>Email *</span><input name="email" type="email" required placeholder="radhika@test.com" /></label>
            <label class="field"><span>Phone *</span><input name="phone" required placeholder="9100000000" /></label>
            <label class="field"><span>Password *</span><input name="password" type="password" required placeholder="Vendor@123" /></label>
            <label class="field col-span-2"><span>Business Address *</span><input name="address" required placeholder="MG Road, Bengaluru" /></label>
            <label class="field"><span>Estimated Store Value (₹)</span><input name="estimatedStoreValue" type="number" step="0.01" placeholder="250000" /></label>
            <label class="field"><span>City</span><input name="city" placeholder="Bengaluru" /></label>
            <label class="field"><span>State</span><input name="state" placeholder="Karnataka" /></label>
            <label class="field"><span>Image URL (optional)</span><input name="imageUrl" placeholder="https://..." /></label>
            <div class="col-span-3"><button class="btn primary" type="submit">Submit Vendor Application</button></div>
          </form>
        </div>
      `;

      const ddToggle = tabBody.querySelector('#rv-cat-toggle');
      const ddMenu = tabBody.querySelector('#rv-cat-menu');
      const ddOpts = tabBody.querySelector('#rv-cat-opts');
      const ddLabel = tabBody.querySelector('#rv-cat-label');
      const ddChips = tabBody.querySelector('#rv-cat-chips');

      function renderCatDropdown() {
        const arr = Array.from(selectedCats);
        ddLabel.textContent = arr.length ? `${arr.length} selected (${arr.slice(0, 2).join(', ')}${arr.length > 2 ? '...' : ''})` : 'Select categories...';
        ddChips.innerHTML = arr.map((c) => `
          <span class="badge badge-info">${esc(c)} <button type="button" class="chip-x" data-cat="${esc(c)}">×</button></span>
        `).join('');
        ddChips.querySelectorAll('.chip-x').forEach((x) => x.addEventListener('click', () => {
          selectedCats.delete(x.dataset.cat);
          renderCatDropdown();
        }));
        ddOpts.innerHTML = allCatOptions.map((c) => `
          <label class="multi-opt">
            <input type="checkbox" value="${esc(c)}" ${selectedCats.has(c) ? 'checked' : ''} style="width:auto" />
            <span>${esc(c)}</span>
          </label>
        `).join('');
        ddOpts.querySelectorAll('input[type="checkbox"]').forEach((cb) => {
          cb.addEventListener('change', () => {
            if (cb.checked) selectedCats.add(cb.value);
            else selectedCats.delete(cb.value);
            renderCatDropdown();
          });
        });
      }

      renderCatDropdown();
      ddToggle.addEventListener('click', (e) => {
        e.stopPropagation();
        ddMenu.style.display = ddMenu.style.display === 'none' ? 'block' : 'none';
      });
      ddMenu.addEventListener('click', (e) => e.stopPropagation());
      const onDocClick = () => {
        if (!document.body.contains(ddMenu)) {
          document.removeEventListener('click', onDocClick);
          return;
        }
        ddMenu.style.display = 'none';
      };
      document.addEventListener('click', onDocClick);

      tabBody.querySelector('#rv-cat-add').addEventListener('click', () => {
        const customInput = tabBody.querySelector('#rv-cat-custom');
        const parts = customInput.value.split(',').map((s) => s.trim()).filter(Boolean);
        parts.forEach((p) => {
          if (!allCatOptions.includes(p)) allCatOptions.unshift(p);
          selectedCats.add(p);
        });
        customInput.value = '';
        renderCatDropdown();
      });

      tabBody.querySelector('#reg-vendor-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        const catsList = Array.from(selectedCats);
        if (!catsList.length) {
          toast('Please select at least one category from the dropdown.', 'warning');
          return;
        }
        try {
          const res = await api.post('/vendors/register', {
            ownerName: v.ownerName,
            fullName: v.ownerName,
            storeName: v.storeName,
            category: catsList.join(', '),
            businessCategory: catsList.join(', '),
            categories: catsList,
            email: v.email,
            phone: v.phone,
            password: v.password,
            address: v.address,
            businessAddress: v.address,
            city: strOrNull(v.city),
            state: strOrNull(v.state),
            estimatedStoreValue: numOrNull(v.estimatedStoreValue),
            storeValue: numOrNull(v.estimatedStoreValue),
            imageUrl: strOrNull(v.imageUrl),
          }, { auth: false });
          toast(`Vendor application submitted! ID: ${res.id || res.userId || 'created'}`, 'success');
          e.target.reset();
        } catch (err) {
          toast(`Vendor registration failed: ${err.message}`, 'error');
        }
      });
    } else if (tab === 'profile') {
      if (!state.accessToken) {
        tabBody.innerHTML = '<div class="card">Please sign in first to view and manage your profile.</div>';
        return;
      }
      let me = state.user;
      let delReq = null;
      let perms = null;
      try {
        const [meRes, delRes, permRes] = await Promise.allSettled([
          api.get('/me'),
          api.get('/me/delete-request'),
          api.get('/users/me/permissions'),
        ]);
        if (meRes.status === 'fulfilled') {
          me = meRes.value;
          setAuthSession({ accessToken: state.accessToken, refreshToken: state.refreshToken, user: me, notify: false });
        }
        if (delRes.status === 'fulfilled') delReq = delRes.value;
        if (permRes.status === 'fulfilled') perms = permRes.value;
      } catch { /* ignore */ }

      tabBody.innerHTML = `
        <div class="grid-2">
          <div class="card">
            <div class="flex-row gap-12 mb-12">
              ${avatarImg(me?.imageUrl, me?.fullName || me?.name || me?.email, 64)}
              <div>
                <h3>${esc(me?.fullName || me?.name || 'My Account')}</h3>
                <div class="muted">${esc(me?.email)} • ${statusBadge(me?.status || me?.approvalStatus || me?.accountStatus || (me?.active ? 'ACTIVE' : 'INACTIVE'))}</div>
                <div class="small muted">Roles: ${(me?.roles || []).join(', ')}</div>
              </div>
            </div>
            <form id="me-update-form" class="grid-2">
              <label class="field"><span>Full Name</span><input name="fullName" value="${esc(me?.fullName || '')}" /></label>
              <label class="field"><span>Phone</span><input name="phone" value="${esc(me?.phone || '')}" /></label>
              <label class="field col-span-2"><span>Profile Image URL</span><input name="imageUrl" value="${esc(me?.imageUrl || '')}" /></label>
              <div class="col-span-2"><button class="btn primary" type="submit">Update Profile (/me)</button></div>
            </form>
            <hr />
            <h4>Upload Profile Image (/me/image)</h4>
            <form id="me-image-form" class="flex-row gap-8">
              <input type="file" name="file" accept="image/*" required />
              <button class="btn secondary" type="submit">Upload Photo</button>
            </form>
          </div>

          <div class="stack">
            <div class="card">
              <h3>Change My Password</h3>
              <form id="me-password-form">
                <label class="field"><span>Current Password</span><input name="currentPassword" type="password" required /></label>
                <label class="field"><span>New Password</span><input name="newPassword" type="password" required /></label>
                <button class="btn primary mt-8" type="submit">Update Password</button>
              </form>
            </div>

            <div class="card">
              <h3>Account Deletion Request</h3>
              ${delReq && delReq.status && delReq.status !== 'NONE' ? `
                <p>Current Request: ${statusBadge(delReq.status)} — ${esc(delReq.reason || '')}</p>
                <button class="btn secondary small" id="cancel-del-req">Cancel Deletion Request</button>
              ` : `
                <form id="me-del-form">
                  <label class="field"><span>Reason</span><input name="reason" placeholder="Optional reason..." required /></label>
                  <button class="btn danger small mt-8" type="submit">Request Account Deletion</button>
                </form>
              `}
            </div>

            <div class="card">
              <h4>My Effective Permissions</h4>
              <div class="small muted">${Array.isArray(perms) ? perms.map((p) => esc(p.code || p.name || p)).join(', ') : esc(JSON.stringify(perms || []))}</div>
            </div>
          </div>
        </div>
      `;

      tabBody.querySelector('#me-update-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          const updated = await api.put('/me', {
            fullName: strOrNull(v.fullName),
            phone: strOrNull(v.phone),
            imageUrl: strOrNull(v.imageUrl),
          });
          setAuthSession({ accessToken: state.accessToken, refreshToken: state.refreshToken, user: updated, notify: false });
          toast('Profile updated!', 'success');
          showTab('profile');
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#me-image-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const fd = new FormData(e.target);
        try {
          const updated = await api.upload('/me/image', fd);
          setAuthSession({ accessToken: state.accessToken, refreshToken: state.refreshToken, user: updated, notify: false });
          toast('Profile photo uploaded!', 'success');
          showTab('profile');
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#me-password-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          await api.post('/me/password', {
            currentPassword: v.currentPassword,
            newPassword: v.newPassword,
          });
          toast('Password changed successfully!', 'success');
          e.target.reset();
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#me-del-form')?.addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          await api.post('/me/delete-request', { reason: v.reason });
          toast('Deletion request submitted.', 'info');
          showTab('profile');
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#cancel-del-req')?.addEventListener('click', async () => {
        try {
          await api.del('/me/delete-request');
          toast('Deletion request cancelled.', 'success');
          showTab('profile');
        } catch (err) {
          toast(err.message, 'error');
        }
      });
    } else if (tab === 'security') {
      let sessions = [];
      if (state.accessToken) {
        try {
          const res = await api.get('/auth/sessions');
          sessions = Array.isArray(res) ? res : (res?.content || []);
        } catch { /* ignore */ }
      }

      tabBody.innerHTML = `
        <div class="grid-2">
          <div class="card">
            <h3>Forgot & Reset Password</h3>
            <form id="forgot-form" class="mb-12">
              <label class="field"><span>Email for Reset Token</span><input name="email" type="email" required /></label>
              <button class="btn secondary mt-8" type="submit">Request Reset Token</button>
            </form>
            <div id="forgot-result" class="small muted mb-12"></div>
            <hr />
            <form id="reset-form">
              <label class="field"><span>Reset Token</span><input name="token" required /></label>
              <label class="field"><span>New Password</span><input name="newPassword" type="password" required /></label>
              <button class="btn primary mt-8" type="submit">Reset Password</button>
            </form>
          </div>

          <div class="card">
            <h3>POS PIN Verify & Auth Password Change</h3>
            <form id="pin-form" class="mb-12">
              <label class="field"><span>Verify Cashier/Admin PIN</span><input name="pin" type="password" placeholder="e.g. 1234 or 5678" required /></label>
              <button class="btn secondary mt-8" type="submit">Verify PIN</button>
            </form>
            <hr />
            <h3>Active Auth Sessions</h3>
            ${renderDataTable([
              { key: 'id', label: 'Session ID' },
              { key: 'deviceInfo', label: 'Device', render: (r) => esc(r.deviceInfo || r.userAgent || '-') },
              { key: 'createdAt', label: 'Created', render: (r) => fmtDate(r.createdAt) },
              { key: 'actions', label: 'Action', render: (r) => `<button class="btn danger small revoke-sess" data-id="${esc(r.id)}">Revoke</button>` },
            ], sessions, state.accessToken ? 'No active sessions listed.' : 'Sign in to inspect sessions.')}
          </div>
        </div>
      `;

      tabBody.querySelector('#forgot-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          const res = await api.post('/auth/forgot-password', { email: v.email }, { auth: false });
          tabBody.querySelector('#forgot-result').textContent = `Response: ${JSON.stringify(res)}`;
          toast('Forgot-password request sent.', 'success');
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#reset-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          await api.post('/auth/reset-password', { token: v.token, newPassword: v.newPassword }, { auth: false });
          toast('Password reset completed!', 'success');
          e.target.reset();
        } catch (err) {
          toast(err.message, 'error');
        }
      });

      tabBody.querySelector('#pin-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          const res = await api.post('/auth/pin/verify', { pin: v.pin });
          toast(`PIN verified: ${JSON.stringify(res)}`, 'success');
        } catch (err) {
          toast(`PIN verification failed: ${err.message}`, 'error');
        }
      });

      tabBody.querySelectorAll('.revoke-sess').forEach((btn) => {
        btn.addEventListener('click', async () => {
          try {
            await api.del(`/auth/sessions/${btn.dataset.id}`);
            toast('Session revoked.', 'success');
            showTab('security');
          } catch (err) {
            toast(err.message, 'error');
          }
        });
      });
    }
  }

  const initialTab = state.accessToken ? 'profile' : 'login';
  tabs.forEach((t) => t.classList.toggle('active', t.dataset.tab === initialTab));
  await showTab(initialTab);
}
