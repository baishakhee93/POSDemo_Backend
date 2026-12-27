import { api, state } from '../api.js';
import {
  esc, money, fmtDate, statusBadge, toast, openModal,
  formValues, strOrNull, renderDataTable, renderJsonBox,
} from '../ui.js';

export async function renderCustomer(root) {
  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Customer Marketplace, Cart & Orders</h2>
        <p class="muted">Manage shopping cart, delivery addresses, quote & place checkout orders, track deliveries, submit cancellations/returns, and write reviews.</p>
      </div>
      <button class="btn secondary" id="cust-reload">Refresh Tab</button>
    </div>

    <div class="tabs" id="cust-tabs">
      <button class="tab active" data-tab="cart">Cart & Checkout</button>
      <button class="tab" data-tab="addresses">Saved Addresses</button>
      <button class="tab" data-tab="orders">My Orders & Tracking</button>
    </div>

    <div id="cust-body"></div>
  `;

  let currentTab = 'cart';
  const body = root.querySelector('#cust-body');
  const tabs = root.querySelectorAll('#cust-tabs .tab');

  tabs.forEach((t) => {
    t.addEventListener('click', () => {
      tabs.forEach((x) => x.classList.remove('active'));
      t.classList.add('active');
      currentTab = t.dataset.tab;
      loadTab();
    });
  });
  root.querySelector('#cust-reload').addEventListener('click', loadTab);

  async function loadTab() {
    if (!state.accessToken) {
      body.innerHTML = '<div class="card">Please sign in as a <strong>Customer</strong> (`customer@pos.local` / `Customer@123`) to manage your cart, addresses, and orders.</div>';
      return;
    }
    body.innerHTML = '<div class="card">Loading...</div>';

    if (currentTab === 'cart') {
      try {
        const [cart, addrRes] = await Promise.all([
          api.get('/cart').catch(() => ({ items: [] })),
          api.get('/addresses').catch(() => []),
        ]);
        const items = cart?.items || [];
        const addrs = Array.isArray(addrRes) ? addrRes : (addrRes?.content || []);

        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Add Product by ID (/cart/items)</h3>
              <form id="cust-add-item" class="grid-3">
                <label class="field"><span>Product ID *</span><input name="productId" type="number" required /></label>
                <label class="field"><span>Qty *</span><input name="quantity" type="number" value="1" min="1" required /></label>
                <div class="field align-end"><button class="btn primary" type="submit">Add to Cart</button></div>
              </form>
              <hr />
              <h3>Cart Items (${items.length})</h3>
              ${renderDataTable([
                { key: 'productName', label: 'Product', render: (r) => esc(r.productName || r.product?.name || `#${r.productId}`) },
                { key: 'unitPrice', label: 'Price', render: (r) => money(r.unitPrice ?? r.price) },
                { key: 'quantity', label: 'Qty', render: (r) => `
                  <div class="flex-row gap-4">
                    <button class="btn small secondary ci-qty" data-id="${esc(r.id)}" data-q="${Math.max(1, Number(r.quantity) - 1)}">-</button>
                    <span>${esc(r.quantity)}</span>
                    <button class="btn small secondary ci-qty" data-id="${esc(r.id)}" data-q="${Number(r.quantity) + 1}">+</button>
                  </div>` },
                { key: 'lineTotal', label: 'Subtotal', render: (r) => money(r.lineTotal ?? r.subtotal ?? (Number(r.unitPrice || r.price || 0) * Number(r.quantity || 1))) },
                { key: 'actions', label: 'Remove', render: (r) => `<button class="btn danger small ci-del" data-id="${esc(r.id)}">Remove</button>` },
              ], items, 'Your marketplace cart is empty. Browse Guest Storefront to add items!')}
            </div>

            <div class="card">
              <h3>Checkout & Quote</h3>
              <form id="cust-checkout-form">
                <label class="field"><span>Delivery Address</span>
                  <select name="addressId">
                    <option value="">-- Select Address --</option>
                    ${addrs.map((a) => `<option value="${esc(a.id)}">${esc(a.label || a.recipientName || 'Address')} — ${esc(a.line1 || a.addressLine1 || a.city || '')}</option>`).join('')}
                  </select>
                </label>
                <label class="field"><span>Coupon Code (optional)</span><input name="couponCode" placeholder="PROMO10" /></label>
                <label class="field"><span>Payment Method</span>
                  <select name="paymentMethod">
                    <option value="COD">Cash on Delivery (COD)</option>
                    <option value="UPI">UPI</option>
                    <option value="CARD">Card</option>
                  </select>
                </label>
                <label class="field"><span>Delivery Notes</span><input name="notes" placeholder="Leave at reception" /></label>
                <div class="btn-row mt-12">
                  <button class="btn secondary" type="button" id="cust-quote-btn">Get Quote (/checkout/quote)</button>
                  <button class="btn primary" type="submit">Place Order (/checkout/orders)</button>
                </div>
              </form>
              <div id="cust-quote-box" class="mt-12"></div>
            </div>
          </div>
        `;

        body.querySelector('#cust-add-item').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/cart/items', { productId: Number(v.productId), quantity: Number(v.quantity) });
            toast('Item added to cart!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });

        body.querySelectorAll('.ci-qty').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.patch(`/cart/items/${b.dataset.id}`, { quantity: Number(b.dataset.q) });
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));

        body.querySelectorAll('.ci-del').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.del(`/cart/items/${b.dataset.id}`);
            toast('Item removed', 'info');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));

        body.querySelector('#cust-quote-btn').addEventListener('click', async () => {
          const v = formValues(body.querySelector('#cust-checkout-form'));
          const checkoutItems = items.map((i) => ({ productId: Number(i.productId || i.product?.id), quantity: Number(i.quantity) }));
          if (!checkoutItems.length) { toast('Add at least 1 item to your cart first.', 'warning'); return; }
          if (!v.addressId) { toast('Add & select a delivery address first.', 'warning'); return; }
          try {
            const q = await api.post('/checkout/quote', {
              addressId: Number(v.addressId),
              items: checkoutItems,
              paymentMethod: v.paymentMethod,
            });
            body.querySelector('#cust-quote-box').innerHTML = renderJsonBox(q);
          } catch (err) { toast(err.message, 'error'); }
        });

        body.querySelector('#cust-checkout-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          const checkoutItems = items.map((i) => ({ productId: Number(i.productId || i.product?.id), quantity: Number(i.quantity) }));
          if (!checkoutItems.length) { toast('Your cart is empty.', 'warning'); return; }
          if (!v.addressId) { toast('Please add & select a delivery address first.', 'warning'); return; }
          try {
            const ord = await api.post('/checkout/orders', {
              addressId: Number(v.addressId),
              items: checkoutItems,
              paymentMethod: v.paymentMethod,
              clientOrderId: `WEB-${Date.now()}`,
            });
            toast(`Order placed! #${ord.orderNumber || ord.id}`, 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'addresses') {
      try {
        const res = await api.get('/addresses');
        const addrs = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="grid-2">
            <div class="card">
              <h3>Add Delivery Address (/addresses)</h3>
              <form id="addr-form" class="grid-2">
                <label class="field"><span>Label</span><input name="label" value="Home" /></label>
                <label class="field"><span>Recipient Name *</span><input name="recipientName" required /></label>
                <label class="field"><span>Phone *</span><input name="phone" required /></label>
                <label class="field"><span>Postal Code *</span><input name="postalCode" required /></label>
                <label class="field col-span-2"><span>Address Line 1 *</span><input name="line1" required /></label>
                <label class="field"><span>City *</span><input name="city" required /></label>
                <label class="field"><span>State *</span><input name="state" required /></label>
                <div class="col-span-2"><button class="btn primary" type="submit">Save Address</button></div>
              </form>
            </div>
            <div class="card">
              <h3>Saved Addresses (${addrs.length})</h3>
              ${renderDataTable([
                { key: 'id', label: 'ID' },
                { key: 'label', label: 'Label' },
                { key: 'recipientName', label: 'Recipient' },
                { key: 'line1', label: 'Address', render: (r) => `${esc(r.line1 || r.addressLine1 || '')}, ${esc(r.city || '')}` },
                { key: 'actions', label: 'Delete', render: (r) => `<button class="btn danger small addr-del" data-id="${esc(r.id)}">Delete</button>` },
              ], addrs)}
            </div>
          </div>
        `;
        body.querySelector('#addr-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          const v = formValues(e.target);
          try {
            await api.post('/addresses', { ...v, addressLine1: v.line1 });
            toast('Address saved!', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        });
        body.querySelectorAll('.addr-del').forEach((b) => b.addEventListener('click', async () => {
          try {
            await api.del(`/addresses/${b.dataset.id}`);
            toast('Address removed.', 'info');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    } else if (currentTab === 'orders') {
      try {
        const res = await api.get('/customer/orders');
        const orders = Array.isArray(res) ? res : (res?.content || []);
        body.innerHTML = `
          <div class="card">
            <h3>My Customer Orders (${orders.length})</h3>
            ${renderDataTable([
              { key: 'id', label: 'ID' },
              { key: 'orderNumber', label: 'Order #' },
              { key: 'totalAmount', label: 'Total', render: (r) => money(r.totalAmount ?? r.grandTotal) },
              { key: 'status', label: 'Status', render: (r) => statusBadge(r.status) },
              { key: 'createdAt', label: 'Ordered', render: (r) => fmtDate(r.createdAt) },
              { key: 'actions', label: 'Actions', render: (r) => `
                <div class="btn-row">
                  <button class="btn small secondary co-det" data-id="${esc(r.id)}">Details</button>
                  <button class="btn small secondary co-trk" data-id="${esc(r.id)}">Track</button>
                  <button class="btn small danger co-can" data-id="${esc(r.id)}">Cancel</button>
                  <button class="btn small secondary co-ret" data-id="${esc(r.id)}">Return</button>
                </div>` },
            ], orders)}
          </div>
        `;
        body.querySelectorAll('.co-det').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Order #${b.dataset.id}`, renderJsonBox(await api.get(`/customer/orders/${b.dataset.id}`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.co-trk').forEach((b) => b.addEventListener('click', async () => {
          try { openModal(`Tracking #${b.dataset.id}`, renderJsonBox(await api.get(`/orders/${b.dataset.id}/tracking`))); } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.co-can').forEach((b) => b.addEventListener('click', async () => {
          const reason = prompt('Cancellation reason:', 'Changed my mind');
          if (!reason) return;
          try {
            await api.post(`/orders/${b.dataset.id}/cancellation-requests`, { reason });
            toast('Cancellation request submitted', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
        body.querySelectorAll('.co-ret').forEach((b) => b.addEventListener('click', async () => {
          const reason = prompt('Return reason:', 'Damaged item');
          if (!reason) return;
          try {
            const ord = await api.get(`/customer/orders/${b.dataset.id}`);
            const retItems = (ord.items || []).map((i) => ({ productId: Number(i.productId || i.product?.id), quantity: Number(i.quantity || 1) }));
            if (!retItems.length) { toast('No returnable items found on order.', 'warning'); return; }
            await api.post(`/orders/${b.dataset.id}/returns`, { items: retItems, reason });
            toast('Return request submitted', 'success');
            loadTab();
          } catch (err) { toast(err.message, 'error'); }
        }));
      } catch (err) {
        body.innerHTML = `<div class="card error-box">${esc(err.message)}</div>`;
      }
    }
  }

  await loadTab();
}
