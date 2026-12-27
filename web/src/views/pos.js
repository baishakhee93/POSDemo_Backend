import { api, state } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, openModal,
  formValues, strOrNull, renderDataTable, renderJsonBox,
} from '../ui.js';

export async function renderPos(root) {
  let posBasket = [];
  let posCatalog = [];

  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>POS Register, Billing, Shifts, Payments & Invoices</h2>
        <p class="muted">Cashier live checkout terminal, cart holds/discounts, cash registers & shifts, sales history, split/cash payments, invoices/PDF/email & returns.</p>
      </div>
      <button class="btn secondary" id="pos-reload">Refresh Tab</button>
    </div>

    <div class="tabs" id="pos-tabs">
      <button class="tab active" data-tab="terminal">POS Quick Terminal</button>
      <button class="tab" data-tab="shifts">Registers & Shifts</button>
      <button class="tab" data-tab="sales">Sales & Legacy Orders</button>
      <button class="tab" data-tab="payments">Payments & Reconciliation</button>
      <button class="tab" data-tab="invoices">Invoices, Templates & Returns</button>
    </div>

    <div id="pos-body"></div>
  `;

  let currentTab = 'terminal';
  const body = root.querySelector('#pos-body');
  const tabs = root.querySelectorAll('#pos-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#pos-reload').addEventListener('click', loadTab);

  async function loadTab() {
    if (!state.accessToken) {
      body.innerHTML = '<div class="card">Please sign in as <strong>Cashier</strong> (`cashier@pos.local` / `Cashier@123`) or <strong>Super Admin</strong> to operate the POS terminal.</div>';
      return;
    }
    body.innerHTML = '<div class="card">Loading...</div>';

    if (currentTab === 'terminal') {
      try {
        const res = await api.get('/pos/products').catch(() => api.get('/products'));
        posCatalog = Array.isArray(res) ? res : (res?.content || []);
      } catch { posCatalog = []; }

      renderTerminal();
    } else if (currentTab === 'shifts') {
      try {
        const [regRes, curShift, shRes] = await Promise.all([
          api.get('/registers').catch(() => []),
          api.get('/shifts/current').catch(() => null),
          api.get('/shifts').catch(() => []),
        ]);
        const regs = Array.isArray(regRes) ? regRes : (regRes?.content || []);
        const shifts = Array.isArray(shRes) ? shRes : (shRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Current Shift</h3>
              ${curShift && curShift.id ? `
                <p><strong>Shift #${esc(curShift.id)}</strong> — ${statusBadge(curShift.status)}</p>
                <p class="small muted">Opening Cash: ${money(curShift.openingCash)} • Opened: ${fmtDate(curShift.openedAt)}</p>
                <div class="btn-row mt-8">
                  <button class="btn secondary small" id="sh-cash-in">+ Cash In</button>
                  <button class="btn secondary small" id="sh-cash-out">- Cash Out</button>
                  <button class="btn secondary small" id="sh-sum">Summary</button>
                  <button class="btn danger small" id="sh-close">Close Shift</button>
                </div>
              ` : `
                <p class="muted">No active shift currently open.</p>
                <form id="sh-open-form" class="grid-2 mt-8">
                  <label class="field"><span>Register</span>
                    <select name="registerId">${regs.map((r) => `<option value="${esc(r.id)}">${esc(r.name || r.code || `Register #${r.id}`)}</option>`).join('')}<option value="1">Register #1</option></select>
                  </label>
                  <label class="field"><span>Opening Cash</span><input name="openingCash" type="number" step="0.01" value="500" /></label>
                  <div class="col-span-2"><button class="btn primary" type="submit">Open Shift (/shifts/open)</button></div>
                </form>
              `}
              <hr />
              <h4>Create Register</h4>
              <form id="reg-form" class="grid-3">
                <label class="field"><span>Code</span><input name="code" required placeholder="REG-02" /></label>
                <label class="field"><span>Name</span><input name="name" required placeholder="Counter 2" /></label>
                <label class="field"><span>Store ID</span><input name="storeId" type="number" value="1" /></label>
                <div class="col-span-3"><button class="btn secondary small" type="submit">Create Register</button></div>
              </form>
            </div>

            <div class="card">
              <h3>Recent Shifts (${shifts.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'openingCash', label: 'Open', render: (r) => money(r.openingCash) },
                { key: 'closingCash', label: 'Close', render: (r) => r.closingCash != null ? money(r.closingCash) : '-' },
                { key: 'actions', label: 'Reconcile', render: (r) => `<button class="btn small secondary sh-rec" data-id="${esc(r.id)}">Reconcile</button>` },
              ], shifts)}
            </div>
          </div>
        `;

        body.querySelector('#sh-open-form')?.addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/shifts/open', { registerId: Number(v.registerId), openingCash: Number(v.openingCash) });
            toast('Shift opened!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#reg-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/registers', { code: v.code, name: v.name, storeId: Number(v.storeId) });
            toast('Register created!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sh-cash-in')?.addEventListener('click', async () => {
          const amount = Number(prompt('Cash-In Amount:', '100'));
          if (!amount) return;
          try { await api.post(`/shifts/${curShift.id}/cash-in`, { amount, reason: 'Drawer float' }); toast('Cash-in recorded', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sh-cash-out')?.addEventListener('click', async () => {
          const amount = Number(prompt('Cash-Out Amount:', '50'));
          if (!amount) return;
          try { await api.post(`/shifts/${curShift.id}/cash-out`, { amount, reason: 'Petty cash' }); toast('Cash-out recorded', 'success'); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sh-sum')?.addEventListener('click', async () => {
          try { openModal(`Shift #${curShift.id} Summary`, renderJsonBox(await api.get(`/shifts/${curShift.id}/summary`))); } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelector('#sh-close')?.addEventListener('click', async () => {
          const closingCash = Number(prompt('Counted closing cash:', String(curShift.openingCash || 500)));
          if (Number.isNaN(closingCash)) return;
          try {
            await api.post(`/shifts/${curShift.id}/close`, { closingCash, notes: 'End of shift' });
            toast('Shift closed!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.sh-rec').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Shift #${b.dataset.id} Reconciliation`, renderJsonBox(await api.get(`/shifts/${b.dataset.id}/reconciliation`))); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'sales') {
      try {
        const [posSalesRes, genSalesRes, heldCartsRes] = await Promise.all([
          api.get('/pos/sales').catch(() => []),
          api.get('/sales').catch(() => []),
          api.get('/carts/held').catch(() => []),
        ]);
        const posSales = Array.isArray(posSalesRes) ? posSalesRes : (posSalesRes?.content || []);
        const genSales = Array.isArray(genSalesRes) ? genSalesRes : (genSalesRes?.content || []);
        const held = Array.isArray(heldCartsRes) ? heldCartsRes : (heldCartsRes?.content || []);

        body.innerHTML = `
          <div class="stack">
            <div class="card">
              <h3>POS Register Sales (${posSales.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'saleNumber', label: 'Sale #', render: (r) => esc(r.saleNumber || r.receiptNumber || r.orderNumber || `#${r.id}`) },
                { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'createdAt', label: 'Time', render: (r) => fmtDate(r.createdAt) },
                { key: 'actions', label: 'Actions', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small secondary ps-rec" data-id="${esc(r.id)}">Receipt</button>
                    <button class="btn small primary ps-cash" data-id="${esc(r.id)}" data-amt="${esc(r.totalAmount ?? r.grandTotal ?? 0)}">Cash Pay</button>
                    <button class="btn small danger ps-ret" data-id="${esc(r.id)}">Return</button>
                  </div>` },
              ], posSales)}
            </div>

            <div class="card">
              <h3>All Sales & Held Carts (Sales: ${genSales.length}, Held: ${held.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'invoiceNumber', label: 'Ref #', render: (r) => esc(r.invoiceNumber || r.saleNumber || `#${r.id}`) },
                { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Actions', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small secondary gs-rec" data-id="${esc(r.id)}">Receipt</button>
                    <button class="btn small danger gs-void" data-id="${esc(r.id)}">Void</button>
                  </div>` },
              ], genSales)}
            </div>
          </div>
        `;
        body.querySelectorAll('.ps-rec').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`POS Receipt #${b.dataset.id}`, renderJsonBox(await api.get(`/pos/sales/${b.dataset.id}/receipt`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.ps-cash').forEach((b) => b.addEventListener('click', async () => {
          const amt = Number(prompt('Cash amount tendered:', b.dataset.amt || '100'));
          if (!amt) return;
          try {
            await api.post(`/pos/sales/${b.dataset.id}/cash-payments`, { amountReceived: amt });
            toast('Cash payment recorded!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.ps-ret').forEach((b) => b.addEventListener('click', async () => {
          const reason = prompt('Return reason:', 'Defective');
          if (!reason) return;
          try {
            const sale = await api.get(`/pos/sales/${b.dataset.id}`);
            const retItems = (sale.items || []).map((i) => ({ productId: Number(i.productId || i.product?.id), quantity: Number(i.quantity || 1) }));
            if (!retItems.length) { toast('No items found on sale.', 'warning'); return; }
            await api.post(`/pos/sales/${b.dataset.id}/returns`, { items: retItems, reason });
            toast('POS return processed!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.gs-rec').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Sale Receipt #${b.dataset.id}`, renderJsonBox(await api.get(`/sales/${b.dataset.id}/receipt`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.gs-void').forEach((b) => b.addEventListener('click', async () => {
          try { await api.post(`/sales/${b.dataset.id}/void`, { reason: 'Voided at POS' }); toast('Sale voided', 'info'); loadTab(); } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'payments') {
      try {
        const [pmRes, recRes] = await Promise.all([
          api.get('/payment-methods').catch(() => []),
          api.get('/payments/reconciliation').catch(() => ({})),
        ]);
        const pms = Array.isArray(pmRes) ? pmRes : (pmRes?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Record Cash / Initiate Payment</h3>
              <form id="pay-cash-form" class="grid-2">
                <label class="field"><span>Sale ID *</span><input name="saleId" type="number" required /></label>
                <label class="field"><span>Amount *</span><input name="amount" type="number" step="0.01" required /></label>
                <label class="field"><span>Method</span><select name="method"><option value="CASH">Cash (/payments/cash)</option><option value="INITIATE">Gateway (/payments/initiate)</option></select></label>
                <label class="field"><span>Provider / Ref</span><input name="provider" value="CASH" /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Process Payment</button></div>
              </form>
              <hr />
              <h4>Enabled Payment Methods</h4>
              ${renderDataTable([{ key: 'code', label: 'Code' }, { key: 'name', label: 'Name' }, { key: 'active', label: 'Status', render: (r) => statusBadge(r.active === false ? 'INACTIVE' : 'ACTIVE') }], pms)}
            </div>
            <div class="card">
              <h3>Payment Reconciliation</h3>
              ${renderJsonBox(recRes)}
            </div>
          </div>
        `;
        body.querySelector('#pay-cash-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            const path = v.method === 'CASH' ? '/payments/cash' : '/payments/initiate';
            const res = await api.post(path, { saleId: Number(v.saleId), amount: Number(v.amount), provider: v.provider });
            toast('Payment processed!', 'success');
            openModal('Payment Result', renderJsonBox(res));
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'invoices') {
      try {
        const [invRes, tplRes, retRes, refRes] = await Promise.all([
          api.get('/invoices').catch(() => []),
          api.get('/invoice-templates').catch(() => []),
          api.get('/returns').catch(() => []),
          api.get('/refunds').catch(() => []),
        ]);
        const invs = Array.isArray(invRes) ? invRes : (invRes?.content || []);
        const tpls = Array.isArray(tplRes) ? tplRes : (tplRes?.content || []);
        const rets = Array.isArray(retRes) ? retRes : (retRes?.content || []);
        const refs = Array.isArray(refRes) ? refRes : (refRes?.content || []);

        body.innerHTML = `
          <div class="stack">
            <div class="card">
              <h3>Invoices (${invs.length}) & Templates (${tpls.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'invoiceNumber', label: 'Invoice #' },
                { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Actions', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small secondary inv-rec" data-id="${esc(r.id)}">Receipt</button>
                    <button class="btn small secondary inv-pdf" data-id="${esc(r.id)}">PDF</button>
                    <button class="btn small primary inv-mail" data-id="${esc(r.id)}">Email</button>
                  </div>` },
              ], invs)}
            </div>
            <div class="card">
              <h3>Returns (${rets.length}) & Refunds (${refs.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'reason', label: 'Reason' },
                { key: 'refundAmount', label: 'Amount', render: (r) => money(r.refundAmount ?? r.amount) },
                { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
                { key: 'actions', label: 'Process', render: (r) => `
                  <div class="btn-row">
                    <button class="btn small primary ret-act" data-id="${esc(r.id)}" data-act="approve">Approve</button>
                    <button class="btn small secondary ret-act" data-id="${esc(r.id)}" data-act="refund">Refund</button>
                    <button class="btn small secondary ret-act" data-id="${esc(r.id)}" data-act="restock">Restock</button>
                    <button class="btn small danger ret-act" data-id="${esc(r.id)}" data-act="reject">Reject</button>
                  </div>` },
              ], rets)}
            </div>
          </div>
        `;
        body.querySelectorAll('.inv-rec').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Invoice #${b.dataset.id} Receipt`, renderJsonBox(await api.get(`/invoices/${b.dataset.id}/receipt`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.inv-pdf').forEach((b) => b.addEventListener('click', async () => {
          try {
            const name = await api.download(`/invoices/${b.dataset.id}/pdf`, `invoice-${b.dataset.id}.pdf`);
            toast(`Downloaded ${name}`, 'success');
          } catch (err) { toast(`PDF download failed: ${err.message}`, 'error'); }
        }));
        body.querySelectorAll('.inv-mail').forEach((b) => b.addEventListener('click', async () => {
          const email = prompt('Recipient email:');
          if (!email) return;
          try { await api.post(`/invoices/${b.dataset.id}/email`, { email }); toast('Invoice emailed!', 'success'); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.ret-act').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.post(`/returns/${b.dataset.id}/${b.dataset.act}`, {});
            toast(`Return ${b.dataset.act} executed!`, 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    }
  }

  function renderTerminal() {
    const subtotal = posBasket.reduce((s, item) => s + Number(item.price || 0) * Number(item.quantity), 0);
    body.innerHTML = `
      <div class="grid-pos">
        <div class="card">
          <div class="flex-between mb-12">
            <h3>POS Product Catalog (${posCatalog.length})</h3>
            <input id="pos-filter" type="search" placeholder="Filter by name, SKU, barcode..." />
          </div>
          <div id="pos-prod-grid" class="pos-prod-grid"></div>
        </div>

        <div class="card">
          <h3>Current Register Basket</h3>
          <div id="pos-basket-list">
            ${posBasket.length ? renderDataTable([
              { key: 'name', label: 'Item' },
              { key: 'price', label: 'Unit', render: (r) => money(r.price) },
              { key: 'quantity', label: 'Qty', render: (r) => `
                <div class="flex-row gap-4">
                  <button class="btn small secondary pb-dec" data-id="${esc(r.productId)}">-</button>
                  <span>${esc(r.quantity)}</span>
                  <button class="btn small secondary pb-inc" data-id="${esc(r.productId)}">+</button>
                </div>` },
              { key: 'del', label: '', render: (r) => `<button class="btn small danger pb-rem" data-id="${esc(r.productId)}">x</button>` },
            ], posBasket) : '<p class="muted">Click products on the left to add them to the ticket.</p>'}
          </div>
          <hr />
          <div class="flex-between mb-12">
            <strong>Estimated Subtotal</strong>
            <strong class="kpi-val">${money(subtotal)}</strong>
          </div>
          <div class="btn-row">
            <button class="btn secondary" id="pos-quote-btn" ${posBasket.length ? '' : 'disabled'}>Quote (/pos/sales/quote)</button>
            <button class="btn primary" id="pos-sell-btn" ${posBasket.length ? '' : 'disabled'}>Complete POS Sale</button>
            <button class="btn danger" id="pos-clear-btn">Clear</button>
          </div>
          <div id="pos-result-box" class="mt-12"></div>
        </div>
      </div>
    `;

    function drawProds(query = '') {
      const q = query.trim().toLowerCase();
      const filtered = q
        ? posCatalog.filter((p) => `${p.name} ${p.sku} ${p.barcode}`.toLowerCase().includes(q))
        : posCatalog;
      const box = body.querySelector('#pos-prod-grid');
      box.innerHTML = filtered.slice(0, 48).map((p) => `
        <button class="pos-tile" data-id="${esc(p.id)}">
          <div class="pos-tile-name">${esc(p.name)}</div>
          <div class="small muted">${esc(p.sku || '')} • Stock ${esc(p.stockQuantity ?? 0)}</div>
          <strong>${money(p.price)}</strong>
        </button>
      `).join('') || '<p class="muted">No matching POS products.</p>';

      box.querySelectorAll('.pos-tile').forEach((tile) => {
        tile.addEventListener('click', () => {
          const p = posCatalog.find((x) => String(x.id) === tile.dataset.id);
          if (!p) return;
          const existing = posBasket.find((b) => String(b.productId) === String(p.id));
          if (existing) existing.quantity += 1;
          else posBasket.push({ productId: p.id, name: p.name, price: p.price, quantity: 1 });
          renderTerminal();
        });
      });
    }

    drawProds();
    body.querySelector('#pos-filter').addEventListener('input', (e) => drawProds(e.target.value));
    body.querySelectorAll('.pb-dec').forEach((b) => b.addEventListener('click', () => {
      const item = posBasket.find((x) => String(x.productId) === b.dataset.id);
      if (item && item.quantity > 1) item.quantity -= 1;
      renderTerminal();
    }));
    body.querySelectorAll('.pb-inc').forEach((b) => b.addEventListener('click', () => {
      const item = posBasket.find((x) => String(x.productId) === b.dataset.id);
      if (item) item.quantity += 1;
      renderTerminal();
    }));
    body.querySelectorAll('.pb-rem').forEach((b) => b.addEventListener('click', () => {
      posBasket = posBasket.filter((x) => String(x.productId) !== b.dataset.id);
      renderTerminal();
    }));
    body.querySelector('#pos-clear-btn').addEventListener('click', () => { posBasket = []; renderTerminal(); });

    const payload = () => ({
      items: posBasket.map((b) => ({ productId: Number(b.productId), quantity: Number(b.quantity) })),
      paymentMethod: 'CASH',
    });

    body.querySelector('#pos-quote-btn').addEventListener('click', async () => {
      try {
        const res = await api.post('/pos/sales/quote', payload());
        body.querySelector('#pos-result-box').innerHTML = renderJsonBox(res);
      } catch (err) { toast(err.message, 'error'); }
    });

    body.querySelector('#pos-sell-btn').addEventListener('click', async () => {
      try {
        const res = await api.post('/pos/sales', payload());
        toast(`POS Sale completed! #${res.saleNumber || res.id}`, 'success');
        posBasket = [];
        openModal('POS Sale Completed & Receipt', renderJsonBox(res));
        renderTerminal();
      } catch (err) { toast(err.message, 'error'); }
    });
  }

  await loadTab();
}
