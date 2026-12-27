import { api, state, resolveFileUrl } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, openModal, closeModal,
  formValues, numOrNull, strOrNull, renderDataTable, renderJsonBox, avatarImg,
} from '../ui.js';
import { openBulkProductsModal } from './bulk_products.js';

export async function renderVendor(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Vendor Portal</h2>
        <p class="muted">Storefront owner dashboard, store profile & image, vendor-scoped product CRUD (with Brand/Category), inventory movements, staff, orders, payouts & password.</p>
      </div>
      <button class="btn secondary" id="vp-refresh">Refresh Tab</button>
    </div>

    <div class="tabs" id="vp-tabs">
      <button class="tab active" data-tab="dash">Dashboard & Store Profile</button>
      <button class="tab" data-tab="products">My Vendor Products</button>
      <button class="tab" data-tab="inventory">Inventory & Movements</button>
      <button class="tab" data-tab="orders">Orders & Fulfillment</button>
      <button class="tab" data-tab="staff">Store Staff</button>
      <button class="tab" data-tab="finance">Payouts & Security</button>
    </div>

    <div id="vp-body"></div>
  `;

  let currentTab = 'dash';
  const body = root.querySelector('#vp-body');
  const tabs = root.querySelectorAll('#vp-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#vp-refresh').addEventListener('click', loadTab);

  async function loadTab() {
    if (!state.accessToken) {
      body.innerHTML = '<div class="card">Please sign in as a <strong>Vendor</strong> (`vendor@pos.local` / `Vendor@123`) to manage your store and products.</div>';
      return;
    }
    body.innerHTML = '<div class="card">Loading vendor portal...</div>';

    if (currentTab === 'dash') {
      try {
        const [dash, store] = await Promise.all([
          api.get('/vendor/dashboard'),
          api.get('/vendor/store').catch(() => ({})),
        ]);
        body.innerHTML = `
          <div class="kpi-grid">
            <div class="card kpi-card"><div class="muted small">Products</div><div class="kpi-val">${esc(dash.totalProducts ?? dash.productCount ?? '-')}</div></div>
            <div class="card kpi-card"><div class="muted small">Low Stock</div><div class="kpi-val">${esc(dash.lowStockCount ?? '-')}</div></div>
            <div class="card kpi-card"><div class="muted small">Orders</div><div class="kpi-val">${esc(dash.totalOrders ?? dash.orderCount ?? '-')}</div></div>
            <div class="card kpi-card"><div class="muted small">Inventory Value</div><div class="kpi-val">${(dash.totalRevenue ?? dash.inventoryValue) != null ? money(dash.totalRevenue ?? dash.inventoryValue) : '-'}</div></div>
          </div>

          <div class="grid-2 mt-16">
            <div class="card">
              <div class="flex-row gap-12 mb-12">
                ${avatarImg(store.imageUrl, store.name || store.storeName || 'Store', 56)}
                <div>
                  <h3>${esc(store.name || store.storeName || 'My Vendor Store')}</h3>
                  <div class="muted small">Store ID: ${esc(store.id ?? '-')} • Category: ${esc(store.category || store.businessCategory || '-')}</div>
                </div>
              </div>
              <form id="vp-store-form" class="grid-2">
                <label class="field"><span>Store Name</span><input name="name" value="${esc(store.name || store.storeName || '')}" /></label>
                <label class="field"><span>Category</span><input name="category" value="${esc(store.category || store.businessCategory || '')}" /></label>
                <label class="field"><span>Phone</span><input name="phone" value="${esc(store.phone || '')}" /></label>
                <label class="field"><span>Email</span><input name="email" value="${esc(store.email || '')}" /></label>
                <label class="field col-span-2"><span>Address</span><input name="address" value="${esc(store.address || '')}" /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Save Store Profile</button></div>
              </form>
              <hr />
              <form id="vp-store-img" class="flex-row gap-8">
                <input type="file" name="file" accept="image/*" required />
                <button class="btn secondary small" type="submit">Upload Store Image</button>
              </form>
            </div>
            <div class="card">
              <h3>Dashboard Telemetry</h3>
              ${renderJsonBox(dash)}
            </div>
          </div>
        `;
        body.querySelector('#vp-store-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await api.put('/vendor/store', formValues(e.target));
            toast('Store profile updated!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#vp-store-img').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await api.upload('/vendor/store/image', new FormData(e.target));
            toast('Store image uploaded!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">Vendor dashboard error: ${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'products') {
      try {
        const [prodRes, catRes, brandRes] = await Promise.all([
          api.get('/vendor/products'),
          api.get('/categories').catch(() => []),
          api.get('/brands').catch(() => []),
        ]);
        const products = Array.isArray(prodRes) ? prodRes : (prodRes?.content || []);
        const cats = Array.isArray(catRes) ? catRes : (catRes?.content || []);
        const brands = Array.isArray(brandRes) ? brandRes : (brandRes?.content || []);
        const catOpts = cats.map((c) => `<option value="${esc(c.id)}">${esc(c.name)}</option>`).join('');
        const brandOpts = brands.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('');

        body.innerHTML = `
          <div class="card mb-16">
            <div class="flex-between mb-8">
              <div>
                <h3>Add New Vendor Product</h3>
                <p class="small muted">Products added here automatically bind to your logged-in vendor & store, and you can also tag Category & Brand.</p>
              </div>
              <button class="btn secondary small" id="vp-bulk-btn" type="button">+ Bulk Add Multiple Products</button>
            </div>
            <form id="vp-add-prod" class="grid-4 mt-8">
              <label class="field"><span>Name *</span><input name="name" required placeholder="Vendor Cold Brew 250ml" /></label>
              <label class="field"><span>SKU *</span><input name="sku" required placeholder="VND-CB-${Math.floor(Math.random()*900+100)}" /></label>
              <label class="field"><span>Barcode</span><input name="barcode" placeholder="8909001000011" /></label>
              <label class="field"><span>Price *</span><input name="price" type="number" step="0.01" required value="4.50" /></label>
              <label class="field"><span>Cost Price</span><input name="costPrice" type="number" step="0.01" value="2.00" /></label>
              <label class="field"><span>Tax %</span><input name="taxRatePercent" type="number" step="0.01" value="5" /></label>
              <label class="field"><span>Stock Qty *</span><input name="stockQuantity" type="number" required value="40" /></label>
              <label class="field"><span>Low Stock Threshold</span><input name="lowStockThreshold" type="number" value="5" /></label>
              <label class="field"><span>Category</span><select name="categoryId"><option value="">-- Optional --</option>${catOpts}</select></label>
              <label class="field"><span>Brand</span><select name="brandId"><option value="">-- Optional --</option>${brandOpts}</select></label>
              <label class="field"><span>Description</span><input name="description" placeholder="Product description (optional)" /></label>
              <label class="field"><span>Image Link (optional, empty or URL)</span><input name="imageUrl" placeholder="Leave empty or https://..." /></label>
              <label class="field col-span-2"><span>Or Upload Image File (optional)</span><input name="file" type="file" accept="image/*" /></label>
              <div class="col-span-4"><button class="btn primary" type="submit">+ Add Product to My Vendor Store</button></div>
            </form>
          </div>

          <div class="card">
            <div class="flex-between mb-12">
              <h3>My Products (${products.length})</h3>
              <div class="flex-row gap-8">
                <input id="vp-search-q" type="search" placeholder="Search vendor products..." />
                <button class="btn secondary small" id="vp-search-btn">Search</button>
              </div>
            </div>
            <div id="vp-prod-table">
              ${renderProdTable(products)}
            </div>
          </div>
        `;

        function renderProdTable(list) {
          return renderDataTable([
            { key: 'img', label: 'Img', render: (r) => avatarImg(r.imageUrl || r.imageUrls || r.images?.[0]?.url, r.name, 34) },
            { key: 'id', label: 'ID' },
            { key: 'name', label: 'Name', render: (r) => `<strong>${esc(r.name)}</strong><div class="small muted">${esc(r.sku || '')}</div>` },
            { key: 'brand', label: 'Brand / Cat', render: (r) => `${esc(r.brandName || r.brand?.name || '-')} / ${esc(r.categoryName || r.category?.name || '-')}` },
            { key: 'vendor', label: 'Store / Vendor', render: (r) => esc(r.storeName || r.vendorName || r.storeId || '-') },
            { key: 'price', label: 'Price', render: (r) => money(r.price) },
            { key: 'stockQuantity', label: 'Stock' },
            { key: 'active', label: 'Status', render: (r) => statusBadge(r.active ? 'ACTIVE' : 'INACTIVE') },
            {
              key: 'actions',
              label: 'Actions',
              render: (r) => `<div class="btn-row">
                <button class="btn small secondary vp-edit" data-id="${esc(r.id)}">Edit / Image</button>
                <button class="btn small secondary vp-toggle" data-id="${esc(r.id)}" data-active="${!r.active}">${r.active ? 'Deactivate' : 'Activate'}</button>
                <button class="btn small danger vp-del" data-id="${esc(r.id)}">Delete</button>
              </div>`,
            },
          ], list, 'No products found in your vendor catalog.');
        }

        function bindProdButtons(list) {
          body.querySelectorAll('.vp-edit').forEach((b) => b.addEventListener('click', () => openVendorProductEditModal(b.dataset.id, cats, brands)));
          body.querySelectorAll('.vp-toggle').forEach((b) => b.addEventListener('click', async () => {
            try {
              await api.patch(`/vendor/products/${b.dataset.id}/status`, { active: b.dataset.active === 'true' });
              toast('Product status toggled', 'success');
              loadTab();
            } catch (err) { toast(err.message, 'error'); }
          }));
          body.querySelectorAll('.vp-del').forEach((b) => b.addEventListener('click', async () => {
            if (!confirm(`Delete vendor product #${b.dataset.id}?`)) return;
            try {
              await api.del(`/vendor/products/${b.dataset.id}`);
              toast('Product deleted', 'success');
              loadTab();
            } catch (err) { toast(err.message, 'error'); }
          }));
        }

        bindProdButtons(products);

        body.querySelector('#vp-search-btn').addEventListener('click', async () => {
          const q = body.querySelector('#vp-search-q').value.trim();
          try {
            const res = q ? await api.get('/vendor/products/search', { q }) : await api.get('/vendor/products');
            const list = Array.isArray(res) ? res : (res?.content || []);
            body.querySelector('#vp-prod-table').innerHTML = renderProdTable(list);
            bindProdButtons(list);
          } catch (err) { toast(err.message, 'error'); }
        });

        body.querySelector('#vp-bulk-btn').addEventListener('click', () => {
          openBulkProductsModal({ cats, brands, onDone: loadTab });
        });

        body.querySelector('#vp-add-prod').addEventListener('submit', async (e) => {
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
              if (v.description) fd.append('description', v.description);
              fd.append('price', v.price);
              if (v.costPrice) fd.append('costPrice', v.costPrice);
              if (v.taxRatePercent) fd.append('taxRatePercent', v.taxRatePercent);
              fd.append('stockQuantity', v.stockQuantity);
              if (v.lowStockThreshold) fd.append('lowStockThreshold', v.lowStockThreshold);
              if (v.categoryId) fd.append('categoryId', v.categoryId);
              if (v.brandId) fd.append('brandId', v.brandId);
              fd.append('active', 'true');
              fd.append('file', fileInput.files[0]);
              await api.upload('/vendor/products', fd);
            } else {
              await api.post('/vendor/products', {
                name: v.name,
                sku: v.sku,
                barcode: strOrNull(v.barcode),
                description: strOrNull(v.description),
                price: Number(v.price),
                costPrice: numOrNull(v.costPrice),
                taxRatePercent: numOrNull(v.taxRatePercent),
                stockQuantity: Number(v.stockQuantity),
                lowStockThreshold: numOrNull(v.lowStockThreshold),
                categoryId: numOrNull(v.categoryId),
                brandId: numOrNull(v.brandId),
                imageUrl: strOrNull(v.imageUrl),
                active: true,
              });
            }
            toast('Vendor product created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'inventory') {
      try {
        const [invRes, movRes] = await Promise.all([
          api.get('/vendor/inventory').catch(() => []),
          api.get('/vendor/stock-movements').catch(() => []),
        ]);
        const inv = Array.isArray(invRes) ? invRes : (invRes?.content || []);
        const movs = Array.isArray(movRes) ? movRes : (movRes?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Record Stock Movement (/vendor/stock-movements)</h3>
              <form id="vp-mov-form" class="grid-2">
                <label class="field"><span>Product ID *</span><input name="productId" type="number" required /></label>
                <label class="field"><span>Quantity Delta * (use negative for stock-out)</span><input name="quantityDelta" type="number" required value="10" /></label>
                <label class="field col-span-2"><span>Reason / Note</span><input name="reason" value="Manual vendor restock" /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Submit Movement</button></div>
              </form>
            </div>
            <div class="card">
              <h3>Vendor Inventory (${inv.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'Product ID', render: (r) => esc(r.productId ?? r.id) },
                { key: 'name', label: 'Product', render: (r) => esc(r.productName || r.name || '-') },
                { key: 'stockQuantity', label: 'Stock', render: (r) => esc(r.stockQuantity ?? r.quantity ?? 0) },
                { key: 'lowStockThreshold', label: 'Threshold' },
              ], inv)}
            </div>
          </div>
          <div class="card mt-16">
            <h3>Stock Movement History (${movs.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'productName', label: 'Product', render: (r) => esc(r.productName || r.productId || '-') },
              { key: 'movementType', label: 'Type' },
              { key: 'quantityDelta', label: 'Delta', render: (r) => esc(r.quantityDelta ?? r.quantity ?? 0) },
              { key: 'reason', label: 'Reason' },
              { key: 'createdAt', label: 'Date', render: (r) => fmtDate(r.createdAt) },
            ], movs)}
          </div>
        `;
        body.querySelector('#vp-mov-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/vendor/stock-movements', {
              productId: Number(v.productId),
              quantityDelta: Number(v.quantityDelta),
              reason: v.reason,
            });
            toast('Stock movement recorded!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'orders') {
      try {
        const res = await api.get('/vendor/orders');
        const orders = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="card">
            <h3>Vendor Fulfillment Orders (${orders.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'orderNumber', label: 'Order #' },
              { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
              { key: 'createdAt', label: 'Placed', render: (r) => fmtDate(r.createdAt) },
              { key: 'actions', label: 'Fulfill', render: (r) => `
                <div class="btn-row">
                  <button class="btn small secondary vo-view" data-id="${esc(r.id)}">View</button>
                  <button class="btn small primary vo-trans" data-id="${esc(r.id)}" data-st="PROCESSING">Process</button>
                  <button class="btn small primary vo-trans" data-id="${esc(r.id)}" data-st="SHIPPED">Ship</button>
                  <button class="btn small secondary vo-trans" data-id="${esc(r.id)}" data-st="DELIVERED">Deliver</button>
                </div>` },
            ], orders)}
          </div>
        `;
        body.querySelectorAll('.vo-view').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Order #${b.dataset.id}`, renderJsonBox(await api.get(`/vendor/orders/${b.dataset.id}`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.vo-trans').forEach((b) => b.addEventListener('click', async () => {
          const trackingNumber = b.dataset.st === 'SHIPPED' ? prompt('Tracking Number (optional):', `TRK-${Date.now()}`) : null;
          try {
            await api.post(`/vendor/orders/${b.dataset.id}/transitions`, {
              status: b.dataset.st,
              trackingNumber: strOrNull(trackingNumber),
              note: `Transitioned to ${b.dataset.st}`,
            });
            toast(`Order -> ${b.dataset.st}`, 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'staff') {
      try {
        const res = await api.get('/vendor/staff');
        const staff = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Add Vendor Store Staff</h3>
              <form id="vp-staff-form" class="grid-2">
                <label class="field"><span>Full Name *</span><input name="fullName" required /></label>
                <label class="field"><span>Email *</span><input name="email" type="email" required /></label>
                <label class="field"><span>Phone</span><input name="phone" /></label>
                <label class="field"><span>Password *</span><input name="password" type="password" required /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Add Staff Member</button></div>
              </form>
            </div>
            <div class="card">
              <h3>Current Staff (${staff.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'fullName', label: 'Name' },
                { key: 'email', label: 'Email' },
                { key: 'actions', label: 'Remove', render: (r) => `<button class="btn small danger vs-del" data-id="${esc(r.id)}">Remove</button>` },
              ], staff)}
            </div>
          </div>
        `;
        body.querySelector('#vp-staff-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await api.post('/vendor/staff', formValues(e.target));
            toast('Staff member added!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.vs-del').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.del(`/vendor/staff/${b.dataset.id}`);
            toast('Staff removed.', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'finance') {
      try {
        const [payRes, delRes] = await Promise.all([
          api.get('/vendor/payouts').catch(() => []),
          api.get('/vendor/account/delete-request').catch(() => null),
        ]);
        const payouts = Array.isArray(payRes) ? payRes : (payRes?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Change Vendor Password (/vendor/change-password)</h3>
              <form id="vp-pass-form">
                <label class="field"><span>Current Password</span><input name="currentPassword" type="password" required /></label>
                <label class="field"><span>New Password</span><input name="newPassword" type="password" required /></label>
                <button class="btn primary mt-8" type="submit">Update Password</button>
              </form>
            </div>
            <div class="card">
              <h3>Vendor Account Deletion Request</h3>
              ${delRes && delRes.status && delRes.status !== 'NONE' ? `
                <p>Status: ${statusBadge(delRes.status)} — ${esc(delRes.reason || '')}</p>
                <button class="btn secondary small" id="vp-cancel-del">Cancel Deletion Request</button>
              ` : `
                <form id="vp-del-form">
                  <label class="field"><span>Reason</span><input name="reason" required /></label>
                  <button class="btn danger small mt-8" type="submit">Request Account Deletion</button>
                </form>
              `}
            </div>
          </div>
          <div class="card mt-16">
            <h3>Vendor Payouts (${payouts.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'amount', label: 'Amount', render: (r) => money(r.amount) },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
              { key: 'transferReference', label: 'Reference' },
              { key: 'createdAt', label: 'Date', render: (r) => fmtDate(r.createdAt) },
            ], payouts)}
          </div>
        `;
        body.querySelector('#vp-pass-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await api.post('/vendor/change-password', formValues(e.target));
            toast('Vendor password changed!', 'success');
            e.target.reset();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#vp-del-form')?.addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await api.post('/vendor/account/delete-request', formValues(e.target));
            toast('Deletion request submitted', 'info');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#vp-cancel-del')?.addEventListener('click', async () => {
          try {
            await api.del('/vendor/account/delete-request');
            toast('Deletion request cancelled', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    }
  }

  async function openVendorProductEditModal(productId, initialCats, initialBrands) {
    try {
      const [p, freshCats, freshBrands] = await Promise.all([
        api.get(`/vendor/products/${productId}`),
        api.get('/categories').catch(() => initialCats),
        api.get('/brands').catch(() => initialBrands),
      ]);
      const cats = Array.isArray(freshCats) ? freshCats : (freshCats?.content || initialCats || []);
      const brands = Array.isArray(freshBrands) ? freshBrands : (freshBrands?.content || initialBrands || []);
      const curCatId = Number(p.categoryId || p.category?.id || 0);
      const curBrandId = Number(p.brandId || p.brand?.id || 0);
      const modal = openModal(`Edit Vendor Product — ${p.name}`, `
        <form id="vp-edit-form" class="grid-2">
          <label class="field"><span>Name *</span><input name="name" value="${esc(p.name || '')}" required /></label>
          <label class="field"><span>SKU *</span><input name="sku" value="${esc(p.sku || '')}" required /></label>
          <label class="field"><span>Price *</span><input name="price" type="number" step="0.01" value="${esc(p.price ?? 0)}" required /></label>
          <label class="field"><span>Stock *</span><input name="stockQuantity" type="number" value="${esc(p.stockQuantity ?? 0)}" required /></label>
          <label class="field"><span>Category</span><select name="categoryId">
            <option value="">-- Optional --</option>
            ${cats.map((c) => `<option value="${esc(c.id)}" ${Number(c.id) === curCatId ? 'selected' : ''}>${esc(c.name)}</option>`).join('')}
          </select></label>
          <label class="field"><span>Brand</span><select name="brandId">
            <option value="">-- Optional --</option>
            ${brands.map((b) => `<option value="${esc(b.id)}" ${Number(b.id) === curBrandId ? 'selected' : ''}>${esc(b.name)}</option>`).join('')}
          </select></label>
          <label class="field col-span-2"><span>Description</span><input name="description" value="${esc(p.description || '')}" placeholder="Product description" /></label>
          <label class="field col-span-2"><span>Image Link (optional)</span><input name="imageUrl" value="${esc(p.imageUrl || p.imageUrls || '')}" placeholder="Leave empty or https://..." /></label>
          <div class="col-span-2"><button class="btn primary" type="submit">Save Product Changes</button></div>
        </form>
        <hr />
        <form id="vp-img-upload" class="flex-row gap-8">
          <input type="file" name="file" accept="image/*" required />
          <button class="btn secondary small" type="submit">Upload Product Image</button>
        </form>
      `);
      modal.querySelector('#vp-edit-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const v = formValues(e.target);
        try {
          await api.put(`/vendor/products/${productId}`, {
            name: v.name,
            sku: v.sku,
            price: Number(v.price),
            stockQuantity: Number(v.stockQuantity),
            categoryId: numOrNull(v.categoryId),
            brandId: numOrNull(v.brandId),
            description: v.description?.trim() ?? '',
            imageUrl: strOrNull(v.imageUrl),
          });
          toast('Vendor product updated!', 'success');
          closeModal();
          loadTab();
        } catch (err) { toast(err.message, 'error'); }
      });
      modal.querySelector('#vp-img-upload').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api.upload(`/vendor/products/${productId}/image`, new FormData(e.target));
          toast('Product image uploaded!', 'success');
          closeModal();
          loadTab();
        } catch (err) { toast(err.message, 'error'); }
      });
    } catch (err) { toast(err.message, 'error'); }
  }

  await loadTab();
}
