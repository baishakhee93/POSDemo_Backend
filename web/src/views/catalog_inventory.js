import { api, state } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, openModal, closeModal,
  formValues, numOrNull, strOrNull, renderDataTable, renderJsonBox, avatarImg,
} from '../ui.js';
import { openBulkProductsModal } from './bulk_products.js';

export async function renderCatalogInventory(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Catalog, Inventory, Supply Chain & Tax/Promotions</h2>
        <p class="muted">Categories, Brands, Master Products, Inventory & Physical Counts, Suppliers & POs, Stock Transfers, Customers & Loyalty, Discounts, Tax/GST & Expenses.</p>
      </div>
      <button class="btn secondary" id="cat-reload">Refresh Tab</button>
    </div>

    <div class="tabs" id="cat-tabs">
      <button class="tab active" data-tab="catbrand">Categories & Brands</button>
      <button class="tab" data-tab="products">Master Products</button>
      <button class="tab" data-tab="inventory">Inventory & Counts</button>
      <button class="tab" data-tab="supply">Suppliers, POs & Transfers</button>
      <button class="tab" data-tab="crm">Customers & Loyalty</button>
      <button class="tab" data-tab="finance">Discounts, Tax/GST & Expenses</button>
    </div>

    <div id="cat-body"></div>
  `;

  let currentTab = 'catbrand';
  const body = root.querySelector('#cat-body');
  const tabs = root.querySelectorAll('#cat-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#cat-reload').addEventListener('click', loadTab);

  async function loadTab() {
    if (!state.accessToken) {
      body.innerHTML = '<div class="card">Please sign in (Admin / Vendor / Cashier depending on permissions) to manage catalog & inventory modules.</div>';
      return;
    }
    body.innerHTML = '<div class="card">Loading...</div>';

    if (currentTab === 'catbrand') {
      try {
        const [catRes, brandRes] = await Promise.all([api.get('/categories'), api.get('/brands')]);
        const cats = Array.isArray(catRes) ? catRes : (catRes?.content || []);
        const brands = Array.isArray(brandRes) ? brandRes : (brandRes?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <div class="flex-between mb-8">
                <h3>Categories (${cats.length})</h3>
                <button class="btn secondary small" id="cat-bulk-btn" type="button">+ Bulk Add Categories</button>
              </div>
              <form id="cat-form" class="grid-2 mb-12">
                <label class="field"><span>Name(s) * (comma-separate for multiple)</span><input name="name" required placeholder="Beverages or Beverages, Snacks, Dairy" /></label>
                <label class="field"><span>Description</span><input name="description" placeholder="Optional description" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Category / Multiple</button></div>
              </form>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'name', label: 'Name' },
                { key: 'actions', label: 'Delete', render: (r) => `<button class="btn danger small cat-del" data-id="${esc(r.id)}">Delete</button>` },
              ], cats)}
            </div>

            <div class="card">
              <h3>Brands (${brands.length})</h3>
              <form id="brand-form" class="grid-2 mb-12">
                <label class="field"><span>Brand Name *</span><input name="name" required /></label>
                <label class="field"><span>Code / Description</span><input name="description" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Brand</button></div>
              </form>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'name', label: 'Name' },
                { key: 'actions', label: 'Delete', render: (r) => `<button class="btn danger small br-del" data-id="${esc(r.id)}">Delete</button>` },
              ], brands)}
            </div>
          </div>
        `;
        body.querySelector('#cat-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          const names = v.name.split(',').map((s) => s.trim()).filter(Boolean);
          try {
            if (names.length > 1) {
              const res = await api.post('/categories/bulk', names.map((name) => ({ name, description: strOrNull(v.description) })));
              toast(`Added ${res.createdCount} categories${res.errorCount ? `, ${res.errorCount} skipped` : ''}`, 'success');
            } else {
              await api.post('/categories', { name: names[0], description: strOrNull(v.description) });
              toast('Category added', 'success');
            }
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#cat-bulk-btn').addEventListener('click', () => {
          const modal = openModal('Bulk Add Multiple Categories', `
            <p class="small muted mb-8">Enter one category per line (<code>Name</code> or <code>Name, Description</code>) or switch to JSON array for <code>POST /api/v1/categories/bulk</code>.</p>
            <textarea id="bulk-cat-lines" rows="7" placeholder="Grocery, Daily essentials&#10;Beverages, Coffee &amp; cold drinks&#10;Bakery, Fresh bread &amp; pastries"></textarea>
            <div class="btn-row mt-12">
              <button class="btn primary" id="bulk-cat-submit" type="button">Add All Categories</button>
            </div>
            <div id="bulk-cat-res" class="mt-12"></div>
          `);
          modal.querySelector('#bulk-cat-submit').addEventListener('click', async () => {
            const raw = modal.querySelector('#bulk-cat-lines').value.trim();
            if (!raw) return;
            let payload;
            if (raw.startsWith('[')) {
              payload = JSON.parse(raw);
            } else {
              payload = raw.split(/\r?\n/).map((l) => l.trim()).filter(Boolean).map((line) => {
                const idx = line.indexOf(',');
                return idx === -1
                  ? { name: line, description: null }
                  : { name: line.slice(0, idx).trim(), description: line.slice(idx + 1).trim() || null };
              });
            }
            try {
              const res = await api.post('/categories/bulk', payload);
              toast(`Created ${res.createdCount} categories`, 'success');
              modal.querySelector('#bulk-cat-res').innerHTML = renderJsonBox(res);
              loadTab();
            } catch (err) { toast(err.message, 'error'); }
          });
        });
        body.querySelector('#brand-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.post('/brands', formValues(e.target)); toast('Brand added', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.cat-del').forEach((b) => b.addEventListener('click', async () => {
          try { await api.del(`/categories/${b.dataset.id}`); toast('Category deleted', 'info'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.br-del').forEach((b) => b.addEventListener('click', async () => {
          try { await api.del(`/brands/${b.dataset.id}`); toast('Brand deleted', 'info'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'products') {
      try {
        const [pRes, cRes, bRes, sRes] = await Promise.all([
          api.get('/products'),
          api.get('/categories').catch(() => []),
          api.get('/brands').catch(() => []),
          api.get('/stores').catch(() => []),
        ]);
        const prods = Array.isArray(pRes) ? pRes : (pRes?.content || []);
        const cats = Array.isArray(cRes) ? cRes : (cRes?.content || []);
        const brands = Array.isArray(bRes) ? bRes : (bRes?.content || []);
        const stores = Array.isArray(sRes) ? sRes : (sRes?.content || []);

        body.innerHTML = `
          <div class="card mb-16">
            <div class="flex-between mb-8">
              <h3>Create Master Product (/products)</h3>
              <div class="btn-row">
                <button class="btn secondary small" id="mp-bulk-btn" type="button">+ Bulk Add Multiple Products</button>
                <button class="btn small secondary" id="mp-export-btn" type="button">Export CSV</button>
              </div>
            </div>
            <form id="mp-add-form" class="grid-4">
              <label class="field"><span>Name *</span><input name="name" required /></label>
              <label class="field"><span>SKU *</span><input name="sku" required /></label>
              <label class="field"><span>Barcode</span><input name="barcode" /></label>
              <label class="field"><span>Price *</span><input name="price" type="number" step="0.01" required /></label>
              <label class="field"><span>Stock *</span><input name="stockQuantity" type="number" value="25" required /></label>
              <label class="field"><span>Category</span><select name="categoryId"><option value="">-- Optional --</option>${cats.map((c) => `<option value="${esc(c.id)}">${esc(c.name)}</option>`).join('')}</select></label>
              <label class="field"><span>Brand</span><select name="brandId"><option value="">-- Optional --</option>${brands.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('')}</select></label>
              <label class="field"><span>Store / Vendor</span><select name="storeId"><option value="">-- Default --</option>${stores.map((s) => `<option value="${esc(s.id)}">${esc(s.name)}</option>`).join('')}</select></label>
              <label class="field"><span>Description</span><input name="description" placeholder="Product description (optional)" /></label>
              <label class="field"><span>Image Link (optional, empty or URL)</span><input name="imageUrl" placeholder="Leave empty or https://..." /></label>
              <label class="field col-span-2"><span>Or Upload Image File (optional)</span><input name="file" type="file" accept="image/*" /></label>
              <div class="col-span-4"><button class="btn primary" type="submit">Create Product</button></div>
            </form>
          </div>
          <div class="card">
            <h3>Master Product Catalog (${prods.length})</h3>
            ${renderDataTable([
              { key: 'img', label: 'Img', render: (r) => avatarImg(r.imageUrl || r.imageUrls, r.name, 34) },
              { key: 'id', label: 'ID' },
              { key: 'name', label: 'Name' },
              { key: 'sku', label: 'SKU' },
              { key: 'storeName', label: 'Store / Vendor', render: (r) => esc(r.storeName || r.vendorName || r.storeId || '-') },
              { key: 'categoryName', label: 'Category', render: (r) => esc(r.categoryName || r.category?.name || '-') },
              { key: 'brandName', label: 'Brand', render: (r) => esc(r.brandName || r.brand?.name || '-') },
              { key: 'price', label: 'Price', render: (r) => money(r.price) },
              { key: 'stockQuantity', label: 'Stock' },
              { key: 'actions', label: 'Tools', render: (r) => `
                <div class="btn-row">
                  <button class="btn small primary mp-edit" data-id="${esc(r.id)}">Edit</button>
                  <button class="btn small secondary mp-hist" data-id="${esc(r.id)}">Price Hist</button>
                  <button class="btn small secondary mp-var" data-id="${esc(r.id)}">Variants</button>
                  <button class="btn small danger mp-del" data-id="${esc(r.id)}">Delete</button>
                </div>` },
            ], prods)}
          </div>
        `;
        body.querySelector('#mp-bulk-btn')?.addEventListener('click', () => {
          openBulkProductsModal({ cats, brands, stores, onDone: loadTab });
        });
        body.querySelector('#mp-export-btn')?.addEventListener('click', async () => {
          try {
            const name = await api.download('/products/export', 'products.csv');
            toast(`Downloaded ${name}`, 'success');
          } catch (err) { toast(`Export failed: ${err.message}`, 'error'); }
        });
        body.querySelector('#mp-add-form').addEventListener('submit', async (e) => {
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
              fd.append('stockQuantity', v.stockQuantity);
              if (v.categoryId) fd.append('categoryId', v.categoryId);
              if (v.brandId) fd.append('brandId', v.brandId);
              if (v.storeId) fd.append('storeId', v.storeId);
              fd.append('active', 'true');
              fd.append('file', fileInput.files[0]);
              await api.upload('/products', fd);
            } else {
              await api.post('/products', {
                name: v.name,
                sku: v.sku,
                barcode: strOrNull(v.barcode),
                description: strOrNull(v.description),
                price: Number(v.price),
                stockQuantity: Number(v.stockQuantity),
                categoryId: numOrNull(v.categoryId),
                brandId: numOrNull(v.brandId),
                storeId: numOrNull(v.storeId),
                imageUrl: strOrNull(v.imageUrl),
                active: true,
              });
            }
            toast('Product created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.mp-edit').forEach((b) => b.addEventListener('click', async () => {
          try {
            const [p, freshCats, freshBrands] = await Promise.all([
              api.get(`/products/${b.dataset.id}`),
              api.get('/categories').catch(() => cats),
              api.get('/brands').catch(() => brands),
            ]);
            const curCats = Array.isArray(freshCats) ? freshCats : (freshCats?.content || cats);
            const curBrands = Array.isArray(freshBrands) ? freshBrands : (freshBrands?.content || brands);
            const curCatId = Number(p.categoryId || p.category?.id || 0);
            const curBrandId = Number(p.brandId || p.brand?.id || 0);
            const modal = openModal(`Edit Product — ${p.name}`, `
              <form id="mp-edit-form" class="grid-2">
                <label class="field"><span>Name *</span><input name="name" value="${esc(p.name || '')}" required /></label>
                <label class="field"><span>SKU *</span><input name="sku" value="${esc(p.sku || '')}" required /></label>
                <label class="field"><span>Price *</span><input name="price" type="number" step="0.01" value="${esc(p.price ?? 0)}" required /></label>
                <label class="field"><span>Stock *</span><input name="stockQuantity" type="number" value="${esc(p.stockQuantity ?? 0)}" required /></label>
                <label class="field"><span>Category</span><select name="categoryId"><option value="">-- Optional --</option>${curCats.map((c) => `<option value="${esc(c.id)}" ${Number(c.id) === curCatId ? 'selected' : ''}>${esc(c.name)}</option>`).join('')}</select></label>
                <label class="field"><span>Brand</span><select name="brandId"><option value="">-- Optional --</option>${curBrands.map((br) => `<option value="${esc(br.id)}" ${Number(br.id) === curBrandId ? 'selected' : ''}>${esc(br.name)}</option>`).join('')}</select></label>
                <label class="field col-span-2"><span>Description</span><input name="description" value="${esc(p.description || '')}" placeholder="Product description" /></label>
                <label class="field col-span-2"><span>Image Link (optional)</span><input name="imageUrl" value="${esc(p.imageUrl || p.imageUrls || '')}" placeholder="Leave empty or https://..." /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Save Changes</button></div>
              </form>
            `);
            modal.querySelector('#mp-edit-form').addEventListener('submit', async (ev) => {
              ev.preventDefault();
              const v = formValues(ev.target);
              try {
                await api.put(`/products/${b.dataset.id}`, {
                  name: v.name,
                  sku: v.sku,
                  price: Number(v.price),
                  stockQuantity: Number(v.stockQuantity),
                  categoryId: numOrNull(v.categoryId),
                  brandId: numOrNull(v.brandId),
                  description: v.description?.trim() ?? '',
                  imageUrl: strOrNull(v.imageUrl),
                });
                toast('Product updated!', 'success');
                closeModal();
                loadTab();
              } catch (err) { toast(err.message, 'error'); }
            });
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.mp-hist').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Price History #${b.dataset.id}`, renderJsonBox(await api.get(`/products/${b.dataset.id}/price-history`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.mp-var').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Product Variants #${b.dataset.id}`, renderJsonBox(await api.get(`/products/${b.dataset.id}/variants`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.mp-del').forEach((b) => b.addEventListener('click', async () => {
          if (!confirm(`Delete product #${b.dataset.id}?`)) return;
          try { await api.del(`/products/${b.dataset.id}`); toast('Product deleted', 'info'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'inventory') {
      try {
        const [invRes, lowRes, outRes, movRes, valRes] = await Promise.all([
          api.get('/inventory').catch(() => []),
          api.get('/inventory/low-stock').catch(() => []),
          api.get('/inventory/out-of-stock').catch(() => []),
          api.get('/inventory/movements').catch(() => []),
          api.get('/inventory/valuation').catch(() => ({})),
        ]);
        const inv = Array.isArray(invRes) ? invRes : (invRes?.content || []);
        const low = Array.isArray(lowRes) ? lowRes : (lowRes?.content || []);
        const out = Array.isArray(outRes) ? outRes : (outRes?.content || []);
        const movs = Array.isArray(movRes) ? movRes : (movRes?.content || []);

        body.innerHTML = `
          <div class="kpi-grid mb-16">
            <div class="card kpi-card"><div class="muted small">Tracked Items</div><div class="kpi-val">${inv.length}</div></div>
            <div class="card kpi-card"><div class="muted small">Low Stock</div><div class="kpi-val">${low.length}</div></div>
            <div class="card kpi-card"><div class="muted small">Out of Stock</div><div class="kpi-val">${out.length}</div></div>
            <div class="card kpi-card"><div class="muted small">Valuation</div><div class="kpi-val">${valRes?.totalValue != null ? money(valRes.totalValue) : '-'}</div></div>
          </div>

          <div class="grid-2">
            <div class="card">
              <h3>Stock Adjustment / Stock-In / Stock-Out</h3>
              <form id="inv-adj-form" class="grid-2">
                <label class="field"><span>Action</span><select name="op"><option value="adjustments">Adjust</option><option value="stock-in">Stock In</option><option value="stock-out">Stock Out</option></select></label>
                <label class="field"><span>Product ID *</span><input name="productId" type="number" required /></label>
                <label class="field"><span>Quantity *</span><input name="quantity" type="number" required value="5" /></label>
                <label class="field"><span>Reason</span><input name="reason" value="Cycle count adjustment" /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Apply Inventory Change</button></div>
              </form>
            </div>
            <div class="card">
              <h3>Recent Stock Movements (${movs.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'productName', label: 'Product', render: (r) => esc(r.productName || r.productId || '-') },
                { key: 'movementType', label: 'Type' },
                { key: 'quantity', label: 'Qty' },
                { key: 'createdAt', label: 'Time', render: (r) => fmtDate(r.createdAt) },
              ], movs.slice(0, 10))}
            </div>
          </div>
          <div class="card mt-16">
            <h3>Inventory List (${inv.length})</h3>
            ${renderDataTable([
              { key: 'productId', label: 'Product ID', render: (r) => esc(r.productId ?? r.id) },
              { key: 'productName', label: 'Name', render: (r) => esc(r.productName || r.name || '-') },
              { key: 'stockQuantity', label: 'On Hand', render: (r) => esc(r.stockQuantity ?? r.quantity ?? 0) },
              { key: 'lowStockThreshold', label: 'Low Threshold' },
            ], inv)}
          </div>
        `;
        body.querySelector('#inv-adj-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post(`/inventory/${v.op}`, {
              productId: Number(v.productId),
              quantity: Number(v.quantity),
              reason: v.reason,
            });
            toast('Inventory updated!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'supply') {
      try {
        const [supRes, poRes, xferRes] = await Promise.all([
          api.get('/suppliers').catch(() => []),
          api.get('/purchase-orders').catch(() => []),
          api.get('/stock-transfers').catch(() => []),
        ]);
        const sups = Array.isArray(supRes) ? supRes : (supRes?.content || []);
        const pos = Array.isArray(poRes) ? poRes : (poRes?.content || []);
        const xfers = Array.isArray(xferRes) ? xferRes : (xferRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Add Supplier (/suppliers)</h3>
              <form id="sup-form" class="grid-2 mb-12">
                <label class="field"><span>Name *</span><input name="name" required /></label>
                <label class="field"><span>Code *</span><input name="code" required /></label>
                <label class="field"><span>Email</span><input name="email" type="email" /></label>
                <label class="field"><span>Phone</span><input name="phone" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Add Supplier</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'code', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'phone', label: 'Phone' }], sups)}
            </div>
            <div class="card">
              <h3>Purchase Orders (${pos.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'poNumber', label: 'PO #' },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Lifecycle', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small primary po-act" data-id="${esc(r.id)}" data-act="approve">Approve</button>
                    <button class="btn small secondary po-act" data-id="${esc(r.id)}" data-act="receive">Receive</button>
                    <button class="btn small danger po-act" data-id="${esc(r.id)}" data-act="cancel">Cancel</button>
                  </div>` },
              ], pos)}
            </div>
          </div>
          <div class="card mt-16">
            <h3>Stock Transfers (${xfers.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'transferNumber', label: 'Transfer #' },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
              { key: 'actions', label: 'Lifecycle', render: (r) => `
                <div class="btn-row">
                  <button class="btn small secondary xf-act" data-id="${esc(r.id)}" data-act="approve">Approve</button>
                  <button class="btn small primary xf-act" data-id="${esc(r.id)}" data-act="dispatch">Dispatch</button>
                  <button class="btn small secondary xf-act" data-id="${esc(r.id)}" data-act="receive">Receive</button>
                </div>` },
            ], xfers)}
          </div>
        `;
        body.querySelector('#sup-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.post('/suppliers', formValues(e.target)); toast('Supplier created!', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.po-act').forEach((b) => b.addEventListener('click', async () => {
          try { await api.post(`/purchase-orders/${b.dataset.id}/${b.dataset.act}`, {}); toast(`PO ${b.dataset.act} done`, 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.xf-act').forEach((b) => b.addEventListener('click', async () => {
          try { await api.post(`/stock-transfers/${b.dataset.id}/${b.dataset.act}`, {}); toast(`Transfer ${b.dataset.act} done`, 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'crm') {
      try {
        const [custRes, loyRes] = await Promise.all([
          api.get('/customers').catch(() => []),
          api.get('/loyalty/programs').catch(() => []),
        ]);
        const custs = Array.isArray(custRes) ? custRes : (custRes?.content || []);
        const progs = Array.isArray(loyRes) ? loyRes : (loyRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Add POS Customer (/customers)</h3>
              <form id="crm-cust-form" class="grid-2 mb-12">
                <label class="field"><span>Customer Name *</span><input name="name" required /></label>
                <label class="field"><span>Phone *</span><input name="phone" required /></label>
                <label class="field col-span-2"><span>Email</span><input name="email" type="email" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Create Customer</button></div>
              </form>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'name', label: 'Name', render: (r) => esc(r.name || r.fullName || '-') },
                { key: 'phone', label: 'Phone' },
                { key: 'actions', label: 'Loyalty', render: (r) => `<button class="btn small secondary c-bal" data-id="${esc(r.id)}">Points</button>` },
              ], custs)}
            </div>
            <div class="card">
              <h3>Loyalty Programs (${progs.length}) & Points Action</h3>
              <form id="loy-pts-form" class="grid-2 mb-12">
                <label class="field"><span>Action</span><select name="op"><option value="earn">Earn Points</option><option value="redeem">Redeem Points</option></select></label>
                <label class="field"><span>Customer ID *</span><input name="customerId" type="number" required /></label>
                <label class="field"><span>Points *</span><input name="points" type="number" required value="50" /></label>
                <label class="field"><span>Reference</span><input name="reference" value="POS promo" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Apply Loyalty Points</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'name', label: 'Program' }, { key: 'spendPerPoint', label: 'Spend/Pt' }], progs)}
            </div>
          </div>
        `;
        body.querySelector('#crm-cust-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try { await api.post('/customers', formValues(e.target)); toast('Customer created!', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#loy-pts-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post(`/loyalty/${v.op}`, { customerId: Number(v.customerId), points: Number(v.points), reference: v.reference });
            toast(`Points ${v.op} recorded!`, 'success');
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.c-bal').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Customer #${b.dataset.id} Loyalty Balance`, renderJsonBox(await api.get(`/loyalty/customers/${b.dataset.id}/balance`))); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    } else if (currentTab === 'finance') {
      try {
        const [discRes, promoRes, taxRes, expRes] = await Promise.all([
          api.get('/discounts').catch(() => []),
          api.get('/promotions').catch(() => []),
          api.get('/tax-rates').catch(() => []),
          api.get('/expenses').catch(() => []),
        ]);
        const discs = Array.isArray(discRes) ? discRes : (discRes?.content || []);
        const promos = Array.isArray(promoRes) ? promoRes : (promoRes?.content || []);
        const taxes = Array.isArray(taxRes) ? taxRes : (taxRes?.content || []);
        const exps = Array.isArray(expRes) ? expRes : (expRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Discounts (${discs.length}) & Promotions (${promos.length})</h3>
              <form id="disc-form" class="grid-2 mb-12">
                <label class="field"><span>Code *</span><input name="code" required placeholder="SAVE10" /></label>
                <label class="field"><span>Name *</span><input name="name" required placeholder="10% Off" /></label>
                <label class="field"><span>Type</span><select name="discountType"><option value="PERCENTAGE">PERCENTAGE</option><option value="FIXED">FIXED</option></select></label>
                <label class="field"><span>Value *</span><input name="value" type="number" step="0.01" required value="10" /></label>
                <div class="col-span-2"><button class="btn primary small" type="submit">Create Discount</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'code', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'value', label: 'Value' }], discs)}
            </div>

            <div class="card">
              <h3>Tax / GST Rates (${taxes.length}) & Expenses (${exps.length})</h3>
              <form id="tax-form" class="grid-3 mb-12">
                <label class="field"><span>Tax Name *</span><input name="name" required placeholder="GST 18%" /></label>
                <label class="field"><span>Rate % *</span><input name="ratePercent" type="number" step="0.01" required value="18" /></label>
                <div class="field align-end"><button class="btn primary small" type="submit">Add Tax Rate</button></div>
              </form>
              ${renderDataTable([{ key: 'id', label: 'ID' }, { key: 'name', label: 'Tax' }, { key: 'ratePercent', label: 'Rate %' }], taxes)}
              <hr />
              <h4>Expenses (${exps.length})</h4>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'description', label: 'Description' },
                { key: 'amount', label: 'Amount', render: (r) => money(r.amount) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Approve', render: (r) => `<button class="btn small primary exp-app" data-id="${esc(r.id)}">Approve</button>` },
              ], exps)}
            </div>
          </div>
        `;
        body.querySelector('#disc-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try { await api.post('/discounts', { ...v, value: Number(v.value) }); toast('Discount created!', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#tax-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try { await api.post('/tax-rates', { name: v.name, ratePercent: Number(v.ratePercent) }); toast('Tax rate created!', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.exp-app').forEach((b) => b.addEventListener('click', async () => {
          try { await api.post(`/expenses/${b.dataset.id}/approve`, {}); toast('Expense approved!', 'success'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) { body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`; }
    }
  }

  await loadTab();
}
