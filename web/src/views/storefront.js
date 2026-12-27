import { api, state, resolveFileUrl } from '../api.js';
import { esc, money, fmtDate, statusBadge, toast, openModal, renderJsonBox } from '../ui.js';

export async function renderStorefront(root) {
  let categories = [];
  let categoryTree = [];
  let brands = [];
  let products = [];
  let totalElements = 0;

  let filters = {
    q: '',
    categoryId: '',
    brandId: '',
    page: 0,
    size: 16,
  };

  root.innerHTML = `
    <div class="section-header">
      <div>
        <h2>Guest Storefront & Marketplace Catalog</h2>
        <p class="muted">Browse public storefront products, categories, brand filters, reviews, and add items directly to your customer cart.</p>
      </div>
      <div class="btn-row">
        <button class="btn secondary" id="sf-tree-btn">Category Tree</button>
        <button class="btn secondary" id="sf-refresh-btn">Refresh</button>
      </div>
    </div>

    <div class="card filter-bar">
      <div class="grid-4">
        <label class="field">
          <span>Search Products</span>
          <input id="sf-search" type="search" placeholder="Name, SKU, barcode..." value="${esc(filters.q)}" />
        </label>
        <label class="field">
          <span>Category</span>
          <select id="sf-category"><option value="">All Categories</option></select>
        </label>
        <label class="field">
          <span>Brand</span>
          <select id="sf-brand"><option value="">All Brands</option></select>
        </label>
        <div class="field align-end">
          <button class="btn primary" id="sf-search-btn">Search / Filter</button>
        </div>
      </div>
    </div>

    <div id="sf-stats" class="muted mb-12">Loading storefront...</div>
    <div id="sf-grid" class="product-grid"></div>
    <div class="pagination-bar" id="sf-pagination"></div>
  `;

  async function loadMeta() {
    const [catRes, treeRes, brandRes] = await Promise.allSettled([
      api.get('/storefront/categories', null, { auth: false }),
      api.get('/storefront/categories/tree', null, { auth: false }),
      api.get('/storefront/brands', null, { auth: false }),
    ]);
    categories = catRes.status === 'fulfilled' ? (Array.isArray(catRes.value) ? catRes.value : catRes.value?.content || []) : [];
    categoryTree = treeRes.status === 'fulfilled' ? treeRes.value : [];
    brands = brandRes.status === 'fulfilled' ? (Array.isArray(brandRes.value) ? brandRes.value : brandRes.value?.content || []) : [];

    const catSel = root.querySelector('#sf-category');
    catSel.innerHTML = '<option value="">All Categories</option>' +
      categories.map((c) => `<option value="${esc(c.id)}">${esc(c.name)}</option>`).join('');

    const brandSel = root.querySelector('#sf-brand');
    brandSel.innerHTML = '<option value="">All Brands</option>' +
      brands.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('');
  }

  async function loadProducts() {
    const grid = root.querySelector('#sf-grid');
    const stats = root.querySelector('#sf-stats');
    grid.innerHTML = '<div class="card">Loading products...</div>';
    try {
      let data;
      if (filters.q.trim()) {
        data = await api.get('/storefront/products/search', {
          q: filters.q.trim(),
          page: filters.page,
          size: filters.size,
        }, { auth: false });
      } else {
        data = await api.get('/storefront/products', {
          categoryId: filters.categoryId || undefined,
          brandId: filters.brandId || undefined,
          page: filters.page,
          size: filters.size,
        }, { auth: false });
      }
      products = Array.isArray(data) ? data : (data?.content || []);
      totalElements = data?.totalElements ?? products.length;
      stats.textContent = `Showing ${products.length} product(s) (Total: ${totalElements})`;
      renderGrid();
      renderPagination(data?.totalPages ?? 1);
    } catch (err) {
      grid.innerHTML = `<div class="card error-box">Failed to load storefront: ${esc(err.message)}</div>`;
      stats.textContent = 'Error loading catalog';
    }
  }

  function renderGrid() {
    const grid = root.querySelector('#sf-grid');
    if (!products.length) {
      grid.innerHTML = '<div class="card muted">No storefront products found for this filter.</div>';
      return;
    }
    grid.innerHTML = products.map((p) => {
      const imgUrl = resolveFileUrl(p.imageUrl || p.images?.[0]?.url || p.images?.[0]);
      return `
        <div class="product-card card">
          <div class="product-thumb">
            ${imgUrl
              ? `<img src="${esc(imgUrl)}" alt="${esc(p.name)}" />`
              : `<div class="thumb-placeholder">${esc((p.name || 'P').slice(0, 2).toUpperCase())}</div>`}
          </div>
          <div class="product-body">
            <div class="product-meta">
              <span class="badge badge-info">${esc(p.categoryName || p.category?.name || 'General')}</span>
              ${p.brandName || p.brand?.name ? `<span class="badge">${esc(p.brandName || p.brand?.name)}</span>` : ''}
            </div>
            <h3 class="product-title">${esc(p.name)}</h3>
            <div class="muted small">SKU: ${esc(p.sku || '-')} ${p.storeName ? `• ${esc(p.storeName)}` : ''}</div>
            <div class="product-price-row">
              <strong>${money(p.price)}</strong>
              <span class="small muted">Stock: ${esc(p.stockQuantity ?? 0)}</span>
            </div>
            <div class="btn-row mt-8">
              <button class="btn small secondary sf-view-btn" data-id="${esc(p.id)}">Details & Reviews</button>
              <button class="btn small primary sf-cart-btn" data-id="${esc(p.id)}">+ Add to Cart</button>
            </div>
          </div>
        </div>
      `;
    }).join('');

    grid.querySelectorAll('.sf-view-btn').forEach((btn) => {
      btn.addEventListener('click', () => openProductDetail(btn.dataset.id));
    });
    grid.querySelectorAll('.sf-cart-btn').forEach((btn) => {
      btn.addEventListener('click', () => quickAddToCart(btn.dataset.id));
    });
  }

  function renderPagination(totalPages) {
    const bar = root.querySelector('#sf-pagination');
    if (totalPages <= 1) {
      bar.innerHTML = '';
      return;
    }
    bar.innerHTML = `
      <button class="btn small secondary" id="sf-prev" ${filters.page <= 0 ? 'disabled' : ''}>Previous</button>
      <span class="muted">Page ${filters.page + 1} of ${totalPages}</span>
      <button class="btn small secondary" id="sf-next" ${filters.page + 1 >= totalPages ? 'disabled' : ''}>Next</button>
    `;
    bar.querySelector('#sf-prev')?.addEventListener('click', () => {
      filters.page = Math.max(0, filters.page - 1);
      loadProducts();
    });
    bar.querySelector('#sf-next')?.addEventListener('click', () => {
      filters.page += 1;
      loadProducts();
    });
  }

  async function quickAddToCart(productId) {
    if (!state.accessToken) {
      toast('Please sign in first (Customer role or any authenticated user) to add items to your online cart.', 'warning');
      return;
    }
    try {
      await api.post('/cart/items', { productId: Number(productId), quantity: 1 });
      toast('Added 1 item to your marketplace cart!', 'success');
    } catch (err) {
      toast(`Could not add to cart: ${err.message}`, 'error');
    }
  }

  async function openProductDetail(productId) {
    try {
      const [detail, reviews] = await Promise.all([
        api.get(`/storefront/products/${productId}`, null, { auth: false }),
        api.get(`/products/${productId}/reviews`, null, { auth: !!state.accessToken }).catch(() => []),
      ]);
      const reviewList = Array.isArray(reviews) ? reviews : (reviews?.reviews || reviews?.content || []);
      const imgUrl = resolveFileUrl(detail.imageUrl || detail.images?.[0]?.url || detail.images?.[0]);

      const modal = openModal(`Product: ${detail.name}`, `
        <div class="grid-2">
          <div>
            ${imgUrl ? `<img class="detail-hero" src="${esc(imgUrl)}" alt="${esc(detail.name)}" />` : '<div class="thumb-placeholder large">No Image</div>'}
          </div>
          <div class="detail-kv">
            <p><strong>SKU:</strong> ${esc(detail.sku || '-')}</p>
            <p><strong>Barcode:</strong> ${esc(detail.barcode || '-')}</p>
            <p><strong>Price:</strong> ${money(detail.price)} (Tax ${esc(detail.taxRatePercent ?? 0)}%)</p>
            <p><strong>Stock:</strong> ${esc(detail.stockQuantity ?? 0)}</p>
            <p><strong>Category:</strong> ${esc(detail.categoryName || detail.category?.name || '-')}</p>
            <p><strong>Brand:</strong> ${esc(detail.brandName || detail.brand?.name || '-')}</p>
            <p><strong>Vendor / Store:</strong> ${esc(detail.vendorName || detail.storeName || '-')}</p>
            <p><strong>Description:</strong> ${esc(detail.description || '—')}</p>
            <div class="btn-row mt-12">
              <button class="btn primary" id="modal-add-cart">Add 1 to Cart</button>
            </div>
          </div>
        </div>
        <hr />
        <h4>Customer Reviews (${reviewList.length})</h4>
        <div class="review-list">
          ${reviewList.length
            ? reviewList.map((r) => `
              <div class="card subcard">
                <div class="flex-between">
                  <strong>${'★'.repeat(Number(r.rating || 5))} (${esc(r.rating)}/5)</strong>
                  <span class="small muted">${esc(r.userName || r.reviewerName || 'Verified Buyer')} • ${fmtDate(r.createdAt)}</span>
                </div>
                <p class="mt-4">${esc(r.comment || r.review || '')}</p>
              </div>
            `).join('')
            : '<p class="muted">No reviews yet.</p>'}
        </div>
        <form id="modal-review-form" class="mt-12">
          <h5>Write a Review</h5>
          <div class="grid-3">
            <label class="field"><span>Rating (1-5)</span><input name="rating" type="number" min="1" max="5" value="5" required /></label>
            <label class="field col-span-2"><span>Comment</span><input name="comment" type="text" placeholder="Share your experience..." required /></label>
          </div>
          <button class="btn secondary small mt-8" type="submit">Submit Review</button>
        </form>
      `, '780px');

      modal.querySelector('#modal-add-cart').addEventListener('click', () => quickAddToCart(productId));
      modal.querySelector('#modal-review-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!state.accessToken) {
          toast('Sign in to post a review.', 'warning');
          return;
        }
        const fd = new FormData(e.target);
        try {
          await api.post(`/products/${productId}/reviews`, {
            rating: Number(fd.get('rating')),
            comment: fd.get('comment'),
          });
          toast('Review posted!', 'success');
          openProductDetail(productId);
        } catch (err) {
          toast(err.message, 'error');
        }
      });
    } catch (err) {
      toast(`Failed to load product detail: ${err.message}`, 'error');
    }
  }

  root.querySelector('#sf-search-btn').addEventListener('click', () => {
    filters.q = root.querySelector('#sf-search').value;
    filters.categoryId = root.querySelector('#sf-category').value;
    filters.brandId = root.querySelector('#sf-brand').value;
    filters.page = 0;
    loadProducts();
  });

  root.querySelector('#sf-search').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      root.querySelector('#sf-search-btn').click();
    }
  });

  root.querySelector('#sf-refresh-btn').addEventListener('click', () => {
    loadMeta();
    loadProducts();
  });

  root.querySelector('#sf-tree-btn').addEventListener('click', () => {
    openModal('Storefront Category Tree', renderJsonBox(categoryTree));
  });

  await loadMeta();
  await loadProducts();
}
