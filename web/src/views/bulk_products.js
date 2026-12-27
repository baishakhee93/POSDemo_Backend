import { api } from '../api.js';
import { esc, toast, openModal, closeModal, numOrNull, strOrNull, renderJsonBox } from '../ui.js';

export function openBulkProductsModal({ cats = [], brands = [], stores = [], defaultStoreId = null, onDone }) {
  const catOpts = cats.map((c) => `<option value="${esc(c.id)}">${esc(c.name)}</option>`).join('');
  const brandOpts = brands.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('');
  const storeOpts = stores.map((s) => `<option value="${esc(s.id)}" ${defaultStoreId && Number(defaultStoreId) === Number(s.id) ? 'selected' : ''}>${esc(s.name)}</option>`).join('');

  const modal = openModal('Bulk Add / Import Multiple Products', `
    <div class="tabs" id="bulk-tabs">
      <button class="tab active" data-mode="rows" type="button">Multi-Row Table</button>
      <button class="tab" data-mode="csv" type="button">Paste CSV Lines</button>
      <button class="tab" data-mode="json" type="button">JSON Array</button>
    </div>

    <div id="bulk-rows-pane">
      <p class="small muted mb-8">Add as many product rows as needed, then submit all together via <code>POST /api/v1/products/bulk-import</code>.</p>
      <div class="table-wrap">
        <table class="data-table" id="bulk-rows-table">
          <thead>
            <tr>
              <th>Name *</th>
              <th>SKU *</th>
              <th>Barcode</th>
              <th>Price *</th>
              <th>Cost</th>
              <th>Tax %</th>
              <th>Stock *</th>
              <th>Category</th>
              <th>Brand</th>
              <th>Description</th>
              <th>Image URL (optional)</th>
              ${stores.length ? '<th>Store</th>' : ''}
              <th></th>
            </tr>
          </thead>
          <tbody id="bulk-tbody"></tbody>
        </table>
      </div>
      <div class="btn-row mt-12">
        <button class="btn secondary small" id="bulk-add-row" type="button">+ Add Another Row</button>
        <button class="btn secondary small" id="bulk-add-5" type="button">+ Add 5 Rows</button>
        <button class="btn primary" id="bulk-submit-rows" type="button">Import All Rows</button>
      </div>
    </div>

    <div id="bulk-csv-pane" style="display:none">
      <p class="small muted mb-8">Paste one product per line: <code>name,sku,price,stockQuantity,barcode,costPrice,taxRatePercent,imageUrl</code> (imageUrl can be empty or a link)</p>
      <textarea id="bulk-csv-text" rows="8" placeholder="Cold Brew 250ml,VND-CB-001,4.50,40,8909001000011,2.00,5,&#10;Iced Mocha 250ml,VND-IM-002,5.20,35,8909001000028,2.40,5,https://example.com/mocha.jpg"></textarea>
      <div class="btn-row mt-12">
        <button class="btn primary" id="bulk-submit-csv" type="button">Parse & Import CSV Rows</button>
      </div>
    </div>

    <div id="bulk-json-pane" style="display:none">
      <p class="small muted mb-8">Paste a JSON array of <code>ProductRequest</code> objects (<code>imageUrl</code> can be empty <code>""</code> or a URL link):</p>
      <textarea id="bulk-json-text" rows="10">[
  {
    "name": "Cold Brew 250ml",
    "sku": "VND-CB-001",
    "barcode": "8909001000011",
    "description": "Chilled cold brew coffee 250ml",
    "categoryId": 1,
    "brandId": 1,
    "price": 4.5,
    "costPrice": 2.0,
    "taxRatePercent": 5.0,
    "stockQuantity": 40,
    "lowStockThreshold": 5,
    "imageUrl": "",
    "active": true
  },
  {
    "name": "Iced Mocha 250ml",
    "sku": "VND-IM-002",
    "barcode": "8909001000028",
    "description": "Iced chocolate mocha 250ml",
    "categoryId": 1,
    "brandId": 1,
    "price": 5.2,
    "costPrice": 2.4,
    "taxRatePercent": 5.0,
    "stockQuantity": 35,
    "lowStockThreshold": 5,
    "imageUrl": "",
    "active": true
  }
]</textarea>
      <div class="btn-row mt-12">
        <button class="btn primary" id="bulk-submit-json" type="button">Import JSON Array</button>
      </div>
    </div>

    <div id="bulk-result" class="mt-12"></div>
  `, '980px');

  const tbody = modal.querySelector('#bulk-tbody');
  const resultBox = modal.querySelector('#bulk-result');

  function addRow() {
    const tr = document.createElement('tr');
    tr.innerHTML = `
      <td><input name="name" placeholder="Product Name" style="min-width:140px" /></td>
      <td><input name="sku" placeholder="SKU-001" style="min-width:110px" /></td>
      <td><input name="barcode" placeholder="890..." style="min-width:110px" /></td>
      <td><input name="price" type="number" step="0.01" placeholder="10.00" style="min-width:80px" /></td>
      <td><input name="costPrice" type="number" step="0.01" placeholder="5.00" style="min-width:75px" /></td>
      <td><input name="taxRatePercent" type="number" step="0.01" value="5" style="min-width:65px" /></td>
      <td><input name="stockQuantity" type="number" value="25" style="min-width:75px" /></td>
      <td><select name="categoryId" style="min-width:110px"><option value="">--</option>${catOpts}</select></td>
      <td><select name="brandId" style="min-width:110px"><option value="">--</option>${brandOpts}</select></td>
      <td><input name="description" placeholder="Description" style="min-width:130px" /></td>
      <td><input name="imageUrl" placeholder="Empty or https://..." style="min-width:140px" /></td>
      ${stores.length ? `<td><select name="storeId" style="min-width:110px"><option value="">--</option>${storeOpts}</select></td>` : ''}
      <td><button class="btn danger small row-del" type="button">x</button></td>
    `;
    tr.querySelector('.row-del').addEventListener('click', () => tr.remove());
    tbody.appendChild(tr);
  }

  addRow();
  addRow();

  modal.querySelectorAll('#bulk-tabs .tab').forEach((btn) => {
    btn.addEventListener('click', () => {
      modal.querySelectorAll('#bulk-tabs .tab').forEach((x) => x.classList.remove('active'));
      btn.classList.add('active');
      const mode = btn.dataset.mode;
      modal.querySelector('#bulk-rows-pane').style.display = mode === 'rows' ? '' : 'none';
      modal.querySelector('#bulk-csv-pane').style.display = mode === 'csv' ? '' : 'none';
      modal.querySelector('#bulk-json-pane').style.display = mode === 'json' ? '' : 'none';
    });
  });

  modal.querySelector('#bulk-add-row').addEventListener('click', addRow);
  modal.querySelector('#bulk-add-5').addEventListener('click', () => {
    for (let i = 0; i < 5; i += 1) addRow();
  });

  async function submitBulkPayload(items) {
    if (!items.length) {
      toast('Add at least one valid product item before importing.', 'warning');
      return;
    }
    try {
      const res = await api.post('/products/bulk-import', items);
      const imported = res.importedCount ?? 0;
      const errors = res.errorCount ?? 0;
      toast(`Imported ${imported} product(s)${errors ? `, ${errors} error(s)` : ''}`, errors ? 'warning' : 'success');
      resultBox.innerHTML = renderJsonBox(res);
      if (imported > 0 && typeof onDone === 'function') {
        await onDone();
        if (errors === 0) closeModal();
      }
    } catch (err) {
      toast(`Bulk import failed: ${err.message}`, 'error');
    }
  }

  modal.querySelector('#bulk-submit-rows').addEventListener('click', () => {
    const items = [];
    tbody.querySelectorAll('tr').forEach((tr) => {
      const val = (n) => tr.querySelector(`[name="${n}"]`)?.value?.trim() || '';
      const name = val('name');
      const sku = val('sku');
      const price = numOrNull(val('price'));
      const stockQuantity = numOrNull(val('stockQuantity'));
      if (!name || !sku || price === null || stockQuantity === null) return;
      items.push({
        name,
        sku,
        barcode: strOrNull(val('barcode')),
        price,
        costPrice: numOrNull(val('costPrice')),
        taxRatePercent: numOrNull(val('taxRatePercent')),
        stockQuantity,
        categoryId: numOrNull(val('categoryId')),
        brandId: numOrNull(val('brandId')),
        description: strOrNull(val('description')),
        imageUrl: strOrNull(val('imageUrl')),
        storeId: numOrNull(val('storeId')) ?? numOrNull(defaultStoreId),
        active: true,
      });
    });
    submitBulkPayload(items);
  });

  modal.querySelector('#bulk-submit-csv').addEventListener('click', () => {
    const lines = modal.querySelector('#bulk-csv-text').value
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter((l) => l && !l.toLowerCase().startsWith('name,'));
    const items = [];
    for (const line of lines) {
      const [name, sku, price, stockQuantity, barcode, costPrice, taxRatePercent, imageUrl] = line.split(',').map((s) => s.trim());
      if (!name || !sku || price === undefined || stockQuantity === undefined) continue;
      items.push({
        name,
        sku,
        price: Number(price),
        stockQuantity: Number(stockQuantity),
        barcode: strOrNull(barcode),
        costPrice: numOrNull(costPrice),
        taxRatePercent: numOrNull(taxRatePercent),
        imageUrl: strOrNull(imageUrl),
        storeId: numOrNull(defaultStoreId),
        active: true,
      });
    }
    submitBulkPayload(items);
  });

  modal.querySelector('#bulk-submit-json').addEventListener('click', () => {
    try {
      const parsed = JSON.parse(modal.querySelector('#bulk-json-text').value);
      if (!Array.isArray(parsed)) {
        toast('JSON must be an array of product objects: [ { ... }, { ... } ]', 'error');
        return;
      }
      submitBulkPayload(parsed);
    } catch (err) {
      toast(`Invalid JSON: ${err.message}`, 'error');
    }
  });
}
