// Enhancements shared by the server-rendered administration pages.
document.addEventListener('DOMContentLoaded', () => {
  const sidebar = document.querySelector('#layout-menu .menu-inner');
  if (!sidebar) return;
  const links = Array.from(sidebar.querySelectorAll('a.menu-link[href]'));
  // Prioritise sales while keeping the administrator's own menu labels and grants.
  const overview = links.find(a => a.pathname === '/dashboard' && !a.hash);
  const orders = links.find(a => a.pathname === '/order/list');
  if (overview && orders) {
    const group = orders.parentElement.previousElementSibling;
    overview.parentElement.after(orders.parentElement);
    if (group?.classList.contains('menu-header') && !group.nextElementSibling?.classList.contains('menu-item')) group.remove();
  }
  const sections = {
    dashboard:'grid', category:'layers', 'product-info':'box', supplier:'truck',
    'goods-receipt':'in', 'goods-issue':'out', 'product-in-stock':'store',
    'stock-alert':'alert', 'stock-check':'check', history:'history',
    user:'people', role:'shield', menu:'sliders', order:'bag',
    voucher:'ticket', 'service-ticket':'shield', profile:'user'
  };
  const paths = {
    "bag": "M4 7h16l1 14H3L4 7zm4 2V6a4 4 0 0 1 8 0v3",
    "box": "m12 2 9 5v10l-9 5-9-5V7zM3 7l9 5 9-5M12 12v10M7.5 4.5l9 5",
    "check": "m4 12 5 5L20 6",
    "shield": "m12 2 8 3v6q0 7-8 11-8-4-8-11V5zM8.5 11.5l2.5 2.5 5-5",
    "truck": "M2 17V5h13v12H8m-4 0H2m13-8h4l3 4v4h-2m-4 0h-1M8 18a2 2 0 1 1-4 0 2 2 0 1 1 4 0M20 18a2 2 0 1 1-4 0 2 2 0 1 1 4 0",
    "user": "M20 21a8 7 0 0 0-16 0M16 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0",
    "grid": "M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z",
    "bolt": "M13 2 4 14h7l-1 8 10-13h-8z",
    "people": "M2 20a7 7 0 0 1 14 0M13 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0m4-3q6 3 0 7m1 3q4 1 4 6",
    "store": "M4 12v9h16v-9M2 8l2-5h16l2 5q0 6-5 3-3 3-5 0-3 3-5 0-5 3-5-3zM9 21v-6h6v6",
    "layers": "m12 3 10 5-10 5L2 8zM2 12l10 5 10-5M2 16l10 5 10-5",
    "in": "M3 13v7h18v-7M12 3v12M7 10l5 5 5-5",
    "out": "M3 13v7h18v-7M12 16V3M7 8l5-5 5 5",
    "alert": "M10.5 4q1.5-2.6 3 0L22 19q1 2-2 2H4q-3 0-2-2zM12 9v5m0 3v.4",
    "history": "M3 11a9 9 0 1 1 2 7M3 5v6h5m4-4v6l3 2",
    "sliders": "M3 7h3m4 0h11M3 17h10m4 0h4M10 7a2 2 0 1 1-4 0 2 2 0 1 1 4 0m7 10a2 2 0 1 1-4 0 2 2 0 1 1 4 0",
    "ticket": "M2 5h20v5a2 2 0 0 0 0 4v5H2v-5a2 2 0 0 0 0-4zM15 6v2m0 3v2m0 3v2"
};
  links.forEach(link => {
    const symbol = link.hash === '#flashSaleControl' ? 'bolt' : sections[link.pathname.split('/')[1]];
    const slot = link.querySelector('.menu-icon');
    if (slot && symbol) {
      const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      svg.setAttribute('viewBox', '0 0 24 24');
      const path = document.createElementNS(svg.namespaceURI, 'path');
      path.setAttribute('d', paths[symbol]);
      svg.append(path);
      slot.replaceChildren(svg);
    }
  });
  function markCurrent() {
    const path = location.pathname;
    const current = links.find(a => a.pathname === path && a.hash === location.hash)
      || links.find(a => a.pathname === path && !a.hash)
      || links.find(a => a.pathname.endsWith('/list') && path.startsWith(a.pathname.slice(0,-4)))
      || (path === '/home' && links.find(a => a.pathname === '/dashboard'));
    links.forEach(a => {
      a.parentElement.classList.toggle('active', a === current);
      if (a === current) a.setAttribute('aria-current','page');
      else a.removeAttribute('aria-current');
    });
    if (current) {
      const row = current.getBoundingClientRect(), frame = sidebar.getBoundingClientRect();
      if (row.bottom > frame.bottom || row.top < frame.top) sidebar.scrollTop += row.top - frame.top - frame.height / 2;
    }
  }
  markCurrent();
  window.addEventListener('hashchange',markCurrent);

  const finder = document.querySelector('.na-finder');
  const input = finder.querySelector('input');
  const results = finder.querySelector('nav');
  const plain = s => s.toLocaleLowerCase('vi').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/đ/g,'d').trim();
  function filter() {
    results.replaceChildren();
    links.forEach(a => {
      if (!plain(a.textContent).includes(plain(input.value))) return;
      const item = document.createElement('a');
      item.href = a.href;
      item.textContent = a.textContent.trim();
      item.addEventListener('click', () => finder.close());
      results.append(item);
    });
    if (!results.childElementCount) results.textContent = 'Không tìm thấy chức năng phù hợp.';
  }
  function openSearch() {
    input.value = '';
    filter();
    finder.showModal();
    input.focus();
  }
  document.querySelector('.na-search').addEventListener('click',openSearch);
  finder.querySelector('button').addEventListener('click',()=>finder.close());
  finder.addEventListener('click',e => { if (e.target === finder) finder.close(); });
  input.addEventListener('input',filter);
  input.addEventListener('keydown', e => {
    if (e.key === 'Enter') results.firstElementChild?.click();
    if (e.key === 'ArrowDown') { e.preventDefault(); results.firstElementChild?.focus(); }
  });
  document.addEventListener('keydown',e => {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k' && !document.querySelector('.modal.show')) {
      e.preventDefault();
      openSearch();
    }
  });

  // Keep results within reach on phones. A filtered search stays expanded.
  document.querySelectorAll('.ui-filter-card').forEach((card,index) => {
    const content = card.querySelector('.card-body');
    if (!content || !content.querySelector('form')) return;
    const toggle = document.createElement('button');
    toggle.type = 'button';
    toggle.className = 'na-filter-toggle';
    toggle.textContent = 'Tìm kiếm và lọc';
    if (!content.id) content.id = 'na-filters-' + index;
    toggle.setAttribute('aria-controls',content.id);
    const filters = new URLSearchParams(location.search);
    const active = Array.from(filters).some(([key,value]) =>
      value.trim() && key !== 'categoryId' && !(['status', 'payment'].includes(key) && value === 'ALL'));
    toggle.setAttribute('aria-expanded',String(active));
    toggle.addEventListener('click', () => {
      toggle.setAttribute('aria-expanded',String(toggle.getAttribute('aria-expanded') !== 'true'));
    });
    card.prepend(toggle);
  });
  // Both catalogues and the order desk remember the last view independently.
  function bindViews(key, controls, primary, table, primaryName) {
    function show(name) {
      const isTable = name === 'table';
      primary.hidden = isTable;
      table.hidden = !isTable;
      controls.forEach(button => {
        const selected = button.dataset.viewMode === (isTable ? 'table' : primaryName);
        button.setAttribute('aria-pressed', String(selected));
        button.classList.toggle('is-active', selected);
      });
    }
    let saved;
    try { saved = localStorage.getItem(key); } catch {}
    show(saved);
    controls.forEach(button => button.addEventListener('click', () => {
      show(button.dataset.viewMode);
      try { localStorage.setItem(key, button.dataset.viewMode); } catch {}
    }));
  }

  const grid = document.getElementById('uiProductGridView');
  const productTable = document.getElementById('uiProductTableView');
  if (grid && productTable) {
    const controls = document.querySelectorAll('.ui-view-switch [data-view-mode]');
    bindViews(grid.dataset.viewKey, controls, grid, productTable, 'grid');
    grid.classList.remove('d-none');
    productTable.classList.remove('d-none');
  }

  const preview = document.getElementById('adminVoucherBannerModal');
  if (preview) {
    document.querySelectorAll('.js-admin-voucher-preview').forEach(button => {
      button.addEventListener('click', () => {
        const {code, name, banner, edit, download} = button.dataset;
        preview.querySelector('#avmCode').textContent = code;
        preview.querySelector('#avmName').textContent = name || '';
        preview.querySelector('#avmImg').src = banner;
        preview.querySelector('#avmEdit').href = edit;
        preview.querySelector('#avmDownload').href = download;
        bootstrap.Modal.getOrCreateInstance(preview).show();
      });
    });
  }

  const panel = document.querySelector('.na-order-views');
  if (!panel) return;
  const board = panel.querySelector('.na-board');
  if (!board.querySelector('.na-order')) return;
  board.querySelectorAll('section').forEach(lane => {
    lane.querySelector('.na-count').textContent = lane.querySelectorAll('.na-order').length;
  });
  bindViews('nova.order.view', panel.querySelectorAll('[data-view-mode]'), board,
    panel.querySelector('.table-responsive'), 'board');
  panel.querySelector('.na-switch').hidden = false;
});
