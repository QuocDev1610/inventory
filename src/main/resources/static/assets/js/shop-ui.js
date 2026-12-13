(function () {
  'use strict';

  var LS_WISHLIST = 'inv_shop_wishlist_v1';
  var LS_COMPARE = 'inv_shop_compare_v1';
  var LS_RECENT = 'inv_shop_recent_v1';

  function formatVnd(amount) {
    var num = Number(amount || 0);
    return Math.round(num).toLocaleString('vi-VN') + ' ₫';
  }

  function escapeHtml(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function readStore(key) {
    try {
      var raw = window.localStorage.getItem(key);
      var parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch (e) {
      return [];
    }
  }

  function writeStore(key, arr) {
    try {
      window.localStorage.setItem(key, JSON.stringify(arr));
    } catch (e) {
      // ignore storage quota errors
    }
  }

  function safeFetchJson(url, options) {
    return fetch(url, options)
      .then(function (r) {
        return r.text().then(function (txt) {
          var parsed = null;
          try { parsed = txt ? JSON.parse(txt) : null; } catch (e) {}
          return { ok: r.ok, status: r.status, body: parsed, aborted: false };
        });
      })
      .catch(function (err) {
        if (err && err.name === 'AbortError') {
          return { ok: false, status: 0, body: null, aborted: true };
        }
        throw err;
      });
  }

  function showShopToast(type, message) {
    var stack = document.getElementById('shopToastStack');
    if (!stack || !message) return;
    while (stack.children.length >= 3) {
      stack.removeChild(stack.firstChild);
    }
    var kind = (type === 'error' || type === 'warning' || type === 'info') ? type : 'success';
    var iconSvg = kind === 'error'
      ? '<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/></svg>'
      : (kind === 'warning'
        ? '<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>'
        : (kind === 'info'
          ? '<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="12" y1="16" x2="12" y2="12"/><line x1="12" y1="8" x2="12.01" y2="8"/></svg>'
          : '<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>'));

    var el = document.createElement('div');
    el.className = 'shop-toast is-' + kind;
    el.setAttribute('role', kind === 'error' ? 'alert' : 'status');

    var iconWrap = document.createElement('span');
    iconWrap.className = 'shop-toast-icon';
    iconWrap.setAttribute('aria-hidden', 'true');
    iconWrap.innerHTML = iconSvg;

    var msgSpan = document.createElement('span');
    msgSpan.className = 'shop-toast-msg';
    msgSpan.textContent = String(message);

    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'shop-toast-close';
    closeBtn.setAttribute('aria-label', 'Đóng thông báo');
    closeBtn.textContent = '×';

    var progress = document.createElement('span');
    progress.className = 'shop-toast-progress';
    progress.setAttribute('aria-hidden', 'true');

    el.appendChild(iconWrap);
    el.appendChild(msgSpan);
    el.appendChild(closeBtn);
    el.appendChild(progress);
    stack.appendChild(el);

    var duration = kind === 'error' ? 4200 : 3400;
    var remaining = duration;
    var startedAt = Date.now();
    var hideTimer = null;
    var dismissed = false;

    function dismissToast() {
      if (dismissed) return;
      dismissed = true;
      window.clearTimeout(hideTimer);
      el.classList.add('is-leaving');
      window.setTimeout(function () {
        if (el.parentNode) el.parentNode.removeChild(el);
      }, 220);
    }

    function startTimer() {
      startedAt = Date.now();
      hideTimer = window.setTimeout(dismissToast, remaining);
    }

    el.style.setProperty('--toast-duration', duration + 'ms');
    closeBtn.addEventListener('click', dismissToast);
    el.addEventListener('mouseenter', function () {
      window.clearTimeout(hideTimer);
      remaining = Math.max(400, remaining - (Date.now() - startedAt));
      el.classList.add('is-paused');
    });
    el.addEventListener('mouseleave', function () {
      el.classList.remove('is-paused');
      startTimer();
    });
    startTimer();
  }

  function animatePop(el) {
    if (!el) return;
    el.classList.remove('shop-badge-pop');
    void el.offsetWidth;
    el.classList.add('shop-badge-pop');
  }

  function updateCartBadge(totalQty, animate) {
    var badge = document.getElementById('shopCartBadge');
    if (badge) {
      badge.textContent = String(Math.max(0, Number(totalQty || 0)));
      if (animate) animatePop(badge);
    }
  }

  function extractProductFromCard(el) {
    var host = el ? el.closest('[data-product-json-id]') : null;
    if (!host) return null;
    var rawImages = host.getAttribute('data-product-images') || '';
    var images = rawImages ? rawImages.split('|').map(function (s) { return s.trim(); }).filter(Boolean) : [];
    var mainImg = host.getAttribute('data-product-img') || '';
    if (mainImg && images.indexOf(mainImg) === -1) images.unshift(mainImg);
    return {
      id: Number(host.getAttribute('data-product-json-id') || 0),
      code: host.getAttribute('data-product-code') || '',
      name: host.getAttribute('data-product-name') || '',
      categoryName: host.getAttribute('data-product-cat') || '',
      imgUrl: mainImg,
      images: images,
      sellPrice: Number(host.getAttribute('data-product-price') || 0),
      flashPrice: Number(host.getAttribute('data-product-flash-price') || 0),
      flashPct: Number(host.getAttribute('data-product-flash-pct') || 0),
      availableQty: Number(host.getAttribute('data-product-stock') || 0),
      inStock: host.getAttribute('data-product-instock') === 'true',
      stockStatusCode: host.getAttribute('data-product-status-code') || 'IN_STOCK',
      stockStatusLabel: host.getAttribute('data-product-status-label') || 'Còn hàng',
      likeNew: host.getAttribute('data-product-likenew') === 'true',
      warrantyMonths: Number(host.getAttribute('data-product-warranty') || 12),
      avgRating: Number(host.getAttribute('data-product-rating') || 0),
      reviewCount: Number(host.getAttribute('data-product-reviews') || 0),
      description: host.getAttribute('data-product-desc') || ''
    };
  }

  // =========================================================================
  // 1. Scroll Elevation, Staggered Reveal & Back-to-Top
  // =========================================================================
  function initMotionPolish() {
    var header = document.querySelector('.shop-header');
    var backTop = document.getElementById('shopBackTop');

    function onScroll() {
      var y = window.scrollY || window.pageYOffset || 0;
      if (header) header.classList.toggle('is-scrolled', y > 10);
      if (backTop) backTop.classList.toggle('is-visible', y > 360);
    }
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();

    if (backTop) {
      backTop.addEventListener('click', function () {
        window.scrollTo({ top: 0, behavior: 'smooth' });
      });
    }

    var reveals = document.querySelectorAll('.shop-reveal');
    if (!reveals.length) return;
    if ('IntersectionObserver' in window) {
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            io.unobserve(entry.target);
          }
        });
      }, { threshold: 0.06, rootMargin: '0px 0px -24px 0px' });

      reveals.forEach(function (el, idx) {
        el.style.transitionDelay = Math.min(idx % 4, 3) * 55 + 'ms';
        io.observe(el);
      });
    } else {
      reveals.forEach(function (el) { el.classList.add('is-visible'); });
    }
  }

  // =========================================================================
  // 2. Slide-Over Drawers (Mini-Cart & Wishlist)
  // =========================================================================
  var drawerBackdrop = null;
  var miniCartDrawer = null;
  var wishlistDrawer = null;

  function syncBodyScrollLock() {
    var hasOpenOverlay = Boolean(
      document.querySelector('.shop-drawer.is-open, .shop-modal-backdrop.is-open, #shopLightbox.is-open')
    );
    document.body.classList.toggle('shop-scroll-locked', hasOpenOverlay);
  }

  function closeAllDrawers() {
    if (drawerBackdrop) drawerBackdrop.classList.remove('is-open');
    if (miniCartDrawer) miniCartDrawer.classList.remove('is-open');
    if (wishlistDrawer) wishlistDrawer.classList.remove('is-open');
    syncBodyScrollLock();
  }

  function openSlideDrawer(drawerEl) {
    closeAllDrawers();
    if (drawerBackdrop) drawerBackdrop.classList.add('is-open');
    if (drawerEl) drawerEl.classList.add('is-open');
    syncBodyScrollLock();
  }

  function renderMiniCartPayload(data) {
    var bodyEl = document.getElementById('miniCartBody');
    var subtotalEl = document.getElementById('miniCartSubtotal');
    var countEl = document.getElementById('miniCartCount');
    var footEl = document.getElementById('miniCartFooter');
    if (!bodyEl) return;

    var items = (data && Array.isArray(data.items)) ? data.items : [];
    var subtotal = Number((data && data.subtotal) || 0);
    var totalQty = Number((data && data.totalQty) || 0);
    var flashSavings = Number((data && data.flashSavings) || 0);

    updateCartBadge(totalQty, false);
    if (countEl) countEl.textContent = String(totalQty);
    if (subtotalEl) subtotalEl.textContent = formatVnd(subtotal);
    var savRow = document.getElementById('miniCartSavingsRow');
    var savVal = document.getElementById('miniCartSavingsVal');
    if (savRow && savVal) {
      savRow.classList.toggle('d-none', flashSavings <= 0);
      if (flashSavings > 0) savVal.textContent = '-' + formatVnd(flashSavings);
    }
    if (footEl) footEl.classList.toggle('d-none', items.length === 0);
    var mcClearBtn = document.getElementById('miniCartClearBtn');
    if (mcClearBtn) mcClearBtn.classList.toggle('d-none', items.length === 0);

    if (!items.length) {
      bodyEl.innerHTML =
        '<div class="shop-empty-state is-compact my-3">' +
          '<div class="shop-empty-icon" aria-hidden="true">' +
            '<svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12"/></svg>' +
          '</div>' +
          '<div class="mb-1 text-dark fw-bold">Giỏ hàng của bạn đang trống</div>' +
          '<p class="small text-muted mb-3">Hãy chọn sản phẩm Apple VN/A chính hãng để nhận ưu đãi Voucher hấp dẫn.</p>' +
          '<a href="/shop" class="btn btn-primary btn-sm rounded-pill px-4 fw-semibold">Khám phá ngay</a>' +
        '</div>';
      return;
    }

    // Dynamic Voucher unlock progress bar
    var target5m = 5000000;
    var target10m = 10000000;
    var promoHtml = '';
    if (subtotal < target5m) {
      var diff5 = target5m - subtotal;
      var pct5 = Math.min(100, Math.round((subtotal / target5m) * 100));
      promoHtml =
        '<div class="shop-minicart-promo">' +
          '<div>Thêm <strong class="text-primary shop-num">' + formatVnd(diff5) + '</strong> để mở khóa mã <strong class="shop-mono">APPLE10</strong> (giảm 10%)</div>' +
          '<div class="shop-minicart-bar"><div class="shop-minicart-bar-fill" style="width:' + pct5 + '%"></div></div>' +
        '</div>';
    } else if (subtotal < target10m) {
      var diff10 = target10m - subtotal;
      var pct10 = Math.min(100, Math.round((subtotal / target10m) * 100));
      promoHtml =
        '<div class="shop-minicart-promo">' +
          '<div>&#10003; Đã mở khóa <strong class="shop-mono text-success">APPLE10</strong>! Thêm <strong class="text-primary shop-num">' + formatVnd(diff10) + '</strong> để dùng <strong class="shop-mono">WELCOME500K</strong></div>' +
          '<div class="shop-minicart-bar"><div class="shop-minicart-bar-fill" style="width:' + pct10 + '%"></div></div>' +
        '</div>';
    } else {
      promoHtml =
        '<div class="shop-minicart-promo">' +
          '<div class="text-success fw-semibold">&#10003; Đơn hàng đã đủ điều kiện áp tất cả mã Voucher ưu đãi!</div>' +
          '<div class="shop-minicart-bar"><div class="shop-minicart-bar-fill" style="width:100%"></div></div>' +
        '</div>';
    }

    var rowsHtml = items.map(function (it) {
      var imgTag = it.imgUrl
        ? '<img src="' + escapeHtml(it.imgUrl) + '" alt="' + escapeHtml(it.productName) + '" class="shop-minicart-thumb" />'
        : '<div class="shop-minicart-thumb d-flex align-items-center justify-content-center small text-muted">SP</div>';
      var variantBadge = it.variantLabel
        ? '<div class="mt-1 mb-1"><span class="shop-variant-pill">' + escapeHtml(it.variantLabel) + '</span></div>'
        : '';
      var holdBadge = (it.flashHoldActive && Number(it.flashHoldExpiresAt || 0) > Date.now())
        ? '<div class="mt-1 mb-1"><span class="shop-flash-hold-pill js-flash-hold-countdown shop-num" data-expires-at="' + Number(it.flashHoldExpiresAt) + '">&#9203; Giữ suất Flash Sale: 15:00</span></div>'
        : '';
      return (
        '<div class="shop-minicart-item">' +
          imgTag +
          '<div class="flex-grow-1 min-w-0">' +
            '<a href="/shop/product/' + Number(it.productId) + '" class="fw-semibold small text-dark text-decoration-none d-block text-truncate">' + escapeHtml(it.productName) + '</a>' +
            variantBadge +
            holdBadge +
            '<div class="small text-primary fw-bold shop-num mb-1">' + formatVnd(it.lineTotal) + '</div>' +
            '<div class="d-flex align-items-center justify-content-between gap-2">' +
              '<div class="shop-stepper">' +
                '<button type="button" class="shop-stepper-btn js-mc-step" data-pid="' + Number(it.productId) + '" data-next="' + (Number(it.qty) - 1) + '">&minus;</button>' +
                '<input type="number" value="' + Number(it.qty) + '" readonly class="shop-num" />' +
                '<button type="button" class="shop-stepper-btn js-mc-step" data-pid="' + Number(it.productId) + '" data-next="' + (Number(it.qty) + 1) + '" ' + (Number(it.qty) >= Number(it.availableStock || 99) ? 'disabled' : '') + '>+</button>' +
              '</div>' +
              '<button type="button" class="btn btn-sm btn-link text-danger text-decoration-none p-0 small js-mc-remove" data-pid="' + Number(it.productId) + '">Xóa</button>' +
            '</div>' +
          '</div>' +
        '</div>'
      );
    }).join('');

    var hasFlashHold = items.some(function (it) {
      return it.flashHoldActive && Number(it.flashHoldExpiresAt || 0) > Date.now();
    });
    var holdAlertHtml = hasFlashHold
      ? '<div class="shop-minicart-flash-note mb-2"><strong>&#9889; Đang giữ suất Flash Sale (tối đa 15 phút):</strong> Chốt đơn trước khi đồng hồ về 00:00 để giữ giá ưu đãi.</div>'
      : '';

    bodyEl.innerHTML = holdAlertHtml + promoHtml + rowsHtml;
    refreshFlashHoldCountdowns();
  }

  function renderMiniCartSkeleton() {
    var row =
      '<div class="shop-minicart-item">' +
        '<div class="shop-skeleton" style="width:62px;height:62px;border-radius:12px;flex-shrink:0;"></div>' +
        '<div class="flex-grow-1">' +
          '<div class="shop-skeleton mb-2" style="height:13px;width:82%;"></div>' +
          '<div class="shop-skeleton mb-2" style="height:12px;width:48%;"></div>' +
          '<div class="shop-skeleton" style="height:24px;width:105px;border-radius:999px;"></div>' +
        '</div>' +
      '</div>';
    return '<div class="shop-skeleton mb-3" style="height:52px;border-radius:12px;"></div>' + row + row;
  }

  function fetchAndRenderMiniCart() {
    var bodyEl = document.getElementById('miniCartBody');
    if (bodyEl) {
      bodyEl.innerHTML = renderMiniCartSkeleton();
    }
    return safeFetchJson('/api/shop/cart/summary', { headers: { 'Accept': 'application/json' } })
      .then(function (res) {
        if (res.ok && res.body && res.body.success && res.body.data) {
          renderMiniCartPayload(res.body.data);
        } else if (bodyEl) {
          bodyEl.innerHTML =
            '<div class="shop-empty-state is-compact my-3">' +
              '<div class="fw-semibold text-dark mb-1">Không thể tải giỏ hàng</div>' +
              '<p class="small text-muted mb-3">Phiên kết nối đang bận hoặc tạm gián đoạn.</p>' +
              '<button type="button" class="btn btn-outline-primary btn-sm rounded-pill px-3 js-mc-retry">Thử lại</button>' +
            '</div>';
        }
      })
      .catch(function () {
        if (bodyEl) {
          bodyEl.innerHTML =
            '<div class="shop-empty-state is-compact my-3">' +
              '<div class="fw-semibold text-dark mb-1">Mất kết nối máy chủ</div>' +
              '<p class="small text-muted mb-3">Vui lòng kiểm tra kết nối mạng và thử tải lại giỏ hàng.</p>' +
              '<button type="button" class="btn btn-outline-primary btn-sm rounded-pill px-3 js-mc-retry">Thử lại</button>' +
            '</div>';
        }
      });
  }

  function initDrawers() {
    drawerBackdrop = document.getElementById('shopDrawerBackdrop');
    miniCartDrawer = document.getElementById('shopMiniCartDrawer');
    wishlistDrawer = document.getElementById('shopWishlistDrawer');
    var miniCartBusy = false;

    if (drawerBackdrop) {
      drawerBackdrop.addEventListener('click', closeAllDrawers);
    }
    document.querySelectorAll('.js-close-drawer').forEach(function (btn) {
      btn.addEventListener('click', closeAllDrawers);
    });
    document.addEventListener('keydown', function (e) {
      if (e.key === 'Escape') {
        closeAllDrawers();
        closeShopModal('shopQuickViewModal');
        closeShopModal('shopCompareModal');
        closeShopModal('shopVoucherPreviewModal');
        closeShopModal('shopFinderModal');
        closeShopModal('shopStockNotifyModal');
        closeShopModal('shopWarrantyScannerModal');
        var aiDrawer = document.getElementById('shopAiDrawer');
        if (aiDrawer) aiDrawer.classList.remove('is-open');
        var notifDd = document.getElementById('shopNotifDropdown');
        var notifTr = document.getElementById('shopNotifTrigger');
        if (notifDd) notifDd.classList.remove('is-open');
        if (notifTr) notifTr.setAttribute('aria-expanded', 'false');
        closeLightbox();
        syncBodyScrollLock();
      }
    });

    // Header cart trigger opens Mini-Cart Drawer (except when already on /cart)
    var cartTrigger = document.getElementById('shopCartTrigger');
    if (cartTrigger && miniCartDrawer) {
      cartTrigger.addEventListener('click', function (e) {
        if (window.location.pathname && window.location.pathname.indexOf('/cart') === 0) {
          return; // allow normal navigation on /cart page
        }
        e.preventDefault();
        openSlideDrawer(miniCartDrawer);
        fetchAndRenderMiniCart();
      });
    }

    // Mini-cart inline qty update, remove & retry with double-click lock
    if (miniCartDrawer) {
      miniCartDrawer.addEventListener('click', function (e) {
        if (e.target.closest('.js-mc-retry')) {
          fetchAndRenderMiniCart();
          return;
        }
        var stepBtn = e.target.closest('.js-mc-step');
        if (stepBtn) {
          if (miniCartBusy) return;
          var pid = Number(stepBtn.getAttribute('data-pid') || 0);
          var nextQty = Number(stepBtn.getAttribute('data-next') || 0);
          var endpoint = nextQty <= 0 ? '/api/shop/cart/remove' : '/api/shop/cart/update';
          var payload = nextQty <= 0 ? { productId: pid } : { productId: pid, qty: nextQty };
          var bodyEl = document.getElementById('miniCartBody');
          miniCartBusy = true;
          if (bodyEl) bodyEl.classList.add('is-updating');
          safeFetchJson(endpoint, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify(payload)
          })
            .then(function (res) {
              if (res.ok && res.body && res.body.success && res.body.data) {
                renderMiniCartPayload(res.body.data);
              } else {
                showShopToast('error', (res.body && res.body.message) || 'Không thể cập nhật giỏ hàng.');
              }
            })
            .catch(function () {
              showShopToast('error', 'Lỗi kết nối khi cập nhật số lượng giỏ hàng.');
            })
            .finally(function () {
              miniCartBusy = false;
              if (bodyEl) bodyEl.classList.remove('is-updating');
            });
          return;
        }

        var remBtn = e.target.closest('.js-mc-remove');
        if (remBtn) {
          if (miniCartBusy) return;
          var rpid = Number(remBtn.getAttribute('data-pid') || 0);
          var bodyEl2 = document.getElementById('miniCartBody');
          miniCartBusy = true;
          if (bodyEl2) bodyEl2.classList.add('is-updating');
          safeFetchJson('/api/shop/cart/remove', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify({ productId: rpid })
          })
            .then(function (res) {
              if (res.ok && res.body && res.body.success && res.body.data) {
                renderMiniCartPayload(res.body.data);
                showShopToast('success', 'Đã xóa sản phẩm khỏi giỏ.');
              } else {
                showShopToast('error', (res.body && res.body.message) || 'Không thể xóa sản phẩm khỏi giỏ.');
              }
            })
            .catch(function () {
              showShopToast('error', 'Lỗi kết nối khi xóa sản phẩm khỏi giỏ.');
            })
            .finally(function () {
              miniCartBusy = false;
              if (bodyEl2) bodyEl2.classList.remove('is-updating');
            });
        }
      });
    }

    // Header Wishlist trigger
    var wishTrigger = document.getElementById('shopWishlistTrigger');
    if (wishTrigger && wishlistDrawer) {
      wishTrigger.addEventListener('click', function () {
        renderWishlistDrawer(true);
        openSlideDrawer(wishlistDrawer);
      });
    }

    var mcClear = document.getElementById('miniCartClearBtn');
    if (mcClear) {
      var mcClearArmTimer = null;
      var mcClearOrigText = mcClear.textContent.trim() || 'Xóa hết';

      function disarmClearBtn() {
        window.clearTimeout(mcClearArmTimer);
        mcClearArmTimer = null;
        mcClear.removeAttribute('data-confirm-armed');
        mcClear.classList.remove('is-confirm-armed');
        mcClear.textContent = mcClearOrigText;
      }

      mcClear.addEventListener('click', function () {
        if (miniCartBusy) return;
        if (mcClear.getAttribute('data-confirm-armed') !== '1') {
          mcClear.setAttribute('data-confirm-armed', '1');
          mcClear.classList.add('is-confirm-armed');
          mcClear.textContent = 'Xác nhận xóa?';
          window.clearTimeout(mcClearArmTimer);
          mcClearArmTimer = window.setTimeout(disarmClearBtn, 3500);
          return;
        }
        disarmClearBtn();
        var bodyEl3 = document.getElementById('miniCartBody');
        miniCartBusy = true;
        mcClear.disabled = true;
        if (bodyEl3) bodyEl3.classList.add('is-updating');
        safeFetchJson('/api/shop/cart/clear', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' }
        })
          .then(function (res) {
            if (res.ok && res.body && res.body.success && res.body.data) {
              renderMiniCartPayload(res.body.data);
              showShopToast('success', 'Đã xóa toàn bộ giỏ hàng và hoàn lại suất Flash Sale.');
            } else {
              showShopToast('error', (res.body && res.body.message) || 'Không thể xóa giỏ hàng lúc này.');
            }
          })
          .catch(function () {
            showShopToast('error', 'Lỗi kết nối khi xóa giỏ hàng.');
          })
          .finally(function () {
            miniCartBusy = false;
            mcClear.disabled = false;
            if (bodyEl3) bodyEl3.classList.remove('is-updating');
          });
      });
    }

    var wlClear = document.getElementById('wishlistClearBtn');
    if (wlClear) {
      wlClear.addEventListener('click', function () {
        writeStore(LS_WISHLIST, []);
        syncWishlistUI();
        renderWishlistDrawer();
        showShopToast('success', 'Đã xóa toàn bộ danh sách yêu thích.');
      });
    }
  }

  // =========================================================================
  // 3. Quick Add to Cart (AJAX + Badge Pop + Optional Mini-Cart Refresh)
  // =========================================================================
  function performAddToCart(productId, qty, btnEl) {
    if (!productId) return;
    var oldHtml = btnEl ? btnEl.innerHTML : '';
    if (btnEl) {
      btnEl.disabled = true;
      btnEl.innerHTML = '<span class="shop-btn-spinner" aria-hidden="true"></span><span>Đang thêm...</span>';
    }

    var selectedStorage = btnEl ? (btnEl.getAttribute('data-selected-storage') || '') : '';
    var selectedColor = btnEl ? (btnEl.getAttribute('data-selected-color') || '') : '';
    if (!selectedStorage && btnEl) {
      var card = btnEl.closest('.shop-card');
      if (card) {
        var activeSwatch = card.querySelector('.js-card-color-swatch.is-active');
        if (activeSwatch && !selectedColor) {
          selectedColor = activeSwatch.getAttribute('data-color-name') || '';
        }
      }
    }

    var addedSuccess = false;
    safeFetchJson('/api/shop/cart/add', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
      body: JSON.stringify({
        productId: productId,
        qty: Math.max(1, qty || 1),
        selectedStorage: selectedStorage,
        selectedColor: selectedColor
      })
    })
      .then(function (res) {
        if (res.ok && res.body && res.body.success) {
          addedSuccess = true;
          if (res.body.data) {
            updateCartBadge(res.body.data.totalQty, true);
            if (miniCartDrawer && miniCartDrawer.classList.contains('is-open')) {
              renderMiniCartPayload(res.body.data);
            }
          }
          showShopToast('success', res.body.message || 'Đã thêm vào giỏ hàng!');
        } else {
          showShopToast('error', (res.body && res.body.message) || 'Không thể thêm vào giỏ hàng.');
        }
      })
      .catch(function () {
        showShopToast('error', 'Không thể kết nối máy chủ.');
      })
      .finally(function () {
        if (!btnEl) return;
        if (addedSuccess) {
          btnEl.classList.add('is-added-ok');
          btnEl.innerHTML = '&#10003; Đã thêm';
          window.setTimeout(function () {
            btnEl.classList.remove('is-added-ok');
            btnEl.disabled = false;
            btnEl.innerHTML = oldHtml;
          }, 1050);
        } else {
          btnEl.disabled = false;
          btnEl.innerHTML = oldHtml;
        }
      });
  }

  function initQuickAddToCart() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-add-cart');
      if (!btn || btn.disabled) return;
      e.preventDefault();

      var productId = Number(btn.getAttribute('data-product-id') || 0);
      var qtyInputSel = btn.getAttribute('data-qty-input');
      var qty = 1;
      if (qtyInputSel) {
        var qtyInput = document.querySelector(qtyInputSel);
        if (qtyInput) qty = Math.max(1, parseInt(qtyInput.value, 10) || 1);
      }
      performAddToCart(productId, qty, btn);
    });
  }

  // =========================================================================
  // 4. Live Instant Search Autocomplete (/api/shop/search)
  // =========================================================================
  function initLiveSearch() {
    var input = document.getElementById('shopLiveSearchInput');
    var dropdown = document.getElementById('shopSearchDropdown');
    if (!input || !dropdown) return;

    var timer = null;
    var LS_SEARCH_Q = 'inv_shop_recent_q_v1';
    var popularTags = ['iPhone 16 Pro Max', 'MacBook Air M3', 'iPad Pro M4', 'Sạc 20W'];

    function hideDropdown() {
      dropdown.classList.remove('is-open');
    }

    function saveRecentQuery(q) {
      var clean = (q || '').trim();
      if (clean.length < 2) return;
      var list = readStore(LS_SEARCH_Q).filter(function (x) { return String(x).toLowerCase() !== clean.toLowerCase(); });
      list.unshift(clean);
      if (list.length > 5) list = list.slice(0, 5);
      writeStore(LS_SEARCH_Q, list);
    }

    var clearBtn = document.getElementById('shopSearchClearBtn');
    function syncClearBtn() {
      if (clearBtn) clearBtn.classList.toggle('d-none', !input.value.trim());
    }
    syncClearBtn();
    if (clearBtn) {
      clearBtn.addEventListener('click', function () {
        input.value = '';
        syncClearBtn();
        renderQuickSuggestions();
        input.focus();
      });
    }

    function renderQuickSuggestions() {
      var recent = readStore(LS_SEARCH_Q).slice(0, 4);
      var recentHtml = recent.length
        ? '<div class="d-flex align-items-center justify-content-between px-3 pt-2 pb-1">' +
            '<span class="small fw-semibold text-muted">Tìm kiếm gần đây</span>' +
            '<button type="button" class="btn btn-link btn-sm p-0 text-muted text-decoration-none small js-clear-recent-search">Xóa lịch sử</button>' +
          '</div>' +
          '<div class="d-flex flex-wrap gap-1 px-3 pb-2">' +
            recent.map(function (q) {
              return '<a href="/shop?keyword=' + encodeURIComponent(q) + '" class="shop-sample-chip text-decoration-none">' + escapeHtml(q) + '</a>';
            }).join('') +
          '</div>'
        : '';
      var popHtml =
        '<div class="px-3 pt-2 pb-1 small fw-semibold text-muted border-top">Xu hướng nổi bật</div>' +
        '<div class="d-flex flex-wrap gap-1 px-3 pb-3">' +
          popularTags.map(function (t) {
            return '<a href="/shop?keyword=' + encodeURIComponent(t) + '" class="shop-sample-chip text-decoration-none">' + escapeHtml(t) + '</a>';
          }).join('') +
        '</div>';
      dropdown.innerHTML = recentHtml + popHtml;
      dropdown.classList.add('is-open');
    }

    dropdown.addEventListener('click', function (e) {
      if (e.target.closest('.js-clear-recent-search')) {
        e.preventDefault();
        writeStore(LS_SEARCH_Q, []);
        renderQuickSuggestions();
      }
    });

    input.addEventListener('input', syncClearBtn);

    if (input.form) {
      input.form.addEventListener('submit', function () {
        saveRecentQuery(input.value);
      });
    }

    input.addEventListener('focus', function () {
      if (input.value.trim().length < 2) {
        renderQuickSuggestions();
      }
    });

    var activeResultIdx = -1;
    function syncActiveSearchItem() {
      var links = dropdown.querySelectorAll('.shop-search-item');
      links.forEach(function (el, idx) {
        var on = idx === activeResultIdx;
        el.classList.toggle('is-kbd-active', on);
        if (on && el.scrollIntoView) el.scrollIntoView({ block: 'nearest' });
      });
    }

    input.addEventListener('keydown', function (e) {
      if (e.key === 'Escape') {
        hideDropdown();
        input.blur();
        return;
      }
      if (!dropdown.classList.contains('is-open')) return;
      var links = dropdown.querySelectorAll('.shop-search-item');
      if (!links.length) return;
      if (e.key === 'ArrowDown') {
        e.preventDefault();
        activeResultIdx = (activeResultIdx + 1) % links.length;
        syncActiveSearchItem();
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        activeResultIdx = (activeResultIdx - 1 + links.length) % links.length;
        syncActiveSearchItem();
      } else if (e.key === 'Enter' && activeResultIdx >= 0 && links[activeResultIdx]) {
        e.preventDefault();
        saveRecentQuery(input.value);
        window.location.href = links[activeResultIdx].getAttribute('href');
      }
    });

    document.addEventListener('keydown', function (e) {
      var isCmdK = (e.ctrlKey || e.metaKey) && !e.altKey && (e.key === 'k' || e.key === 'K');
      if (isCmdK) {
        e.preventDefault();
        input.focus();
        input.select();
        return;
      }
      if (e.key !== '/' || e.ctrlKey || e.metaKey || e.altKey) return;
      var tag = (e.target && e.target.tagName) ? e.target.tagName.toUpperCase() : '';
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || (e.target && e.target.isContentEditable)) return;
      e.preventDefault();
      input.focus();
      input.select();
    });

    function renderResults(q, items) {
      if (!items || !items.length) {
        dropdown.innerHTML =
          '<div class="p-3 text-center small text-muted">Không tìm thấy sản phẩm cho "<strong>' + escapeHtml(q) + '</strong>"</div>';
        dropdown.classList.add('is-open');
        return;
      }

      var rows = items.map(function (p) {
        var imgTag = p.imgUrl
          ? '<img src="' + escapeHtml(p.imgUrl) + '" alt="' + escapeHtml(p.name) + '" class="shop-search-thumb" />'
          : '<div class="shop-search-thumb d-flex align-items-center justify-content-center small text-muted">SP</div>';
        var stockCls = p.stockStatusCode === 'OUT_OF_STOCK' ? 'text-danger' : (p.stockStatusCode === 'LOW_STOCK' ? 'text-warning' : 'text-success');
        var priceBlock = p.hasFlashDiscount
          ? '<span class="fw-bold text-danger small shop-num">' + formatVnd(p.flashSaleDisplayPrice) + '</span>' +
            ' <span class="shop-card-flash-tag shop-num" style="font-size:0.62rem;padding:0.05rem 0.34rem;">⚡ -' + Number(p.flashDiscountPercent || 0) + '%</span>'
          : '<span class="fw-bold text-primary small shop-num">' + formatVnd(p.sellPrice) + '</span>';
        var likeNewPill = p.likeNew
          ? ' <span class="shop-card-likenew-chip ms-1" style="font-size:0.62rem;padding:0.06rem 0.36rem;">&#9851; Like New 99%</span>'
          : ' <span class="shop-card-new-chip ms-1" style="font-size:0.62rem;padding:0.06rem 0.36rem;">&#10003; Mới 100%</span>';
        return (
          '<a href="/shop/product/' + Number(p.id) + '" class="shop-search-item">' +
            imgTag +
            '<div class="flex-grow-1 min-w-0">' +
              '<div class="fw-semibold small text-truncate">' + escapeHtml(p.name) + likeNewPill + '</div>' +
              '<div class="d-flex align-items-center justify-content-between gap-2 mt-1">' +
                '<div class="d-flex align-items-center gap-1">' + priceBlock + '</div>' +
                '<span class="small ' + stockCls + '" style="font-size:0.72rem">' + escapeHtml(p.stockStatusLabel) + '</span>' +
              '</div>' +
            '</div>' +
          '</a>'
        );
      }).join('');

      activeResultIdx = -1;
      dropdown.innerHTML =
        rows +
        '<a href="/shop?keyword=' + encodeURIComponent(q) + '" class="d-block text-center py-2 small fw-semibold text-primary text-decoration-none bg-light">Xem tất cả kết quả cho "' + escapeHtml(q) + '" &rarr;</a>';
      dropdown.classList.add('is-open');
    }

    var searchAbort = null;
    var searchReqSeq = 0;

    function renderSearchSkeleton() {
      var item =
        '<div class="d-flex align-items-center gap-2 px-3 py-2 border-bottom">' +
          '<div class="shop-skeleton" style="width:40px;height:40px;border-radius:10px;flex-shrink:0;"></div>' +
          '<div class="flex-grow-1">' +
            '<div class="shop-skeleton mb-1" style="height:12px;width:72%;"></div>' +
            '<div class="shop-skeleton" style="height:10px;width:44%;"></div>' +
          '</div>' +
        '</div>';
      dropdown.innerHTML = item + item + item;
      dropdown.classList.add('is-open');
    }

    input.addEventListener('input', function () {
      var q = input.value.trim();
      window.clearTimeout(timer);
      if (searchAbort) {
        try { searchAbort.abort(); } catch (e) {}
        searchAbort = null;
      }
      if (q.length < 2) {
        hideDropdown();
        return;
      }
      timer = window.setTimeout(function () {
        var reqId = ++searchReqSeq;
        if (typeof AbortController === 'function') {
          searchAbort = new AbortController();
        }
        renderSearchSkeleton();
        var opts = { headers: { 'Accept': 'application/json' } };
        if (searchAbort) opts.signal = searchAbort.signal;
        safeFetchJson('/api/shop/search?q=' + encodeURIComponent(q), opts)
          .then(function (res) {
            if (res.aborted || reqId !== searchReqSeq) return;
            if (res.ok && res.body && res.body.success) {
              renderResults(q, res.body.data || []);
            } else {
              hideDropdown();
            }
          })
          .catch(function () {
            if (reqId === searchReqSeq) hideDropdown();
          });
      }, 220);
    });

    document.addEventListener('click', function (e) {
      if (!e.target.closest('.shop-search-wrap')) {
        hideDropdown();
      }
    });
  }

  // =========================================================================
  // 5. Quick-View Modal & 0% Installment Calculator
  // =========================================================================
  function openShopModal(id) {
    var el = document.getElementById(id);
    if (el) el.classList.add('is-open');
    syncBodyScrollLock();
  }

  function closeShopModal(id) {
    var el = document.getElementById(id);
    if (el) el.classList.remove('is-open');
    syncBodyScrollLock();
  }

  function renderInstallmentBox(price, termMonths) {
    var p = Math.max(0, Number(price || 0));
    if (p < 3000000) {
      return '<div class="small text-muted mt-2">Hỗ trợ thanh toán COD / VietQR 24/7 &middot; Trả góp 0% áp dụng từ 3.000.000 ₫.</div>';
    }
    var m = Math.max(3, Number(termMonths || 6));
    var monthly = p / m;
    return (
      '<div class="shop-installment-box mt-3" data-inst-price="' + p + '">' +
        '<div class="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-2">' +
          '<span class="small fw-bold text-dark">Trả góp 0% lãi suất (Thẻ tín dụng)</span>' +
          '<div class="shop-term-pills">' +
            '<button type="button" class="shop-term-pill js-inst-term ' + (m === 3 ? 'is-active' : '') + '" data-months="3">3 tháng</button>' +
            '<button type="button" class="shop-term-pill js-inst-term ' + (m === 6 ? 'is-active' : '') + '" data-months="6">6 tháng</button>' +
            '<button type="button" class="shop-term-pill js-inst-term ' + (m === 12 ? 'is-active' : '') + '" data-months="12">12 tháng</button>' +
          '</div>' +
        '</div>' +
        '<div class="d-flex align-items-baseline justify-content-between">' +
          '<span class="small text-muted">Ước tính mỗi tháng:</span>' +
          '<span class="fw-bold text-primary fs-6 shop-num js-inst-monthly">' + formatVnd(monthly) + ' / tháng</span>' +
        '</div>' +
      '</div>'
    );
  }

  function initInstallmentCalculator() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-inst-term');
      if (!btn) return;
      var box = btn.closest('.shop-installment-box');
      if (!box) return;
      var price = Number(box.getAttribute('data-inst-price') || 0);
      var months = Number(btn.getAttribute('data-months') || 6);
      box.querySelectorAll('.js-inst-term').forEach(function (b) {
        b.classList.toggle('is-active', b === btn);
      });
      var monthlyEl = box.querySelector('.js-inst-monthly');
      if (monthlyEl) {
        monthlyEl.textContent = formatVnd(price / Math.max(1, months)) + ' / tháng';
      }
    });
  }

  function renderQuickViewBody(p) {
    var body = document.getElementById('shopQuickViewBody');
    if (!body || !p) return;
    recordRecentlyViewed(p);

    var imgs = (Array.isArray(p.images) && p.images.length) ? p.images : (p.imgUrl ? [p.imgUrl] : []);
    var firstImg = imgs[0] || '';

    var showStockBadge = (typeof p.showCardStockBadge === 'boolean') ? p.showCardStockBadge : (Number(p.availableQty || 0) < 10);
    var isLow = (typeof p.isLowStock === 'boolean') ? p.isLowStock : (Number(p.availableQty || 0) > 0 && Number(p.availableQty || 0) < 10);
    var flameSvg = '<svg class="shop-flame-icon" xmlns="http://www.w3.org/2000/svg" width="13" height="13" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2c.5 2.5-1.5 4.2-1.5 6.5 0 1.3.9 2.2 2 2.2 1.5 0 2.5-1.4 2.5-3.2 2.5 1.8 4 4.4 4 7.3 0 4-3.1 7.2-7 7.2s-7-3.2-7-7.2c0-2.6 1.2-5 3.1-6.7-.1 1.1.4 2.1 1.2 2.6-.7-2.6.5-6.1 2.7-8.7z"/></svg>';
    var stockBadgeHtml = showStockBadge
      ? '<span class="shop-stock-pill position-static ' + (p.stockStatusCode === 'OUT_OF_STOCK' ? 'is-out' : 'is-low is-hot') + '">' +
          (isLow ? flameSvg : '<span class="shop-status-dot"></span>') +
          '<span>' + escapeHtml(p.stockStatusLabel) + '</span>' +
        '</span>'
      : '';

    var ratingText = Number(p.reviewCount || 0) > 0
      ? '<span class="shop-stars">&#9733;</span> <strong class="shop-num">' + Number(p.avgRating).toFixed(1) + '</strong> <span class="text-muted">(' + Number(p.reviewCount) + ' đánh giá)</span>'
      : (p.likeNew
        ? '<span class="shop-card-likenew-chip">&#9851; Like New 99% · Pin &gt; 90%</span>'
        : '<span class="shop-card-new-chip">&#10003; Mới 100% · Chính hãng VN/A</span>');

    var imgHtml = firstImg
      ? '<img id="qvMainImg" src="' + escapeHtml(firstImg) + '" alt="' + escapeHtml(p.name) + '" />'
      : '<span class="text-muted small">Chưa có ảnh</span>';

    var thumbsHtml = '';
    if (imgs.length > 1) {
      thumbsHtml =
        '<div class="shop-gallery-thumbs mt-2">' +
          imgs.map(function (url, i) {
            return '<button type="button" class="shop-thumb-btn js-qv-thumb ' + (i === 0 ? 'is-active' : '') + '" data-img="' + escapeHtml(url) + '">' +
              '<img src="' + escapeHtml(url) + '" alt="Góc chụp ' + (i + 1) + '" />' +
            '</button>';
          }).join('') +
        '</div>';
    }

    var defaultStorage = '';
    var defaultColor = '';
    var storageHtml = '';
    if (Array.isArray(p.storageOptions) && p.storageOptions.length) {
      var defS = p.storageOptions.find(function (o) { return o.isDefault; }) || p.storageOptions[0];
      defaultStorage = defS ? String(defS.label || '') : '';
      storageHtml =
        '<div class="mb-3">' +
          '<div class="d-flex justify-content-between small mb-1"><span class="fw-bold text-dark">Phiên bản bộ nhớ</span><span id="qvStorageLbl" class="fw-semibold text-primary">' + escapeHtml(defaultStorage) + '</span></div>' +
          '<div class="shop-storage-grid is-compact">' +
            p.storageOptions.map(function (st) {
              return '<button type="button" class="shop-storage-card js-qv-storage ' + (st.isDefault ? 'is-active' : '') + '" data-storage="' + escapeHtml(st.label) + '" data-price="' + Number(st.price || p.sellPrice) + '">' +
                '<span class="shop-storage-label">' + escapeHtml(st.label) + '</span>' +
                '<span class="shop-storage-price shop-num">' + formatVnd(st.price || p.sellPrice) + '</span>' +
              '</button>';
            }).join('') +
          '</div>' +
        '</div>';
    }

    var colorHtml = '';
    if (Array.isArray(p.colorOptions) && p.colorOptions.length) {
      var defC = p.colorOptions.find(function (o) { return o.isDefault; }) || p.colorOptions[0];
      defaultColor = defC ? String(defC.name || '') : '';
      colorHtml =
        '<div class="mb-3">' +
          '<div class="d-flex justify-content-between small mb-1"><span class="fw-bold text-dark">Màu sắc (nhấn để xem ảnh)</span><span id="qvColorLbl" class="fw-semibold text-primary">' + escapeHtml(defaultColor) + '</span></div>' +
          '<div class="shop-color-grid is-compact">' +
            p.colorOptions.map(function (col) {
              return '<button type="button" class="shop-color-card js-qv-color ' + (col.isDefault ? 'is-active' : '') + '" data-color="' + escapeHtml(col.name) + '" data-img="' + escapeHtml(col.imgUrl || firstImg) + '">' +
                '<span class="shop-color-thumb"><img src="' + escapeHtml(col.imgUrl || firstImg) + '" alt="' + escapeHtml(col.name) + '" /></span>' +
                '<span class="shop-color-meta">' +
                  '<span class="shop-color-dot" style="background:' + escapeHtml(col.hex || '#999') + '"></span>' +
                  '<span class="shop-color-name">' + escapeHtml(col.name) + '</span>' +
                '</span>' +
              '</button>';
            }).join('') +
          '</div>' +
        '</div>';
    }

    var qvFlashHtml = '';
    var effectiveDisplayPrice = (p.hasFlashDiscount && !p.flashSaleSoldOut && p.inStock && Number(p.flashSaleDisplayPrice || 0) > 0)
      ? Number(p.flashSaleDisplayPrice)
      : Number(p.sellPrice || 0);
    if (p.flashSaleEnabled) {
      var fsSoldOut = Boolean(p.flashSaleSoldOut) || !p.inStock;
      qvFlashHtml =
        '<div class="shop-qv-flash-box shop-flash-card mb-2 ' + (fsSoldOut ? 'is-sold-out' : '') + '">' +
          '<div class="d-flex flex-wrap align-items-center justify-content-between gap-2">' +
            '<div>' +
              '<div class="d-flex align-items-center gap-2 mb-1">' +
                '<span class="shop-card-flash-tag">&#9889; FLASH SALE' + (Number(p.flashDiscountPercent || 0) > 0 ? (' -' + Number(p.flashDiscountPercent) + '%') : '') + '</span>' +
                '<span class="small shop-num js-flash-status" style="color:#fdba74;font-weight:600;">' +
                  (fsSoldOut ? 'SL đã bán hết' : ('Còn ' + Number(p.flashSaleRemaining || 0) + '/' + Number(p.flashSaleQty || 0) + ' suất · Giữ 15p')) +
                '</span>' +
              '</div>' +
              '<div class="d-flex align-items-baseline gap-2">' +
                '<span class="fw-bold text-white fs-5 shop-num">' + formatVnd(p.flashSaleDisplayPrice || p.sellPrice) + '</span>' +
                (p.hasFlashDiscount ? '<span class="small text-decoration-line-through shop-num" style="color:rgba(226,232,240,0.65);">' + formatVnd(p.sellPrice) + '</span>' : '') +
              '</div>' +
            '</div>' +
            '<button type="button" class="btn btn-sm shop-flash-buy js-flash-buy rounded-pill px-3" data-product-id="' + Number(p.id) + '" ' + (fsSoldOut ? 'disabled' : '') + '>' +
              (fsSoldOut ? 'Đã bán hết' : '⚡ Giữ suất 15p') +
            '</button>' +
          '</div>' +
        '</div>';
    }

    body.innerHTML =
      '<div class="row g-4 align-items-start">' +
        '<div class="col-12 col-md-5">' +
          '<div class="shop-detail-media">' + imgHtml + '</div>' +
          thumbsHtml +
        '</div>' +
        '<div class="col-12 col-md-7">' +
          '<div class="d-flex flex-wrap align-items-center gap-2 mb-2">' +
            '<span class="shop-badge shop-badge-info">' + escapeHtml(p.categoryName || 'Apple') + '</span>' +
            (p.likeNew
              ? '<span class="shop-badge shop-badge-likenew">&#9851; Like New 99% · Kiểm định 32 bước</span>'
              : '<span class="shop-badge shop-badge-new">&#10003; Mới 100% · VN/A</span>') +
            '<span class="small text-muted shop-mono">SKU: ' + escapeHtml(p.code) + '</span>' +
          '</div>' +
          '<h2 class="h4 fw-bold mb-2">' + escapeHtml(p.name) + '</h2>' +
          '<div class="d-flex flex-wrap align-items-center gap-3 small mb-2">' +
            '<span>' + ratingText + '</span>' +
            stockBadgeHtml +
            '<span class="text-muted shop-num">BH ' + Number(p.warrantyMonths || 12) + ' tháng</span>' +
          '</div>' +
          qvFlashHtml +
          '<div id="qvPriceVal" class="shop-price-lg mb-2">' + formatVnd(effectiveDisplayPrice) + '</div>' +
          storageHtml +
          colorHtml +
          (p.description ? '<p class="small text-secondary mb-2">' + escapeHtml(p.description) + '</p>' : '') +
          renderInstallmentBox(effectiveDisplayPrice, 6) +
          '<div class="d-flex flex-wrap align-items-center gap-2 mt-3">' +
            '<button type="button" id="qvAddCartBtn" class="btn btn-primary px-4 py-2 flex-grow-1 js-add-cart" data-product-id="' + Number(p.id) + '" data-selected-storage="' + escapeHtml(defaultStorage) + '" data-selected-color="' + escapeHtml(defaultColor) + '" ' + (!p.inStock ? 'disabled' : '') + '>' +
              (p.inStock ? '+ Thêm vào giỏ hàng' : 'Tạm hết hàng') +
            '</button>' +
            '<a href="/shop/product/' + Number(p.id) + '" class="btn btn-shop-ghost py-2 px-3">Xem chi tiết &rarr;</a>' +
          '</div>' +
        '</div>' +
      '</div>';
  }

  function initQuickViewModal() {
    var modal = document.getElementById('shopQuickViewModal');
    if (!modal) return;

    modal.addEventListener('click', function (e) {
      if (e.target === modal || e.target.closest('.js-close-modal')) {
        closeShopModal('shopQuickViewModal');
        return;
      }
      var thumb = e.target.closest('.js-qv-thumb');
      if (thumb) {
        var nextSrc = thumb.getAttribute('data-img') || '';
        var main = document.getElementById('qvMainImg');
        if (main && nextSrc) main.src = nextSrc;
        modal.querySelectorAll('.js-qv-thumb').forEach(function (b) {
          b.classList.toggle('is-active', b === thumb);
        });
        return;
      }
      var stBtn = e.target.closest('.js-qv-storage');
      if (stBtn) {
        var stLabel = stBtn.getAttribute('data-storage') || '';
        var nextPrice = Number(stBtn.getAttribute('data-price') || 0);
        modal.querySelectorAll('.js-qv-storage').forEach(function (b) { b.classList.toggle('is-active', b === stBtn); });
        var stLbl = document.getElementById('qvStorageLbl');
        if (stLbl) stLbl.textContent = stLabel;
        var priceEl = document.getElementById('qvPriceVal');
        if (priceEl && nextPrice > 0) priceEl.textContent = formatVnd(nextPrice);
        var instBox = modal.querySelector('.shop-installment-box');
        if (instBox && nextPrice > 0) {
          instBox.setAttribute('data-inst-price', String(nextPrice));
          var activeTerm = instBox.querySelector('.js-inst-term.is-active');
          var months = activeTerm ? Number(activeTerm.getAttribute('data-months') || 6) : 6;
          var monthlyEl = instBox.querySelector('.js-inst-monthly');
          if (monthlyEl) monthlyEl.textContent = formatVnd(nextPrice / Math.max(1, months)) + ' / tháng';
        }
        var addBtn = document.getElementById('qvAddCartBtn');
        if (addBtn) addBtn.setAttribute('data-selected-storage', stLabel);
        return;
      }
      var colBtn = e.target.closest('.js-qv-color');
      if (colBtn) {
        var colName = colBtn.getAttribute('data-color') || '';
        var colImg = colBtn.getAttribute('data-img') || '';
        modal.querySelectorAll('.js-qv-color').forEach(function (b) { b.classList.toggle('is-active', b === colBtn); });
        var colLbl = document.getElementById('qvColorLbl');
        if (colLbl) colLbl.textContent = colName;
        var mainImg = document.getElementById('qvMainImg');
        if (mainImg && colImg) mainImg.src = colImg;
        var addBtn2 = document.getElementById('qvAddCartBtn');
        if (addBtn2) addBtn2.setAttribute('data-selected-color', colName);
      }
    });

    var qvAbort = null;
    var qvReqSeq = 0;

    function renderQuickViewSkeleton() {
      var bodyEl = document.getElementById('shopQuickViewBody');
      if (!bodyEl) return;
      bodyEl.innerHTML =
        '<div class="row g-4 align-items-start">' +
          '<div class="col-12 col-md-5">' +
            '<div class="shop-skeleton mb-2" style="width:100%;aspect-ratio:1/1;border-radius:16px;"></div>' +
            '<div class="d-flex gap-2">' +
              '<div class="shop-skeleton" style="width:54px;height:54px;border-radius:10px;"></div>' +
              '<div class="shop-skeleton" style="width:54px;height:54px;border-radius:10px;"></div>' +
              '<div class="shop-skeleton" style="width:54px;height:54px;border-radius:10px;"></div>' +
            '</div>' +
          '</div>' +
          '<div class="col-12 col-md-7">' +
            '<div class="shop-skeleton mb-2" style="height:14px;width:32%;"></div>' +
            '<div class="shop-skeleton mb-3" style="height:24px;width:85%;"></div>' +
            '<div class="shop-skeleton mb-3" style="height:30px;width:46%;"></div>' +
            '<div class="shop-skeleton mb-3" style="height:76px;width:100%;border-radius:12px;"></div>' +
            '<div class="shop-skeleton" style="height:42px;width:100%;border-radius:999px;"></div>' +
          '</div>' +
        '</div>';
    }

    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-quick-view');
      if (!btn) return;
      e.preventDefault();
      e.stopPropagation();

      var fallbackProduct = extractProductFromCard(btn);
      var pid = Number(btn.getAttribute('data-product-id') || (fallbackProduct ? fallbackProduct.id : 0));
      if (!pid) return;

      if (qvAbort) {
        try { qvAbort.abort(); } catch (err) {}
        qvAbort = null;
      }
      var reqId = ++qvReqSeq;
      if (typeof AbortController === 'function') {
        qvAbort = new AbortController();
      }

      openShopModal('shopQuickViewModal');
      if (fallbackProduct) {
        renderQuickViewBody(fallbackProduct);
      } else {
        renderQuickViewSkeleton();
      }

      var opts = { headers: { 'Accept': 'application/json' } };
      if (qvAbort) opts.signal = qvAbort.signal;

      safeFetchJson('/api/shop/product/' + pid, opts)
        .then(function (res) {
          if (res.aborted || reqId !== qvReqSeq) return;
          if (res.ok && res.body && res.body.success && res.body.data) {
            renderQuickViewBody(res.body.data);
          } else if (!fallbackProduct) {
            showShopToast('error', (res.body && res.body.message) || 'Không thể tải chi tiết sản phẩm.');
            closeShopModal('shopQuickViewModal');
          }
        })
        .catch(function () {
          if (reqId === qvReqSeq && !fallbackProduct) {
            showShopToast('error', 'Không thể kết nối máy chủ để xem nhanh sản phẩm.');
            closeShopModal('shopQuickViewModal');
          }
        });
    });
  }

  // =========================================================================
  // 5B. Interactive Product Detail Photo Gallery & Full-Screen Lightbox
  // =========================================================================
  var lbImages = [];
  var lbIndex = 0;

  function renderLightboxImage() {
    var img = document.getElementById('shopLightboxImg');
    var counter = document.getElementById('shopLightboxCounter');
    if (!img || !lbImages.length) return;
    img.src = lbImages[lbIndex];
    if (counter) counter.textContent = (lbIndex + 1) + ' / ' + lbImages.length;
  }

  function openLightbox(images, startIndex) {
    var lb = document.getElementById('shopLightbox');
    if (!lb || !images || !images.length) return;
    lbImages = images.slice();
    lbIndex = Math.max(0, Math.min(images.length - 1, startIndex || 0));
    renderLightboxImage();
    lb.classList.add('is-open');
    syncBodyScrollLock();
  }

  function closeLightbox() {
    var lb = document.getElementById('shopLightbox');
    if (lb) lb.classList.remove('is-open');
    syncBodyScrollLock();
  }

  function initProductGallery() {
    var lb = document.getElementById('shopLightbox');
    if (lb) {
      lb.addEventListener('click', function (e) {
        if (e.target === lb || e.target.closest('.js-lb-close')) {
          closeLightbox();
        } else if (e.target.closest('.js-lb-prev')) {
          lbIndex = (lbIndex - 1 + lbImages.length) % lbImages.length;
          renderLightboxImage();
        } else if (e.target.closest('.js-lb-next')) {
          lbIndex = (lbIndex + 1) % lbImages.length;
          renderLightboxImage();
        }
      });
      document.addEventListener('keydown', function (e) {
        if (!lb.classList.contains('is-open')) return;
        if (e.key === 'ArrowLeft') {
          lbIndex = (lbIndex - 1 + lbImages.length) % lbImages.length;
          renderLightboxImage();
        } else if (e.key === 'ArrowRight') {
          lbIndex = (lbIndex + 1) % lbImages.length;
          renderLightboxImage();
        }
      });
    }

    var galleryRoot = document.getElementById('shopDetailGallery');
    if (!galleryRoot) return;
    var track = document.getElementById('shopGalleryTrack');
    var mainImg = document.getElementById('shopDetailMainImg');
    var counterEl = document.getElementById('shopDetailCounter');
    var slides = track ? Array.prototype.slice.call(track.querySelectorAll('.shop-gallery-slide')) : [];
    var thumbBtns = Array.prototype.slice.call(galleryRoot.querySelectorAll('.js-detail-thumb'));
    var dotBtns = Array.prototype.slice.call(galleryRoot.querySelectorAll('.js-gallery-dot'));
    var urls = thumbBtns.map(function (b) { return b.getAttribute('data-img') || ''; }).filter(Boolean);
    if (!urls.length && slides.length) {
      urls = slides.map(function (s) {
        var im = s.querySelector('img');
        return im ? (im.getAttribute('src') || '') : '';
      }).filter(Boolean);
    }
    if (!urls.length && mainImg && mainImg.src) urls = [mainImg.src];
    var curIdx = 0;

    function goToSlide(nextIdx, instant) {
      var total = Math.max(urls.length, slides.length);
      if (total <= 0) return;
      curIdx = ((nextIdx % total) + total) % total;

      if (track) {
        track.classList.toggle('is-dragging', Boolean(instant));
        track.style.transform = 'translate3d(-' + (curIdx * 100) + '%, 0, 0)';
        if (instant) {
          void track.offsetWidth;
          track.classList.remove('is-dragging');
        }
      } else if (mainImg && urls[curIdx]) {
        mainImg.src = urls[curIdx];
      }

      slides.forEach(function (s, idx) {
        s.classList.toggle('is-active', idx === curIdx);
      });
      thumbBtns.forEach(function (b, idx) {
        b.classList.toggle('is-active', idx === curIdx);
      });
      dotBtns.forEach(function (d, idx) {
        d.classList.toggle('is-active', idx === curIdx);
      });
      if (counterEl) counterEl.textContent = (curIdx + 1) + ' / ' + total;
    }

    // Expose clean helper so Color Picker smoothly glides or cross-fades without blink
    window.shopDetailGalleryShowImage = function (targetUrl) {
      if (!targetUrl) return;
      var matchedIdx = urls.indexOf(targetUrl);
      if (matchedIdx !== -1) {
        goToSlide(matchedIdx, false);
        return;
      }
      if (mainImg) {
        var pre = new Image();
        pre.onload = function () {
          mainImg.classList.add('is-color-swap');
          window.requestAnimationFrame(function () {
            mainImg.src = targetUrl;
            urls[0] = targetUrl;
            goToSlide(0, false);
            window.setTimeout(function () { mainImg.classList.remove('is-color-swap'); }, 40);
          });
        };
        pre.src = targetUrl;
      }
    };

    thumbBtns.forEach(function (btn, idx) {
      btn.addEventListener('click', function () { goToSlide(idx, false); });
    });
    dotBtns.forEach(function (dot) {
      dot.addEventListener('click', function (e) {
        e.stopPropagation();
        var idx = parseInt(dot.getAttribute('data-slide-to') || '0', 10);
        if (!isNaN(idx)) goToSlide(idx, false);
      });
    });

    var prevBtn = galleryRoot.querySelector('.js-gallery-prev');
    var nextBtn = galleryRoot.querySelector('.js-gallery-next');
    if (prevBtn) prevBtn.addEventListener('click', function (e) { e.stopPropagation(); goToSlide(curIdx - 1, false); });
    if (nextBtn) nextBtn.addEventListener('click', function (e) { e.stopPropagation(); goToSlide(curIdx + 1, false); });

    // Smooth pointer swipe / drag with edge rubber-band & click-to-lightbox separation
    var stage = galleryRoot.querySelector('.shop-gallery-stage');
    if (stage) {
      var dragging = false;
      var didDrag = false;
      var startX = 0;
      var deltaX = 0;

      stage.addEventListener('pointerdown', function (e) {
        if (e.target.closest('button') || slides.length <= 1 || !track) return;
        if (e.pointerType === 'mouse' && e.button !== 0) return;
        dragging = true;
        didDrag = false;
        startX = e.clientX;
        deltaX = 0;
        track.classList.add('is-dragging');
        if (stage.setPointerCapture) {
          try { stage.setPointerCapture(e.pointerId); } catch (err) {}
        }
      });

      stage.addEventListener('pointermove', function (e) {
        if (!dragging || !track) return;
        deltaX = e.clientX - startX;
        if (Math.abs(deltaX) > 6) didDrag = true;
        var w = Math.max(1, stage.clientWidth);
        var atEdge = (curIdx === 0 && deltaX > 0) || (curIdx === slides.length - 1 && deltaX < 0);
        var dampened = atEdge ? deltaX * 0.28 : deltaX;
        var pct = -(curIdx * 100) + (dampened / w) * 100;
        track.style.transform = 'translate3d(' + pct.toFixed(3) + '%, 0, 0)';
      });

      function finishDrag(e) {
        if (!dragging || !track) return;
        dragging = false;
        track.classList.remove('is-dragging');
        if (stage.releasePointerCapture && e && e.pointerId != null) {
          try { stage.releasePointerCapture(e.pointerId); } catch (err) {}
        }
        var threshold = Math.min(80, stage.clientWidth * 0.16);
        if (deltaX <= -threshold && curIdx < slides.length - 1) {
          goToSlide(curIdx + 1, false);
        } else if (deltaX >= threshold && curIdx > 0) {
          goToSlide(curIdx - 1, false);
        } else {
          goToSlide(curIdx, false);
        }
      }

      stage.addEventListener('pointerup', finishDrag);
      stage.addEventListener('pointercancel', finishDrag);

      stage.addEventListener('click', function (e) {
        if (e.target.closest('button')) return;
        if (didDrag) {
          didDrag = false;
          return;
        }
        openLightbox(urls, curIdx);
      });
    }
  }

  // =========================================================================
  // 6. Wishlist (Yêu thích — localStorage + Header Badge + Drawer)
  // =========================================================================
  function syncWishlistUI() {
    var list = readStore(LS_WISHLIST);
    var ids = list.map(function (x) { return Number(x.id); });
    var badge = document.getElementById('shopWishlistBadge');
    if (badge) {
      badge.textContent = String(list.length);
      badge.classList.toggle('is-empty', list.length === 0);
    }
    document.querySelectorAll('.js-wishlist-toggle').forEach(function (btn) {
      var pid = Number(btn.getAttribute('data-product-id') || 0);
      var active = ids.indexOf(pid) !== -1;
      btn.classList.toggle('is-wishlisted', active);
      btn.setAttribute('aria-pressed', active ? 'true' : 'false');
    });
  }

  var wishlistSyncInFlight = false;

  function syncWishlistFromServer(rerenderAfter) {
    var list = readStore(LS_WISHLIST);
    if (!list.length || wishlistSyncInFlight) return Promise.resolve();
    var ids = list.map(function (x) { return Number(x.id || 0); }).filter(function (id) { return id > 0; });
    if (!ids.length) return Promise.resolve();

    wishlistSyncInFlight = true;
    return fetch('/api/shop/products/batch?ids=' + encodeURIComponent(ids.join(',')), {
      headers: { 'Accept': 'application/json' }
    })
      .then(function (r) { return r.json(); })
      .then(function (res) {
        if (!res || !res.success || !Array.isArray(res.data)) return;
        var byId = {};
        res.data.forEach(function (item) {
          if (item && item.id) byId[Number(item.id)] = item;
        });
        var latest = readStore(LS_WISHLIST);
        var updated = [];
        latest.forEach(function (old) {
          var pid = Number(old.id || 0);
          var live = byId[pid];
          if (!live) {
            // Skip discontinued / removed products when batch returned successfully
            return;
          }
          var hasFlash = Boolean(live.hasFlashDiscount && !live.flashSaleSoldOut);
          updated.push({
            id: pid,
            code: live.code || old.code || '',
            name: live.name || old.name || '',
            categoryName: live.categoryName || old.categoryName || '',
            imgUrl: live.imgUrl || old.imgUrl || '',
            sellPrice: Number(live.sellPrice || 0),
            flashPrice: hasFlash ? Number(live.flashSaleDisplayPrice || 0) : 0,
            flashPct: hasFlash ? Number(live.flashDiscountPercent || 0) : 0,
            hasFlashDiscount: hasFlash,
            inStock: Boolean(live.inStock),
            isLowStock: Boolean(live.isLowStock),
            availableQty: Number(live.availableQty || 0),
            stockStatusLabel: live.stockStatusLabel || (live.inStock ? 'Còn hàng' : 'Tạm hết hàng'),
            likeNew: Boolean(live.likeNew),
            warrantyMonths: Number(live.warrantyMonths || old.warrantyMonths || 12),
            avgRating: Number(live.avgRating || 0),
            syncedAt: Date.now()
          });
        });
        writeStore(LS_WISHLIST, updated);
        syncWishlistUI();
        if (rerenderAfter) {
          renderWishlistDrawer(false);
        }
      })
      .catch(function () {})
      .finally(function () {
        wishlistSyncInFlight = false;
      });
  }

  function renderWishlistDrawer(refreshFromServer) {
    var body = document.getElementById('wishlistBody');
    var countEl = document.getElementById('wishlistCount');
    if (!body) return;
    var list = readStore(LS_WISHLIST);
    if (countEl) countEl.textContent = String(list.length);
    var wlClearBtn = document.getElementById('wishlistClearBtn');
    if (wlClearBtn) wlClearBtn.classList.toggle('d-none', list.length === 0);

    if (!list.length) {
      body.innerHTML =
        '<div class="shop-empty-state is-compact my-3">' +
          '<div class="shop-empty-icon" aria-hidden="true">' +
            '<svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/></svg>' +
          '</div>' +
          '<div class="fw-bold text-dark mb-1">Chưa có sản phẩm yêu thích</div>' +
          '<p class="small text-muted mb-3">Nhấn biểu tượng trái tim trên sản phẩm bạn quan tâm để theo dõi giá &amp; Flash Sale.</p>' +
          '<a href="/shop" class="btn btn-outline-primary btn-sm rounded-pill px-4 fw-semibold">Khám phá sản phẩm</a>' +
        '</div>';
      return;
    }

    body.innerHTML = list.map(function (p) {
      var imgTag = p.imgUrl
        ? '<img src="' + escapeHtml(p.imgUrl) + '" alt="' + escapeHtml(p.name) + '" class="shop-minicart-thumb" />'
        : '<div class="shop-minicart-thumb d-flex align-items-center justify-content-center small text-muted">SP</div>';
      var sellPrice = Number(p.sellPrice || 0);
      var flashPrice = Number(p.flashPrice || 0);
      var isFlash = Boolean(flashPrice > 0 && sellPrice > 0 && flashPrice < sellPrice);
      var effectivePrice = isFlash ? flashPrice : sellPrice;
      var flashPct = Number(p.flashPct || 0);
      if (isFlash && flashPct <= 0 && sellPrice > 0) {
        flashPct = Math.round(((sellPrice - flashPrice) * 100) / sellPrice);
      }

      var priceHtml = isFlash
        ? '<div class="d-flex flex-wrap align-items-baseline gap-1 mt-1 mb-1">' +
            '<span class="small text-danger fw-bold shop-num">' + formatVnd(effectivePrice) + '</span>' +
            '<span class="text-muted text-decoration-line-through shop-num" style="font-size:0.72rem;">' + formatVnd(sellPrice) + '</span>' +
          '</div>'
        : '<div class="small text-dark fw-bold shop-num mt-1 mb-1">' + formatVnd(effectivePrice) + '</div>';

      var badgesHtml = '<div class="d-flex flex-wrap align-items-center gap-1 mb-2">';
      if (p.likeNew) {
        badgesHtml += '<span class="shop-wish-badge is-likenew">&#9851; Like New 99%</span>';
      } else {
        badgesHtml += '<span class="shop-wish-badge is-new">&#10003; Mới 100%</span>';
      }
      if (isFlash) {
        badgesHtml += '<span class="shop-wish-badge is-flash shop-num">&#9889; Flash Sale -' + flashPct + '%</span>';
      }
      if (!p.inStock) {
        badgesHtml += '<span class="shop-wish-badge is-out">Tạm hết hàng</span>';
      } else if (p.isLowStock || (Number(p.availableQty || 0) > 0 && Number(p.availableQty) <= 5)) {
        badgesHtml += '<span class="shop-wish-badge is-low shop-num">&#128293; Sắp hết (còn ' + Number(p.availableQty || 1) + ')</span>';
      } else {
        badgesHtml += '<span class="shop-wish-badge is-in">&#10003; Còn hàng</span>';
      }
      badgesHtml += '</div>';

      var actionBtn = p.inStock
        ? '<button type="button" class="btn ' + (isFlash ? 'btn-danger' : 'btn-primary') + ' btn-sm py-1 px-2 js-add-cart" data-product-id="' + Number(p.id) + '">' + (isFlash ? '&#9889; Thêm giỏ' : '+ Thêm giỏ') + '</button>'
        : '<button type="button" class="btn btn-outline-secondary btn-sm py-1 px-2" disabled>Tạm hết</button>';

      return (
        '<div class="shop-minicart-item">' +
          imgTag +
          '<div class="flex-grow-1 min-w-0">' +
            '<a href="/shop/product/' + Number(p.id) + '" class="fw-semibold small text-dark text-decoration-none d-block text-truncate">' + escapeHtml(p.name) + '</a>' +
            priceHtml +
            badgesHtml +
            '<div class="d-flex align-items-center gap-2">' +
              actionBtn +
              '<button type="button" class="btn btn-sm btn-link text-muted text-decoration-none p-0 small js-wishlist-remove" data-product-id="' + Number(p.id) + '">Bỏ lưu</button>' +
            '</div>' +
          '</div>' +
        '</div>'
      );
    }).join('');

    if (refreshFromServer) {
      syncWishlistFromServer(true);
    }
  }

  function initWishlist() {
    syncWishlistUI();
    // Auto-refresh stale localStorage prices/stock silently on page load
    if (readStore(LS_WISHLIST).length > 0) {
      syncWishlistFromServer(false);
    }

    document.addEventListener('click', function (e) {
      var toggleBtn = e.target.closest('.js-wishlist-toggle');
      if (toggleBtn) {
        e.preventDefault();
        e.stopPropagation();
        var prod = extractProductFromCard(toggleBtn);
        var pid = Number(toggleBtn.getAttribute('data-product-id') || (prod ? prod.id : 0));
        if (!pid) return;

        var list = readStore(LS_WISHLIST);
        var idx = list.findIndex(function (x) { return Number(x.id) === pid; });
        if (idx !== -1) {
          list.splice(idx, 1);
          writeStore(LS_WISHLIST, list);
          syncWishlistUI();
          showShopToast('success', 'Đã bỏ khỏi danh sách yêu thích.');
        } else if (prod) {
          list.unshift(prod);
          if (list.length > 20) list = list.slice(0, 20);
          writeStore(LS_WISHLIST, list);
          syncWishlistUI();
          animatePop(document.getElementById('shopWishlistBadge'));
          showShopToast('success', 'Đã lưu "' + prod.name + '" vào Yêu thích!');
        }
        return;
      }

      var remBtn = e.target.closest('.js-wishlist-remove');
      if (remBtn) {
        var rpid = Number(remBtn.getAttribute('data-product-id') || 0);
        var cur = readStore(LS_WISHLIST).filter(function (x) { return Number(x.id) !== rpid; });
        writeStore(LS_WISHLIST, cur);
        syncWishlistUI();
        renderWishlistDrawer();
      }
    });
  }

  // =========================================================================
  // 7. Side-by-Side Product Comparison (Max 3 Products)
  // =========================================================================
  function syncCompareUI() {
    var list = readStore(LS_COMPARE);
    var ids = list.map(function (x) { return Number(x.id); });

    document.querySelectorAll('.js-compare-toggle').forEach(function (btn) {
      var pid = Number(btn.getAttribute('data-product-id') || 0);
      var active = ids.indexOf(pid) !== -1;
      btn.classList.toggle('is-compared', active);
      btn.setAttribute('aria-pressed', active ? 'true' : 'false');
    });

    var dock = document.getElementById('shopCompareDock');
    var slots = document.getElementById('shopCompareSlots');
    var openBtn = document.getElementById('btnOpenCompareModal');
    if (!dock || !slots) return;

    dock.classList.toggle('is-visible', list.length > 0);
    if (openBtn) {
      openBtn.disabled = list.length < 2;
      openBtn.textContent = 'So sánh (' + list.length + '/3)';
    }

    slots.innerHTML = list.map(function (p) {
      var img = p.imgUrl ? '<img src="' + escapeHtml(p.imgUrl) + '" alt="" />' : '';
      return (
        '<span class="shop-compare-chip">' +
          img +
          '<span class="text-truncate">' + escapeHtml(p.name) + '</span>' +
          '<button type="button" class="btn-close btn-close-white ms-1 js-compare-remove" style="font-size:0.55rem" data-product-id="' + Number(p.id) + '" aria-label="Bỏ"></button>' +
        '</span>'
      );
    }).join('');
  }

  function renderCompareModal() {
    var body = document.getElementById('shopCompareBody');
    if (!body) return;
    var list = readStore(LS_COMPARE);
    if (list.length < 2) {
      body.innerHTML = '<div class="text-center py-4 text-muted small">Vui lòng chọn ít nhất 2 sản phẩm để so sánh.</div>';
      return;
    }

    var effPrices = list.map(function (p) {
      var fp = Number(p.flashPrice || 0);
      var sp = Number(p.sellPrice || Infinity);
      return (fp > 0 && fp < sp) ? fp : sp;
    });
    var minPrice = Math.min.apply(null, effPrices);
    var maxRating = Math.max.apply(null, list.map(function (p) { return Number(p.avgRating || 0); }));

    var headCols = list.map(function (p) {
      var img = p.imgUrl ? '<img src="' + escapeHtml(p.imgUrl) + '" alt="' + escapeHtml(p.name) + '" style="height:84px;object-fit:contain;mix-blend-mode:multiply;" class="mb-2" />' : '';
      return (
        '<td class="text-center align-top p-3">' +
          img +
          '<div class="fw-bold small mb-1">' + escapeHtml(p.name) + '</div>' +
          '<div class="text-muted shop-mono" style="font-size:0.72rem">' + escapeHtml(p.code) + '</div>' +
        '</td>'
      );
    }).join('');

    var priceCols = list.map(function (p, i) {
      var ep = effPrices[i];
      var hasFs = Number(p.flashPrice || 0) > 0 && Number(p.flashPrice) < Number(p.sellPrice || 0);
      var isBest = ep === minPrice;
      return '<td class="text-center shop-num ' + (isBest ? 'shop-compare-best' : 'fw-semibold') + '">' +
        (hasFs ? '<span class="text-danger fw-bold">' + formatVnd(ep) + '</span> <span class="shop-card-flash-tag" style="font-size:0.62rem;">⚡ -' + Number(p.flashPct || 0) + '%</span><div class="small text-muted text-decoration-line-through">' + formatVnd(p.sellPrice) + '</div>' : formatVnd(ep)) +
        (isBest ? '<div style="font-size:0.7rem">Giá tốt nhất</div>' : '') +
        '</td>';
    }).join('');

    var instCols = list.map(function (p, i) {
      if (effPrices[i] < 3000000) {
        return '<td class="text-center small text-muted">Áp dụng từ 3.000.000 ₫</td>';
      }
      return '<td class="text-center shop-num small">' + formatVnd(effPrices[i] / 6) + ' / tháng</td>';
    }).join('');

    var stockCols = list.map(function (p) {
      var badge = p.stockStatusCode === 'OUT_OF_STOCK' ? 'shop-badge-danger' : (p.stockStatusCode === 'LOW_STOCK' ? 'shop-badge-pending' : 'shop-badge-success');
      return '<td class="text-center"><span class="shop-badge ' + badge + '">' + escapeHtml(p.stockStatusLabel) + '</span></td>';
    }).join('');

    var warCols = list.map(function (p) {
      return '<td class="text-center shop-num">' + Number(p.warrantyMonths || 12) + ' tháng chính hãng</td>';
    }).join('');

    var ratingCols = list.map(function (p) {
      var isTop = maxRating > 0 && Number(p.avgRating) === maxRating;
      var txt = Number(p.reviewCount || 0) > 0
        ? ('&#9733; ' + Number(p.avgRating).toFixed(1) + ' (' + Number(p.reviewCount) + ')')
        : 'Mới lên kệ';
      return '<td class="text-center shop-num ' + (isTop ? 'shop-compare-best' : '') + '">' + txt + '</td>';
    }).join('');

    var descCols = list.map(function (p) {
      return '<td class="small text-secondary">' + escapeHtml(p.description || 'Thiết bị Apple chính hãng VN/A.') + '</td>';
    }).join('');

    var actCols = list.map(function (p) {
      return (
        '<td class="text-center">' +
          '<button type="button" class="btn btn-sm btn-primary w-100 mb-1 js-add-cart" data-product-id="' + Number(p.id) + '" ' + (!p.inStock ? 'disabled' : '') + '>+ Thêm giỏ</button>' +
          '<a href="/shop/product/' + Number(p.id) + '" class="btn btn-sm btn-shop-ghost w-100">Xem chi tiết</a>' +
        '</td>'
      );
    }).join('');

    body.innerHTML =
      '<div class="table-responsive">' +
        '<table class="table table-bordered align-middle mb-0 shop-compare-table">' +
          '<tbody>' +
            '<tr><th>Sản phẩm</th>' + headCols + '</tr>' +
            '<tr><th>Giá bán niêm yết</th>' + priceCols + '</tr>' +
            '<tr><th>Trả góp 0% (6T)</th>' + instCols + '</tr>' +
            '<tr><th>Tình trạng kho</th>' + stockCols + '</tr>' +
            '<tr><th>Bảo hành điện tử</th>' + warCols + '</tr>' +
            '<tr><th>Đánh giá khách hàng</th>' + ratingCols + '</tr>' +
            '<tr><th>Thông số / Mô tả</th>' + descCols + '</tr>' +
            '<tr><th>Thao tác</th>' + actCols + '</tr>' +
          '</tbody>' +
        '</table>' +
      '</div>';
  }

  function initCompare() {
    syncCompareUI();

    var modal = document.getElementById('shopCompareModal');
    if (modal) {
      modal.addEventListener('click', function (e) {
        if (e.target === modal || e.target.closest('.js-close-modal')) {
          closeShopModal('shopCompareModal');
        }
      });
    }

    var openBtn = document.getElementById('btnOpenCompareModal');
    if (openBtn) {
      openBtn.addEventListener('click', function () {
        renderCompareModal();
        openShopModal('shopCompareModal');
      });
    }

    var clearBtn = document.getElementById('btnClearCompare');
    if (clearBtn) {
      clearBtn.addEventListener('click', function () {
        writeStore(LS_COMPARE, []);
        syncCompareUI();
      });
    }

    document.addEventListener('click', function (e) {
      var toggleBtn = e.target.closest('.js-compare-toggle');
      if (toggleBtn) {
        e.preventDefault();
        e.stopPropagation();
        var prod = extractProductFromCard(toggleBtn);
        var pid = Number(toggleBtn.getAttribute('data-product-id') || (prod ? prod.id : 0));
        if (!pid) return;

        var list = readStore(LS_COMPARE);
        var idx = list.findIndex(function (x) { return Number(x.id) === pid; });
        if (idx !== -1) {
          list.splice(idx, 1);
          writeStore(LS_COMPARE, list);
          syncCompareUI();
        } else if (prod) {
          if (list.length >= 3) {
            showShopToast('error', 'Chỉ có thể so sánh tối đa 3 sản phẩm cùng lúc.');
            return;
          }
          list.push(prod);
          writeStore(LS_COMPARE, list);
          syncCompareUI();
          showShopToast('success', 'Đã thêm "' + prod.name + '" vào bảng so sánh (' + list.length + '/3).');
        }
        return;
      }

      var remBtn = e.target.closest('.js-compare-remove');
      if (remBtn) {
        var rpid = Number(remBtn.getAttribute('data-product-id') || 0);
        var next = readStore(LS_COMPARE).filter(function (x) { return Number(x.id) !== rpid; });
        writeStore(LS_COMPARE, next);
        syncCompareUI();
      }
    });
  }

  // =========================================================================
  // 8. Recently Viewed Products Strip
  // =========================================================================
  function recordRecentlyViewed(p) {
    if (!p || !p.id) return;
    var list = readStore(LS_RECENT).filter(function (x) { return Number(x.id) !== Number(p.id); });
    var flashPrice = Number(p.flashPrice || p.flashSaleDisplayPrice || 0);
    var flashPct = Number(p.flashPct || p.flashDiscountPercent || 0);
    list.unshift({
      id: p.id,
      name: p.name,
      imgUrl: p.imgUrl || '',
      sellPrice: Number(p.sellPrice || 0),
      flashPrice: (flashPrice > 0 && flashPrice < Number(p.sellPrice || 0)) ? flashPrice : 0,
      flashPct: flashPct > 0 ? flashPct : 0,
      categoryName: p.categoryName || ''
    });
    if (list.length > 6) list = list.slice(0, 6);
    writeStore(LS_RECENT, list);
    renderRecentlyViewedStrip();
  }

  function renderRecentlyViewedStrip() {
    var section = document.getElementById('shopRecentSection');
    var grid = document.getElementById('shopRecentGrid');
    if (!section || !grid) return;

    var currentMeta = document.getElementById('shopProductDetailMeta');
    var currentId = currentMeta ? Number(currentMeta.getAttribute('data-product-json-id') || 0) : 0;
    var list = readStore(LS_RECENT).filter(function (x) { return Number(x.id) !== currentId; }).slice(0, 4);

    if (!list.length) {
      section.classList.remove('is-visible');
      return;
    }

    grid.innerHTML = list.map(function (p) {
      var img = p.imgUrl ? '<img src="' + escapeHtml(p.imgUrl) + '" alt="' + escapeHtml(p.name) + '" />' : '';
      var hasFs = Number(p.flashPrice || 0) > 0 && Number(p.flashPrice) < Number(p.sellPrice || 0);
      var priceRow = hasFs
        ? '<div class="d-flex align-items-center gap-1"><span class="fw-bold text-danger small shop-num">' + formatVnd(p.flashPrice) + '</span>' +
          (Number(p.flashPct || 0) > 0 ? '<span class="shop-card-flash-tag shop-num" style="font-size:0.62rem;padding:0.04rem 0.34rem;">⚡ -' + Number(p.flashPct) + '%</span>' : '') + '</div>'
        : '<div class="fw-bold text-primary small shop-num">' + formatVnd(p.sellPrice) + '</div>';
      return (
        '<a href="/shop/product/' + Number(p.id) + '" class="shop-recent-card">' +
          img +
          '<div class="min-w-0">' +
            '<div class="small text-muted text-truncate">' + escapeHtml(p.categoryName) + '</div>' +
            '<div class="fw-semibold small text-truncate">' + escapeHtml(p.name) + '</div>' +
            priceRow +
          '</div>' +
        '</a>'
      );
    }).join('');
    section.classList.add('is-visible');
  }

  function initRecentlyViewed() {
    var meta = document.getElementById('shopProductDetailMeta');
    if (meta) {
      var prod = extractProductFromCard(meta);
      if (prod && prod.id) {
        recordRecentlyViewed(prod);
      }
    }
    renderRecentlyViewedStrip();

    document.addEventListener('click', function (e) {
      if (e.target.closest('.js-clear-recent-products')) {
        writeStore(LS_RECENT, []);
        renderRecentlyViewedStrip();
        showShopToast('success', 'Đã xóa lịch sử sản phẩm vừa xem.');
      }
    });
  }

  // =========================================================================
  // 9. Existing Core Modules (Vouchers, Steppers, Warranty, Checkout, AI, QR)
  // =========================================================================
  function initVoucherChips() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-copy-voucher');
      if (!btn) return;
      var code = btn.getAttribute('data-voucher-code') || '';
      if (!code) return;
      try { sessionStorage.setItem('shop_last_voucher', code.trim().toUpperCase()); } catch (err) {}

      function markCopiedFeedback() {
        if (btn.classList.contains('shop-voucher-mini-card')) return;
        if (btn.getAttribute('data-copying') === '1') return;
        var originalText = btn.textContent;
        btn.setAttribute('data-copying', '1');
        btn.classList.add('is-copied');
        btn.textContent = 'Đã chép ✓';
        window.setTimeout(function () {
          btn.classList.remove('is-copied');
          btn.textContent = originalText;
          btn.removeAttribute('data-copying');
        }, 2000);
      }

      var input = document.getElementById('voucherCodeInput');
      if (input) {
        input.value = code;
        markCopiedFeedback();
        var applyBtn = document.getElementById('btnApplyVoucher');
        if (applyBtn) applyBtn.click();
        return;
      }

      markCopiedFeedback();
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(code).then(function () {
          showShopToast('success', 'Đã sao chép mã ' + code + ' — áp dụng tại Giỏ hàng!');
        }).catch(function () {
          showShopToast('success', 'Mã ưu đãi: ' + code);
        });
      } else {
        showShopToast('success', 'Mã ưu đãi: ' + code);
      }
    });
  }

  function initVoucherApply() {
    var applyBtn = document.getElementById('btnApplyVoucher');
    var input = document.getElementById('voucherCodeInput');
    if (!applyBtn || !input) return;

    var feedbackEl = document.getElementById('voucherFeedback');
    var removeBtn = document.getElementById('btnRemoveVoucher');
    var discountEl = document.getElementById('summaryDiscountVal');
    var finalEl = document.getElementById('summaryFinalVal');
    var monthlyEl = document.getElementById('summaryMonthlyVal');
    var totalSavingsWrap = document.getElementById('summaryTotalSavingsWrap');
    var totalSavingsVal = document.getElementById('summaryTotalSavingsVal');
    var flashSavingsBase = totalSavingsWrap ? Number(totalSavingsWrap.getAttribute('data-flash-savings') || 0) : 0;
    var hiddenVoucher = document.getElementById('hiddenVoucherCode');
    var baseSubtotal = Number(applyBtn.getAttribute('data-subtotal') || 0);

    var loyaltyBox = document.getElementById('checkoutLoyaltyBox');
    var tierPct = loyaltyBox ? Number(loyaltyBox.getAttribute('data-tier-pct') || 0) : 0;
    var tierMax = loyaltyBox ? Number(loyaltyBox.getAttribute('data-tier-max') || 0) : 0;
    var pointsDiscBase = loyaltyBox ? Number(loyaltyBox.getAttribute('data-points-discount') || 0) : 0;
    var pointsChk = document.getElementById('chkUseRewardPoints');
    var memberTierValEl = document.getElementById('summaryMemberTierVal');
    var pointsRowEl = document.getElementById('summaryPointsRow');
    var pointsValEl = document.getElementById('summaryPointsVal');

    // Khôi phục giá trị voucher hiện tại đang render từ server
    var currentVoucherDisc = 0;
    if (discountEl) {
      var parsedInit = Number((discountEl.textContent || '').replace(/[^0-9]/g, ''));
      if (!isNaN(parsedInit)) currentVoucherDisc = parsedInit;
    }

    function recomputeCheckoutTotals(voucherDisc) {
      currentVoucherDisc = Math.max(0, Number(voucherDisc || 0));
      var afterVoucher = Math.max(0, baseSubtotal - currentVoucherDisc);
      var tierDisc = 0;
      if (tierPct > 0 && afterVoucher > 0) {
        tierDisc = Math.floor((afterVoucher * tierPct) / 100 / 1000) * 1000;
        if (tierMax > 0) tierDisc = Math.min(tierDisc, tierMax);
        tierDisc = Math.min(tierDisc, afterVoucher);
      }
      var afterTier = Math.max(0, afterVoucher - tierDisc);
      var pointsDisc = 0;
      if (pointsChk && pointsChk.checked && pointsDiscBase > 0 && afterTier > 0) {
        pointsDisc = Math.min(pointsDiscBase, afterTier);
      }
      var finalNum = Math.max(0, afterTier - pointsDisc);
      var combinedSavings = Math.max(0, flashSavingsBase + currentVoucherDisc + tierDisc + pointsDisc);

      if (discountEl) discountEl.textContent = currentVoucherDisc > 0 ? ('-' + formatVnd(currentVoucherDisc)) : '0 ₫';
      if (memberTierValEl) memberTierValEl.textContent = tierDisc > 0 ? ('-' + formatVnd(tierDisc)) : '0 ₫';
      if (pointsRowEl && pointsValEl) {
        pointsRowEl.classList.toggle('d-none', pointsDisc <= 0);
        pointsValEl.textContent = pointsDisc > 0 ? ('-' + formatVnd(pointsDisc)) : '-0 ₫';
      }
      if (finalEl) finalEl.textContent = formatVnd(finalNum);
      if (monthlyEl) monthlyEl.textContent = formatVnd(finalNum / 12) + '/tháng';
      if (typeof window.shopSyncCheckoutInstallment === 'function') {
        window.shopSyncCheckoutInstallment(finalNum);
      }
      if (totalSavingsWrap && totalSavingsVal) {
        totalSavingsWrap.classList.toggle('d-none', combinedSavings <= 0);
        if (combinedSavings > 0) totalSavingsVal.textContent = formatVnd(combinedSavings);
      }
    }

    if (pointsChk) {
      pointsChk.addEventListener('change', function () {
        recomputeCheckoutTotals(currentVoucherDisc);
      });
    }

    var feedbackWrap = document.getElementById('voucherFeedbackWrap');

    function syncMiniVoucherCards(activeCode) {
      var upper = (activeCode || '').trim().toUpperCase();
      document.querySelectorAll('.shop-voucher-mini-card').forEach(function (card) {
        var c = (card.getAttribute('data-voucher-code') || '').trim().toUpperCase();
        var applied = Boolean(upper) && c === upper;
        card.classList.toggle('is-applied', applied);
        var st = card.querySelector('.js-vmini-status');
        if (st && !card.classList.contains('is-locked')) {
          st.textContent = applied ? '✓ Đang dùng' : 'Dùng mã';
          st.classList.toggle('is-used', applied);
          st.classList.toggle('is-ready', !applied);
        }
      });
    }

    function setFeedbackState(cls, msg, showBar) {
      if (feedbackEl) {
        feedbackEl.className = cls;
        feedbackEl.textContent = msg || '';
      }
      if (feedbackWrap) {
        feedbackWrap.classList.toggle('is-visible', Boolean(showBar || (msg && msg.trim().length > 0)));
        feedbackWrap.classList.toggle('is-error', cls.indexOf('text-danger') !== -1);
      }
    }

    function submitVoucherCode(code) {
      input.value = code;
      applyBtn.disabled = true;
      var phoneEl = document.getElementById('receiverPhone');
      var phoneVal = phoneEl ? (phoneEl.value || '').trim() : '';
      safeFetchJson('/api/shop/voucher/apply', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
        body: JSON.stringify({ code: code, phone: phoneVal })
      })
        .then(function (res) {
          if (res.ok && res.body && res.body.success && res.body.data) {
            var d = res.body.data;
            var discNum = Number(d.discountAmount || 0);
            recomputeCheckoutTotals(discNum);
            if (hiddenVoucher) hiddenVoucher.value = d.code || '';
            if (removeBtn) removeBtn.classList.toggle('d-none', !d.code);
            syncMiniVoucherCards(d.code || '');
            if (discNum > 0) {
              setFeedbackState('small text-success fw-semibold', '✓ ' + res.body.message + ' (-' + formatVnd(discNum) + ')', true);
              showShopToast('success', res.body.message);
            } else {
              setFeedbackState('small text-muted', res.body.message, Boolean(d.code));
              if (!d.code) showShopToast('success', 'Đã gỡ mã giảm giá.');
            }
          } else {
            recomputeCheckoutTotals(0);
            if (hiddenVoucher) hiddenVoucher.value = '';
            if (removeBtn) removeBtn.classList.add('d-none');
            syncMiniVoucherCards('');
            setFeedbackState('small text-danger fw-medium', (res.body && res.body.message) || 'Mã giảm giá không hợp lệ.', true);
          }
        })
        .catch(function () {
          setFeedbackState('small text-danger fw-medium', 'Không thể kiểm tra mã giảm giá lúc này.', true);
        })
        .finally(function () {
          applyBtn.disabled = false;
        });
    }

    applyBtn.addEventListener('click', function () {
      submitVoucherCode(input.value.trim().replace(/\s+/g, '').toUpperCase());
    });

    // Prevent Enter key inside voucher box on Checkout from prematurely submitting the order form
    input.addEventListener('keydown', function (e) {
      if (e.key === 'Enter') {
        e.preventDefault();
        applyBtn.click();
      }
    });

    if (removeBtn) {
      removeBtn.addEventListener('click', function () {
        try { sessionStorage.removeItem('shop_last_voucher'); } catch (e) {}
        submitVoucherCode('');
      });
    }
  }

  function initQtySteppers() {
    function syncStickyQtyFromDetail() {
      var detailQty = document.getElementById('detailQty');
      var stickyQty = document.getElementById('stickySelectedQty');
      if (detailQty && stickyQty) {
        var min = Math.max(1, Number(detailQty.getAttribute('min') || 1));
        var max = Math.max(min, Number(detailQty.getAttribute('max') || 999));
        var val = parseInt(detailQty.value, 10);
        if (isNaN(val)) val = min;
        stickyQty.value = String(Math.max(min, Math.min(max, val)));
      }
    }

    function clampStepperInput(input, showMaxToast) {
      if (!input) return;
      var min = Math.max(1, Number(input.getAttribute('min') || 1));
      var max = Math.max(min, Number(input.getAttribute('max') || 999));
      var raw = parseInt(input.value, 10);
      if (isNaN(raw) || raw < min) {
        input.value = String(min);
      } else if (raw > max) {
        input.value = String(max);
        if (showMaxToast) {
          showShopToast('warning', 'Số lượng đã chạm mức tồn kho khả dụng tối đa (' + max + ' sản phẩm).');
        }
      }
      if (input.id === 'detailQty') syncStickyQtyFromDetail();
    }

    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-qty-step');
      if (!btn) return;
      var wrap = btn.closest('.shop-stepper');
      if (!wrap) return;
      var input = wrap.querySelector('input[type="number"]');
      if (!input) return;

      var delta = Number(btn.getAttribute('data-step') || 0);
      var min = Math.max(1, Number(input.getAttribute('min') || 1));
      var max = Math.max(min, Number(input.getAttribute('max') || 999));
      var cur = parseInt(input.value, 10);
      if (isNaN(cur)) cur = min;
      var attempted = cur + delta;
      var next = Math.max(min, Math.min(max, attempted));
      if (attempted > max) {
        showShopToast('warning', 'Kho hiện chỉ còn tối đa ' + max + ' sản phẩm.');
      }
      if (next !== cur) {
        input.value = String(next);
        if (input.id === 'detailQty') syncStickyQtyFromDetail();
        if (wrap.getAttribute('data-auto-submit') === 'true' && input.form) {
          input.form.submit();
        }
      }
    });

    document.addEventListener('change', function (e) {
      var input = e.target && e.target.closest ? e.target.closest('.shop-stepper input[type="number"]') : null;
      if (!input) return;
      clampStepperInput(input, true);
      var wrap = input.closest('.shop-stepper');
      if (wrap && wrap.getAttribute('data-auto-submit') === 'true' && input.form) {
        input.form.submit();
      }
    });

    var detailQtyInput = document.getElementById('detailQty');
    if (detailQtyInput) {
      detailQtyInput.addEventListener('input', syncStickyQtyFromDetail);
      syncStickyQtyFromDetail();
    }
    var stickyForm = document.getElementById('stickyBuyNowForm');
    if (stickyForm) {
      stickyForm.addEventListener('submit', syncStickyQtyFromDetail);
    }
  }

  function initWarrantySampleFill() {
    document.addEventListener('click', function (e) {
      var prefillBtn = e.target.closest('.js-warranty-prefill-ticket');
      if (prefillBtn) {
        var ticketOrder = document.getElementById('ticketOrderCode');
        var ticketProd = document.getElementById('ticketProductId');
        var ticketPhone = document.getElementById('customerPhone');
        var ticketType = document.getElementById('serviceType');
        var issueEl2 = document.getElementById('issueDescription');
        var orderCode = prefillBtn.getAttribute('data-order') || '';
        var phoneVal = prefillBtn.getAttribute('data-phone') || '';
        var pidVal = prefillBtn.getAttribute('data-pid') || '';
        var pnameVal = prefillBtn.getAttribute('data-pname') || '';
        if (ticketOrder && orderCode) ticketOrder.value = orderCode.toUpperCase();
        if (ticketPhone && phoneVal) {
          ticketPhone.value = phoneVal;
          ticketPhone.dispatchEvent(new Event('input'));
        }
        if (ticketType) ticketType.value = 'WARRANTY';
        if (ticketProd && pidVal) ticketProd.value = pidVal;
        if (issueEl2) {
          if (!issueEl2.value.trim() && pnameVal) {
            issueEl2.value = 'Yêu cầu kiểm tra bảo hành chính hãng cho thiết bị ' + pnameVal + ' thuộc đơn ' + orderCode + '.';
          }
          issueEl2.scrollIntoView({ behavior: 'smooth', block: 'center' });
          setTimeout(function () { issueEl2.focus(); }, 320);
        }
        showShopToast('success', 'Đã điền sẵn thông tin thiết bị vào phiếu bảo hành!');
        return;
      }

      var tplBtn = e.target.closest('.js-warranty-tpl');
      if (tplBtn) {
        var issueEl = document.getElementById('issueDescription');
        if (issueEl) {
          issueEl.value = tplBtn.getAttribute('data-text') || '';
          issueEl.focus();
          showShopToast('success', 'Đã điền nhanh nội dung yêu cầu hỗ trợ!');
        }
        return;
      }

      var chip = e.target.closest('.js-fill-warranty-sample');
      if (!chip) return;
      var orderInput = document.getElementById('lookupOrderCode');
      var phoneInput = document.getElementById('lookupPhone');
      if (orderInput) orderInput.value = chip.getAttribute('data-order') || 'DH-20261120-1001';
      if (phoneInput) phoneInput.value = chip.getAttribute('data-phone') || '0909123456';
      if (orderInput && orderInput.form) {
        orderInput.form.submit();
      }
    });

    var wForm = document.getElementById('shopWarrantyTicketForm');
    var wPhone = document.getElementById('customerPhone');
    var wFb = document.getElementById('warrantyPhoneFeedback');
    var wSubmit = document.getElementById('btnWarrantySubmit');
    function validateWarrantyPhone() {
      if (!wPhone || !wFb) return true;
      var digits = (wPhone.value || '').replace(/\s+/g, '');
      if (!digits) { wFb.textContent = ''; return true; }
      var ok = /^0(3|5|7|8|9)[0-9]{8}$/.test(digits);
      wFb.className = ok ? 'small mt-1 text-success fw-medium' : 'small mt-1 text-danger';
      wFb.textContent = ok ? '✓ Số điện thoại hợp lệ.' : 'Nhập SĐT Việt Nam 10 chữ số (03/05/07/08/09).';
      return ok;
    }
    if (wPhone) {
      wPhone.addEventListener('input', validateWarrantyPhone);
      wPhone.addEventListener('blur', validateWarrantyPhone);
      validateWarrantyPhone();
    }
    if (wForm) {
      wForm.addEventListener('submit', function (e) {
        if (!validateWarrantyPhone()) {
          e.preventDefault();
          if (wPhone) wPhone.focus();
          showShopToast('error', 'Vui lòng kiểm tra lại số điện thoại liên hệ.');
          return;
        }
        if (wSubmit) {
          wSubmit.disabled = true;
          wSubmit.textContent = 'Đang gửi phiếu bảo hành...';
        }
      });
      window.addEventListener('pageshow', function () {
        if (wSubmit) {
          wSubmit.disabled = false;
          wSubmit.textContent = 'Gửi phiếu yêu cầu dịch vụ';
        }
      });
    }
  }

  function initCheckoutPaymentToggle() {
    var radios = document.querySelectorAll('input[name="paymentMethod"]');
    var qrHint = document.getElementById('checkoutQrPreview');
    var instBox = document.getElementById('checkoutInstallmentBox');
    var instRadio = document.getElementById('radioPayInstallment');
    var instOption = document.getElementById('payOptionInstallment');
    var instMonthlyEl = document.getElementById('checkoutInstallmentMonthly');
    if (!radios.length || !qrHint) return;

    var curTotal = instBox ? Number(instBox.getAttribute('data-order-total') || 0) : 0;

    function updateInstallmentMonthly() {
      if (!instBox || !instMonthlyEl) return;
      var activeTerm = instBox.querySelector('input[name="installmentMonths"]:checked');
      var months = activeTerm ? Number(activeTerm.value || 6) : 6;
      instBox.querySelectorAll('.js-co-inst-term').forEach(function (lbl) {
        var r = lbl.querySelector('input[type="radio"]');
        lbl.classList.toggle('is-active', Boolean(r && r.checked));
      });
      instMonthlyEl.textContent = formatVnd(Math.round(curTotal / Math.max(1, months))) + ' / tháng';
    }

    function sync() {
      var selected = document.querySelector('input[name="paymentMethod"]:checked');
      var val = selected ? selected.value : 'COD';
      qrHint.classList.toggle('d-none', val !== 'VIETQR');
      if (instBox) {
        instBox.classList.toggle('d-none', val !== 'INSTALLMENT');
        if (val === 'INSTALLMENT') updateInstallmentMonthly();
      }
    }

    window.shopSyncCheckoutInstallment = function (newTotal) {
      curTotal = Math.max(0, Number(newTotal || 0));
      var eligible = curTotal >= 3000000;
      if (instRadio) {
        instRadio.disabled = !eligible;
        if (!eligible && instRadio.checked) {
          var codRadio = document.querySelector('input[name="paymentMethod"][value="COD"]');
          if (codRadio) codRadio.checked = true;
        }
      }
      if (instOption) instOption.classList.toggle('opacity-75', !eligible);
      updateInstallmentMonthly();
      sync();
    };

    radios.forEach(function (r) { r.addEventListener('change', sync); });
    if (instBox) {
      instBox.querySelectorAll('input[name="installmentMonths"]').forEach(function (r) {
        r.addEventListener('change', updateInstallmentMonthly);
      });
    }
    updateInstallmentMonthly();
    sync();
  }

  function initShopAiAdvisor() {
    var fab = document.getElementById('shopAiFab');
    var navTrigger = document.getElementById('shopAiNavBtn');
    var drawer = document.getElementById('shopAiDrawer');
    var closeBtn = document.getElementById('shopAiClose');
    var form = document.getElementById('shopAiForm');
    var input = document.getElementById('shopAiInput');
    var messagesEl = document.getElementById('shopAiMessages');
    var sendBtn = document.getElementById('shopAiSendBtn');

    if (!drawer || !form || !input || !messagesEl) return;

    function toggleDrawer(forceState) {
      var willOpen = typeof forceState === 'boolean' ? forceState : !drawer.classList.contains('is-open');
      drawer.classList.toggle('is-open', willOpen);
      if (willOpen) {
        window.setTimeout(function () { input.focus(); }, 60);
      }
    }

    if (fab) fab.addEventListener('click', function () { toggleDrawer(); });
    if (navTrigger) navTrigger.addEventListener('click', function () { toggleDrawer(true); });
    if (closeBtn) closeBtn.addEventListener('click', function () { toggleDrawer(false); });

    function formatAiRichHtml(raw) {
      var safe = escapeHtml(raw || '');
      // Highlight uppercase voucher codes (e.g. WELCOME500K, APPLE10, FREESHIP100, PHUKIEN100K)
      function formatInline(str) {
        return str
          .replace(/\*\*([A-Z0-9]{5,18})\*\*/g, function (_, code) {
            if (/[A-Z]/.test(code) && /[0-9]/.test(code)) {
              return '<button type="button" class="shop-ai-code-pill js-copy-voucher" data-voucher-code="' + code + '" title="Nhấn để sao chép mã">' + code + '</button>';
            }
            return '<strong>' + code + '</strong>';
          })
          .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
          .replace(/`([^`]+)`/g, '<code class="shop-mono">$1</code>');
      }

      var lines = safe.split(/\r?\n/);
      var html = [];
      var listType = null;

      function closeList() {
        if (listType) {
          html.push('</' + listType + '>');
          listType = null;
        }
      }

      lines.forEach(function (rawLine) {
        var line = rawLine.trim();
        if (!line) {
          closeList();
          return;
        }
        var olMatch = line.match(/^\d+\.\s+(.+)$/);
        var ulMatch = line.match(/^[-*•]\s+(.+)$/);
        if (olMatch) {
          if (listType !== 'ol') { closeList(); html.push('<ol>'); listType = 'ol'; }
          html.push('<li>' + formatInline(olMatch[1]) + '</li>');
        } else if (ulMatch) {
          if (listType !== 'ul') { closeList(); html.push('<ul>'); listType = 'ul'; }
          html.push('<li>' + formatInline(ulMatch[1]) + '</li>');
        } else {
          closeList();
          html.push('<p>' + formatInline(line) + '</p>');
        }
      });
      closeList();
      return html.join('');
    }

    function appendBubble(text, isUser, isTyping) {
      var div = document.createElement('div');
      div.className = 'shop-ai-msg ' + (isUser ? 'is-user' : 'is-bot');
      if (isTyping) {
        div.innerHTML = '<div class="shop-ai-typing" aria-label="Đang suy nghĩ"><span></span><span></span><span></span></div>';
      } else if (isUser) {
        div.textContent = text;
      } else {
        div.innerHTML = formatAiRichHtml(text);
      }
      messagesEl.appendChild(div);
      messagesEl.scrollTop = messagesEl.scrollHeight;
      return div;
    }

    var resetBtn = document.getElementById('shopAiReset');
    if (resetBtn) {
      resetBtn.addEventListener('click', function () {
        messagesEl.innerHTML = '';
        appendBubble('Xin chào! Tôi có thể tư vấn chọn **iPhone**, **iPad**, **MacBook** theo ngân sách, cung cấp mã Voucher đang mở và giải đáp chính sách bảo hành cho bạn.', false, false);
      });
    }

    function sendQuestion(q) {
      if (!q) return;
      appendBubble(q, true, false);
      input.value = '';
      if (sendBtn) sendBtn.disabled = true;
      var pending = appendBubble('', false, true);

      fetch('/api/shop/ai/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
        body: JSON.stringify({ message: q })
      })
        .then(function (res) {
          return res.json().then(function (payload) { return { ok: res.ok, payload: payload }; });
        })
        .then(function (res) {
          if (res.ok && res.payload && res.payload.success && res.payload.data && res.payload.data.answer) {
            pending.innerHTML = formatAiRichHtml(res.payload.data.answer);
          } else {
            pending.innerHTML = formatAiRichHtml((res.payload && res.payload.message) || 'Hiện chưa thể kết nối trợ lý tư vấn.');
          }
        })
        .catch(function () {
          pending.innerHTML = formatAiRichHtml('Không thể kết nối máy chủ trợ lý tư vấn.');
        })
        .finally(function () {
          if (sendBtn) sendBtn.disabled = false;
          messagesEl.scrollTop = messagesEl.scrollHeight;
        });
    }

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      sendQuestion(input.value.trim());
    });

    drawer.querySelectorAll('[data-shop-prompt]').forEach(function (chip) {
      chip.addEventListener('click', function () {
        sendQuestion(chip.getAttribute('data-shop-prompt') || '');
      });
    });
  }

  function initQrFallback() {
    var qrImg = document.getElementById('vietQrImg');
    var fallback = document.getElementById('vietQrFallback');
    if (!qrImg || !fallback) return;
    qrImg.addEventListener('error', function () {
      qrImg.classList.add('d-none');
      fallback.classList.remove('d-none');
    });
  }

  // 10. Sao chép nhanh STK / Số tiền / Nội dung CK / Mã đơn + Lọc đơn hàng trực tiếp
  function initGenericCopyAndOrderFilters() {
    document.addEventListener('click', function (e) {
      var fillCheckout = e.target.closest('.js-fill-checkout-sample');
      if (fillCheckout) {
        var phoneEl = document.getElementById('receiverPhone');
        var addrEl = document.getElementById('shippingAddress');
        var noteEl = document.getElementById('orderNote');
        var shipModeBtn = document.querySelector('.js-checkout-delivery[data-delivery-type="ship"]');
        if (shipModeBtn && !shipModeBtn.classList.contains('is-active')) shipModeBtn.click();
        if (phoneEl) {
          phoneEl.value = fillCheckout.getAttribute('data-phone') || '0909123456';
          phoneEl.dispatchEvent(new Event('input'));
        }
        if (addrEl) addrEl.value = fillCheckout.getAttribute('data-address') || '141 Chiến Thắng, Hà Nội';
        if (noteEl) noteEl.value = fillCheckout.getAttribute('data-note') || '';
        showShopToast('success', 'Đã điền nhanh thông tin giao hàng mẫu!');
        return;
      }

      var shareBtn = e.target.closest('.js-share-product');
      if (shareBtn) {
        var prodTitle = shareBtn.getAttribute('data-product-name') || document.title || 'Inventory Pro Store';
        var stEl = document.getElementById('detailSelectedStorage');
        var coEl = document.getElementById('detailSelectedColor');
        var variantTxt = [stEl ? stEl.value : '', coEl ? coEl.value : ''].filter(Boolean).join(' · ');
        var shareTitle = variantTxt ? (prodTitle + ' (' + variantTxt + ')') : prodTitle;
        var shareUrl = window.location.href;
        if (navigator.share) {
          navigator.share({ title: shareTitle, url: shareUrl }).catch(function () {});
        } else {
          if (navigator.clipboard && navigator.clipboard.writeText) {
            navigator.clipboard.writeText(shareUrl).catch(function () {});
          }
          showShopToast('success', 'Đã sao chép liên kết chia sẻ: ' + shareTitle);
        }
        return;
      }

      var btn = e.target.closest('.js-copy-text');
      if (!btn) return;
      var val = btn.getAttribute('data-copy-value') || '';
      var label = btn.getAttribute('data-copy-label') || 'thông tin';
      if (!val) return;

      var original = btn.getAttribute('data-orig-label') || btn.textContent;
      btn.setAttribute('data-orig-label', original);
      btn.classList.add('is-copied');
      btn.textContent = 'Đã chép ✓';
      window.setTimeout(function () {
        btn.classList.remove('is-copied');
        btn.textContent = original;
      }, 2000);

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(val).catch(function () {});
      }
      showShopToast('success', 'Đã sao chép ' + label + ': ' + val);
    });

    var orderTabs = document.querySelectorAll('.js-order-tab');
    var orderCards = document.querySelectorAll('.js-order-card');
    var orderSearch = document.getElementById('orderFilterSearch');
    var orderClearBtn = document.getElementById('orderFilterClearBtn');
    var orderResetBtn = document.getElementById('btnResetOrderFilter');
    var emptyFilterEl = document.getElementById('orderFilterEmpty');
    if (!orderCards.length) return;

    // Populate live per-tab order counts
    var counts = { ALL: orderCards.length, PENDING: 0, PROCESSING: 0, COMPLETED: 0, CANCELLED: 0 };
    orderCards.forEach(function (card) {
      var st = (card.getAttribute('data-order-status') || '').toUpperCase();
      if (st === 'PENDING') counts.PENDING++;
      else if (st === 'APPROVED' || st === 'SHIPPING') counts.PROCESSING++;
      else if (st === 'COMPLETED') counts.COMPLETED++;
      else if (st === 'CANCELLED') counts.CANCELLED++;
    });
    orderTabs.forEach(function (tab) {
      var key = tab.getAttribute('data-status') || 'ALL';
      var cnt = counts[key] != null ? counts[key] : 0;
      var baseLabel = tab.getAttribute('data-base-label') || tab.textContent.trim();
      tab.setAttribute('data-base-label', baseLabel);
      tab.innerHTML = escapeHtml(baseLabel) + ' <span class="shop-tab-count shop-num">' + cnt + '</span>';
    });

    var activeStatus = 'ALL';
    function selectOrderStatus(stKey) {
      activeStatus = stKey || 'ALL';
      orderTabs.forEach(function (t) { t.classList.toggle('is-active', (t.getAttribute('data-status') || 'ALL') === activeStatus); });
      applyOrderFilter();
    }

    function applyOrderFilter() {
      var q = orderSearch ? orderSearch.value.trim().toLowerCase() : '';
      if (orderClearBtn) orderClearBtn.classList.toggle('d-none', !q);
      var shown = 0;
      orderCards.forEach(function (card) {
        var st = (card.getAttribute('data-order-status') || '').toUpperCase();
        var itemNames = Array.prototype.map.call(card.querySelectorAll('.shop-ocard-item, .shop-order-item-row'), function (r) {
          return r.textContent || '';
        }).join(' ');
        var hay = ((card.getAttribute('data-order-search') || '') + ' ' + itemNames).toLowerCase();
        var matchStatus = activeStatus === 'ALL'
          || (activeStatus === 'PROCESSING' ? (st === 'APPROVED' || st === 'SHIPPING') : st === activeStatus);
        var matchSearch = !q || hay.indexOf(q) !== -1;
        var vis = matchStatus && matchSearch;
        card.classList.toggle('d-none', !vis);
        if (vis) shown++;
      });
      if (emptyFilterEl) emptyFilterEl.classList.toggle('d-none', shown > 0);
    }

    orderTabs.forEach(function (tab) {
      tab.addEventListener('click', function () {
        selectOrderStatus(tab.getAttribute('data-status') || 'ALL');
      });
    });

    document.querySelectorAll('.js-order-stat-jump').forEach(function (tile) {
      function jump() {
        var targetSt = tile.getAttribute('data-jump-status') || 'ALL';
        selectOrderStatus(targetSt);
        var filterBar = document.querySelector('.shop-filter-bar');
        if (filterBar) filterBar.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      }
      tile.addEventListener('click', jump);
      tile.addEventListener('keydown', function (ev) {
        if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); jump(); }
      });
    });

    if (orderSearch) {
      orderSearch.addEventListener('input', applyOrderFilter);
    }
    if (orderClearBtn && orderSearch) {
      orderClearBtn.addEventListener('click', function () {
        orderSearch.value = '';
        applyOrderFilter();
        orderSearch.focus();
      });
    }
    if (orderResetBtn) {
      orderResetBtn.addEventListener('click', function () {
        if (orderSearch) orderSearch.value = '';
        selectOrderStatus('ALL');
      });
    }
  }

  function initHeroSpotlight() {
    var root = document.getElementById('shopHeroShowcase');
    if (root) {
      var slides = Array.prototype.slice.call(root.querySelectorAll('.js-ti-slide'));
      var dots = Array.prototype.slice.call(root.querySelectorAll('.js-ti-dot'));
      var prevBtn = root.querySelector('.js-ti-prev');
      var nextBtn = root.querySelector('.js-ti-next');
      var specBar = document.getElementById('tiSpecBar');
      var specLabel = document.getElementById('tiSpecLabel');
      var specPrice = document.getElementById('tiSpecPrice');
      var specInst = document.getElementById('tiSpecInst');
      var specLink = document.getElementById('tiSpecLink');
      var toggle360Btn = document.getElementById('tiToggle360Btn');
      var toggle360Lbl = toggle360Btn ? toggle360Btn.querySelector('.js-ti-360-lbl') : null;
      var box360 = document.getElementById('ti360Container');

      var idx = 0;
      var autoTimer = null;
      var is360Open = false;
      var hero360Instance = null;
      var AUTO_MS = 4200;

      function slideMeta(slideEl) {
        if (!slideEl) return {};
        return {
          name: slideEl.getAttribute('data-hero-name') || slideEl.getAttribute('data-hero-label') || '',
          code: slideEl.getAttribute('data-hero-code') || '',
          category: slideEl.getAttribute('data-hero-cat') || '',
          glbUrl: slideEl.getAttribute('data-hero-glb') || '',
          poster: slideEl.getAttribute('data-hero-poster') || ''
        };
      }

      function updateSpecBar(slideEl) {
        if (!slideEl || !specBar) return;
        specBar.classList.add('is-swapping');
        window.setTimeout(function () {
          if (specLabel) specLabel.textContent = slideEl.getAttribute('data-hero-label') || '';
          if (specPrice) specPrice.textContent = slideEl.getAttribute('data-hero-price') || '';
          if (specInst) specInst.textContent = slideEl.getAttribute('data-hero-inst') || '';
          if (specLink) specLink.setAttribute('href', slideEl.getAttribute('data-hero-url') || '#catalogSection');
          specBar.classList.remove('is-swapping');
        }, 120);
      }

      function go(nextIdx) {
        if (!slides.length) return;
        idx = (nextIdx + slides.length) % slides.length;
        slides.forEach(function (s, i) {
          s.classList.toggle('is-active', i === idx);
        });
        dots.forEach(function (d, i) {
          d.classList.remove('is-active');
          if (i === idx) {
            void d.offsetWidth;
            d.classList.add('is-active');
          }
        });
        updateSpecBar(slides[idx]);
        if (is360Open && hero360Instance) {
          hero360Instance.setProduct(slideMeta(slides[idx]));
        }
      }

      function stopAuto() {
        if (autoTimer) {
          clearInterval(autoTimer);
          autoTimer = null;
        }
        root.classList.add('is-paused');
      }

      function restartAuto() {
        stopAuto();
        if (slides.length <= 1 || is360Open) return;
        root.classList.remove('is-paused');
        autoTimer = setInterval(function () {
          if (!document.hidden && !is360Open) {
            go(idx + 1);
          }
        }, AUTO_MS);
      }

      if (toggle360Btn && box360) {
        toggle360Btn.addEventListener('click', function () {
          is360Open = !is360Open;
          toggle360Btn.classList.toggle('is-active', is360Open);
          toggle360Btn.setAttribute('aria-pressed', is360Open ? 'true' : 'false');
          if (toggle360Lbl) toggle360Lbl.textContent = is360Open ? 'Xem ảnh studio' : 'Xoay 3D 360°';
          box360.classList.toggle('d-none', !is360Open);
          if (is360Open) {
            stopAuto();
            if (!hero360Instance && window.Shop360Viewer) {
              hero360Instance = window.Shop360Viewer.mount(box360, slideMeta(slides[idx]));
            } else if (hero360Instance) {
              hero360Instance.setProduct(slideMeta(slides[idx]));
              hero360Instance.resize();
            }
          } else {
            restartAuto();
          }
        });
      }

      if (slides.length > 1) {
        if (prevBtn) {
          prevBtn.addEventListener('click', function () {
            go(idx - 1);
            restartAuto();
          });
        }
        if (nextBtn) {
          nextBtn.addEventListener('click', function () {
            go(idx + 1);
            restartAuto();
          });
        }
        dots.forEach(function (d) {
          d.addEventListener('click', function () {
            var target = parseInt(d.getAttribute('data-slide-to') || '0', 10);
            if (!isNaN(target)) {
              go(target);
              restartAuto();
            }
          });
        });
        restartAuto();
      }
    }

    document.querySelectorAll('.js-open-ai-advisor').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var aiNav = document.getElementById('shopAiNavBtn');
        var aiFab = document.getElementById('shopAiFab');
        if (aiNav) aiNav.click();
        else if (aiFab) aiFab.click();
      });
    });
  }

  function initHoverImageLazyLoad() {
    // Graceful fallback if any product image fails to load
    var placeholderSvg = 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(
      '<svg xmlns="http://www.w3.org/2000/svg" width="240" height="240" viewBox="0 0 240 240">' +
        '<rect width="240" height="240" fill="#f1f5f9"/>' +
        '<g fill="none" stroke="#94a3b8" stroke-width="6" stroke-linecap="round" stroke-linejoin="round">' +
          '<rect x="74" y="42" width="92" height="156" rx="16"/>' +
          '<line x1="108" y1="176" x2="132" y2="176"/>' +
        '</g>' +
      '</svg>'
    );
    document.querySelectorAll('.shop-card img, .shop-order-thumb, .shop-minicart-thumb, .shop-ocard-thumb, .shop-gallery-slide img').forEach(function (img) {
      img.addEventListener('error', function () {
        if (img.getAttribute('data-fb-applied') === '1') return;
        img.setAttribute('data-fb-applied', '1');
        if (img.classList.contains('shop-card-img-secondary')) {
          img.style.display = 'none';
          var card = img.closest('.shop-card');
          if (card) card.classList.remove('has-secondary-img');
          return;
        }
        img.src = placeholderSvg;
      });
    });
  }

  function initAnnouncementBar() {
    var bar = document.getElementById('shopAnnounceBar');
    var closeBtn = document.getElementById('shopAnnounceClose');
    if (!bar) return;
    try {
      if (sessionStorage.getItem('shop_announce_dismissed') === '1') {
        bar.classList.add('is-hidden');
        return;
      }
    } catch (e) {}
    if (closeBtn) {
      closeBtn.addEventListener('click', function () {
        bar.classList.add('is-hidden');
        try { sessionStorage.setItem('shop_announce_dismissed', '1'); } catch (e) {}
      });
    }
  }

  function initGridDensityToggle() {
    var grid = document.getElementById('shopProductGrid');
    var btns = document.querySelectorAll('.js-grid-density');
    if (!grid || !btns.length) return;

    function applyCols(cols) {
      var colsNum = String(cols) === '3' ? '3' : '4';
      grid.querySelectorAll('.js-grid-col').forEach(function (col) {
        col.classList.remove('col-xl-3', 'col-xl-4');
        col.classList.add(colsNum === '3' ? 'col-xl-4' : 'col-xl-3');
      });
      btns.forEach(function (b) {
        b.classList.toggle('is-active', b.getAttribute('data-cols') === colsNum);
      });
      try { localStorage.setItem('shop_grid_cols', colsNum); } catch (e) {}
    }

    try {
      var saved = localStorage.getItem('shop_grid_cols');
      if (saved === '3' || saved === '4') applyCols(saved);
    } catch (e) {}

    btns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        applyCols(btn.getAttribute('data-cols'));
      });
    });
  }

  function initTradeInCalculator() {
    var oldSel = document.getElementById('tradeInOldSelect');
    var newSel = document.getElementById('tradeInNewSelect');
    if (!oldSel || !newSel) return;

    var condBtns = document.querySelectorAll('.js-tradein-cond');
    var newPriceEl = document.getElementById('tiNewPrice');
    var oldValEl = document.getElementById('tiOldValue');
    var bonusEl = document.getElementById('tiBonusValue');
    var diffEl = document.getElementById('tiDiffPrice');
    var monthlyEl = document.getElementById('tiMonthlyHint');
    var targetLink = document.getElementById('tiTargetLink');
    var tiAddBtn = document.getElementById('tiAddCartBtn');
    var rate = 1.0;

    function recalc() {
      var oldOpt = oldSel.options[oldSel.selectedIndex];
      var newOpt = newSel.options[newSel.selectedIndex];
      if (!oldOpt || !newOpt) return;

      var baseOld = parseFloat(oldOpt.value || '0') || 0;
      var bonus = parseFloat(oldOpt.getAttribute('data-bonus') || '0') || 0;
      var newPrice = parseFloat(newOpt.value || '0') || 0;
      var estOld = Math.round((baseOld * rate) / 100000) * 100000;
      var diff = Math.max(0, newPrice - estOld - bonus);
      var monthly = Math.round(diff / 12);

      if (newPriceEl) newPriceEl.textContent = formatVnd(newPrice);
      if (oldValEl) oldValEl.textContent = '- ' + formatVnd(estOld);
      if (bonusEl) bonusEl.textContent = '- ' + formatVnd(bonus);
      if (diffEl) diffEl.textContent = formatVnd(diff);
      if (monthlyEl) {
        monthlyEl.textContent = diff > 0
          ? ('Hoặc trả góp 0% chỉ từ ' + formatVnd(monthly) + ' / tháng')
          : 'Đổi ngang hoặc nhận hoàn chênh lệch tại cửa hàng';
      }
      var pid = newOpt.getAttribute('data-product-id') || '';
      if (targetLink && pid) {
        targetLink.setAttribute('href', '/shop/product/' + pid);
      }
      if (tiAddBtn && pid) {
        tiAddBtn.setAttribute('data-product-id', pid);
      }
    }

    condBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        rate = parseFloat(btn.getAttribute('data-rate') || '1') || 1;
        condBtns.forEach(function (b) { b.classList.toggle('is-active', b === btn); });
        recalc();
      });
    });

    oldSel.addEventListener('change', recalc);
    newSel.addEventListener('change', recalc);
    recalc();
  }

  function initStickyProductBar() {
    var bar = document.getElementById('shopStickyBuyBar');
    var gallery = document.getElementById('shopDetailGallery');
    if (!bar || !gallery) return;

    function updateVisibility() {
      var rect = gallery.getBoundingClientRect();
      bar.classList.toggle('is-visible', rect.bottom < 40);
    }

    window.addEventListener('scroll', updateVisibility, { passive: true });
    updateVisibility();
  }

  function initMobileDockBindings() {
    var cartBadge = document.getElementById('shopCartBadge');
    var mirrors = document.querySelectorAll('.js-cart-badge-mirror');
    if (cartBadge && mirrors.length && typeof MutationObserver !== 'undefined') {
      var sync = function () {
        mirrors.forEach(function (m) { m.textContent = cartBadge.textContent; });
      };
      sync();
      new MutationObserver(sync).observe(cartBadge, { childList: true, characterData: true, subtree: true });
    }
    document.querySelectorAll('.js-open-cart-mobile').forEach(function (el) {
      el.addEventListener('click', function (ev) {
        var trigger = document.getElementById('shopCartTrigger');
        if (trigger) {
          ev.preventDefault();
          trigger.click();
        }
      });
    });
  }

  function initVariantSelectors() {
    // 1. Product Grid Card Color Swatches (Click to preview color photo & bind to Add Cart)
    document.addEventListener('click', function (e) {
      var swatch = e.target.closest('.js-card-color-swatch');
      if (!swatch) return;
      e.preventDefault();
      e.stopPropagation();

      var card = swatch.closest('.shop-card');
      if (!card) return;
      card.querySelectorAll('.js-card-color-swatch').forEach(function (s) {
        s.classList.toggle('is-active', s === swatch);
      });

      var colorName = swatch.getAttribute('data-color-name') || '';
      var colorImg = swatch.getAttribute('data-color-img') || '';
      var primaryImg = card.querySelector('.shop-card-img-primary');
      var secondaryImg = card.querySelector('.shop-card-img-secondary');
      if (primaryImg && colorImg) {
        primaryImg.src = colorImg;
      }
      if (secondaryImg) {
        var isDefault = swatch === card.querySelector('.js-card-color-swatch');
        card.classList.toggle('has-secondary-img', isDefault || !colorImg);
      }
      var addBtn = card.querySelector('.js-add-cart');
      if (addBtn && colorName) {
        addBtn.setAttribute('data-selected-color', colorName);
      }
    });

    // 2. Product Detail Page Full Storage + Color (with Preview Thumbnail) Configurator
    var cfg = document.getElementById('shopVariantConfigurator');
    if (!cfg) return;

    var priceEl = document.getElementById('shopDetailPrice');
    var instBox = document.getElementById('shopDetailInstallment');
    var storagePreview = document.getElementById('selectedStoragePreview');
    var colorPreview = document.getElementById('selectedColorPreview');
    var detailStorageInput = document.getElementById('detailSelectedStorage');
    var detailColorInput = document.getElementById('detailSelectedColor');
    var detailAddBtn = document.getElementById('detailAddCartBtn');
    var mainImg = document.getElementById('shopDetailMainImg');

    var stickyThumb = document.getElementById('stickyBuyThumb');
    var stickyVariant = document.getElementById('stickyBuyVariant');
    var stickyPrice = document.getElementById('stickyBuyPrice');
    var stickyMonthly = document.getElementById('stickyBuyMonthly');
    var stickyAddBtn = document.getElementById('stickyAddCartBtn');
    var stickyStorageInput = document.getElementById('stickySelectedStorage');
    var stickyColorInput = document.getElementById('stickySelectedColor');

    var curStorage = detailStorageInput ? detailStorageInput.value : '';
    var curColor = detailColorInput ? detailColorInput.value : '';
    var bundleVariantEl = document.getElementById('bundleMainVariant');
    var bundleThumbEl = document.getElementById('bundleMainThumb');
    var cfgSumText = document.getElementById('detailConfigSummaryText');
    var cfgSumPrice = document.getElementById('detailConfigSummaryPrice');

    function syncStickyVariantText() {
      var parts = [];
      if (curStorage) parts.push(curStorage);
      if (curColor) parts.push(curColor);
      var combined = parts.join(' · ');
      if (bundleVariantEl && combined) {
        bundleVariantEl.textContent = combined;
      }
      if (cfgSumText && combined) {
        cfgSumText.textContent = combined;
      }
      if (!stickyVariant) return;
      var suffix = '';
      var old = stickyVariant.textContent || '';
      var bhIdx = old.indexOf('BH ');
      if (bhIdx !== -1) suffix = ' · ' + old.slice(bhIdx);
      stickyVariant.textContent = combined + suffix;
    }

    cfg.querySelectorAll('.js-variant-storage').forEach(function (btn) {
      btn.addEventListener('click', function () {
        cfg.querySelectorAll('.js-variant-storage').forEach(function (b) {
          b.classList.toggle('is-active', b === btn);
        });
        curStorage = btn.getAttribute('data-storage') || '';
        var nextPrice = Number(btn.getAttribute('data-price') || 0);

        if (storagePreview) storagePreview.textContent = curStorage;
        if (detailStorageInput) detailStorageInput.value = curStorage;
        if (stickyStorageInput) stickyStorageInput.value = curStorage;
        if (detailAddBtn) detailAddBtn.setAttribute('data-selected-storage', curStorage);
        if (stickyAddBtn) stickyAddBtn.setAttribute('data-selected-storage', curStorage);

        if (nextPrice > 0) {
          if (priceEl) priceEl.textContent = formatVnd(nextPrice);
          if (cfgSumPrice) cfgSumPrice.textContent = formatVnd(nextPrice);
          if (stickyPrice) stickyPrice.textContent = formatVnd(nextPrice);
          if (stickyMonthly) stickyMonthly.textContent = 'Trả góp 0% · ' + formatVnd(nextPrice / 12) + '/tháng';
          if (instBox) {
            instBox.setAttribute('data-inst-price', String(nextPrice));
            var activeTerm = instBox.querySelector('.js-inst-term.is-active');
            var months = activeTerm ? Number(activeTerm.getAttribute('data-months') || 6) : 6;
            var monthlyEl = instBox.querySelector('.js-inst-monthly');
            if (monthlyEl) monthlyEl.textContent = formatVnd(nextPrice / Math.max(1, months)) + ' / tháng';
          }
        }
        syncStickyVariantText();
        document.dispatchEvent(new CustomEvent('shop:variantChanged', {
          detail: { storage: curStorage, color: curColor, price: nextPrice }
        }));
      });
    });

    cfg.querySelectorAll('.js-variant-color').forEach(function (btn) {
      btn.addEventListener('click', function () {
        cfg.querySelectorAll('.js-variant-color').forEach(function (b) {
          b.classList.toggle('is-active', b === btn);
        });
        curColor = btn.getAttribute('data-color') || '';
        var nextImg = btn.getAttribute('data-img') || '';

        if (colorPreview) colorPreview.textContent = curColor;
        if (detailColorInput) detailColorInput.value = curColor;
        if (stickyColorInput) stickyColorInput.value = curColor;
        if (detailAddBtn) detailAddBtn.setAttribute('data-selected-color', curColor);
        if (stickyAddBtn) stickyAddBtn.setAttribute('data-selected-color', curColor);

        if (nextImg) {
          if (typeof window.shopDetailGalleryShowImage === 'function') {
            window.shopDetailGalleryShowImage(nextImg);
          } else if (mainImg) {
            mainImg.src = nextImg;
          }
          if (stickyThumb) stickyThumb.src = nextImg;
          if (bundleThumbEl) bundleThumbEl.src = nextImg;
        }
        syncStickyVariantText();
        document.dispatchEvent(new CustomEvent('shop:variantChanged', {
          detail: { storage: curStorage, color: curColor, imgUrl: nextImg }
        }));
      });
    });
  }

  function initFlashDealTimer() {
    var hEl = document.getElementById('flashHours');
    var mEl = document.getElementById('flashMins');
    var sEl = document.getElementById('flashSecs');
    if (!hEl || !mEl || !sEl) return;

    var flashSection = document.getElementById('flashDealsSection');
    var configuredEndMs = flashSection ? Number(flashSection.getAttribute('data-flash-end') || 0) : 0;

    function pad(n) { return n < 10 ? '0' + n : String(n); }
    function tick() {
      var nowMs = Date.now();
      var targetMs;
      if (configuredEndMs > nowMs) {
        targetMs = configuredEndMs;
      } else {
        var now = new Date(nowMs);
        targetMs = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 23, 59, 59, 999).getTime();
      }
      var diff = Math.max(0, Math.floor((targetMs - nowMs) / 1000));
      var hrs = Math.floor(diff / 3600);
      var mins = Math.floor((diff % 3600) / 60);
      var secs = diff % 60;
      hEl.textContent = pad(hrs);
      mEl.textContent = pad(mins);
      sEl.textContent = pad(secs);
    }
    tick();
    setInterval(tick, 1000);
  }

  function initDeliveryEstimator() {
    var sel = document.getElementById('deliveryCitySelect');
    var etaEl = document.getElementById('deliveryEtaText');
    if (!sel || !etaEl) return;

    var weekdays = ['Chủ Nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy'];
    function formatDatePlus(days) {
      var d = new Date();
      d.setDate(d.getDate() + days);
      var dd = d.getDate() < 10 ? '0' + d.getDate() : String(d.getDate());
      var mm = (d.getMonth() + 1) < 10 ? '0' + (d.getMonth() + 1) : String(d.getMonth() + 1);
      return weekdays[d.getDay()] + ', ' + dd + '/' + mm;
    }

    var showroomEl = document.getElementById('deliveryShowroomText');
    var pdpMeta = document.getElementById('shopProductDetailMeta');
    var isLikeNew = Boolean(pdpMeta && pdpMeta.getAttribute('data-product-likenew') === 'true');
    try {
      var savedCity = localStorage.getItem('shop_delivery_city');
      if (savedCity && sel.querySelector('option[value="' + savedCity + '"]')) {
        sel.value = savedCity;
      }
    } catch (e) {}

    function updateEta() {
      var city = sel.value;
      try { localStorage.setItem('shop_delivery_city', city); } catch (e) {}
      if (city === 'hcm') {
        etaEl.textContent = 'Giao hỏa tốc 2H nội thành TP.HCM · Nhận ngay hôm nay';
        if (showroomEl) showroomEl.firstElementChild.textContent = isLikeNew
          ? '✓ Sẵn máy Like New 99% tại Showroom TP.HCM (68 Nguyễn Huệ, Quận 1) · Kiểm định 32 bước & chuyển iCloud miễn phí'
          : '✓ Sẵn máy tại Showroom TP.HCM (68 Nguyễn Huệ, Quận 1) · Mở seal & chuyển iCloud miễn phí';
      } else if (city === 'hn') {
        etaEl.textContent = 'Giao hỏa tốc 2H nội thành Hà Nội · Nhận ngay hôm nay';
        if (showroomEl) showroomEl.firstElementChild.textContent = isLikeNew
          ? '✓ Sẵn máy Like New 99% tại Showroom Hà Nội (141 Chiến Thắng, Thanh Trì) · Kiểm định 32 bước & chuyển iCloud miễn phí'
          : '✓ Sẵn máy tại Showroom Hà Nội (141 Chiến Thắng, Thanh Trì) · Mở seal & chuyển iCloud miễn phí';
      } else if (city === 'dn') {
        etaEl.textContent = 'Giao nhanh tiêu chuẩn Đà Nẵng · Dự kiến nhận vào ' + formatDatePlus(1);
        if (showroomEl) showroomEl.firstElementChild.textContent = isLikeNew
          ? '✓ Sẵn máy Like New 99% tại Showroom Đà Nẵng (125 Nguyễn Văn Linh, Hải Châu) · Đồng kiểm zin nguyên bản'
          : '✓ Sẵn máy tại Showroom Đà Nẵng (125 Nguyễn Văn Linh, Hải Châu) · Đồng kiểm nguyên seal';
      } else {
        etaEl.textContent = 'Giao toàn quốc đảm bảo · Dự kiến nhận vào ' + formatDatePlus(2);
        if (showroomEl) showroomEl.firstElementChild.textContent = isLikeNew
          ? '✓ Bảo hiểm hàng hóa 100% giá trị · Hỗ trợ đồng kiểm máy Like New 99% khi nhận'
          : '✓ Bảo hiểm hàng hóa 100% giá trị · Hỗ trợ đồng kiểm nguyên seal khi nhận';
      }
    }
    sel.addEventListener('change', updateEta);
    updateEta();
  }

  function initBundleCrossSell() {
    var sec = document.getElementById('shopBundleSection');
    if (!sec) return;

    var mainId = Number(sec.getAttribute('data-main-id') || 0);
    var checks = Array.prototype.slice.call(sec.querySelectorAll('.js-bundle-check'));
    var countEl = document.getElementById('bundleCountVal');
    var totalEl = document.getElementById('bundleTotalVal');
    var accSubEl = document.getElementById('bundleAccSubtotal');
    var mainPriceEl = document.getElementById('bundleMainPrice');
    var toggleAllBtn = document.getElementById('btnBundleToggleAll');
    var addBtn = document.getElementById('btnAddBundleCart');

    function getCurrentMainPrice() {
      var activeStorage = document.querySelector('#shopVariantConfigurator .js-variant-storage.is-active');
      if (activeStorage) {
        var p = Number(activeStorage.getAttribute('data-price') || 0);
        if (p > 0) return p;
      }
      return Number(sec.getAttribute('data-main-price') || 0);
    }

    function recalc() {
      var mainPrice = getCurrentMainPrice();
      if (mainPriceEl) mainPriceEl.textContent = formatVnd(mainPrice);
      var accTotal = 0;
      var accCount = 0;
      checks.forEach(function (cb) {
        var card = cb.closest('.shop-bundle-item');
        if (card) card.classList.toggle('is-checked', cb.checked);
        if (cb.checked) {
          accTotal += Number(cb.getAttribute('data-price') || 0);
          accCount++;
        }
      });
      var total = mainPrice + accTotal;
      var count = 1 + accCount;
      if (countEl) countEl.textContent = String(count);
      if (totalEl) totalEl.textContent = formatVnd(total);
      if (accSubEl) {
        accSubEl.textContent = accCount > 0
          ? ('Bao gồm ' + accCount + ' phụ kiện: +' + formatVnd(accTotal))
          : 'Chưa chọn phụ kiện đi kèm';
      }
      if (toggleAllBtn) {
        var allChecked = checks.length > 0 && accCount === checks.length;
        toggleAllBtn.textContent = allChecked ? 'Bỏ chọn phụ kiện' : 'Chọn tất cả phụ kiện';
      }
      if (addBtn && !addBtn.disabled) {
        addBtn.textContent = accCount > 0
          ? ('+ Thêm trọn gói (' + count + ' SP) vào giỏ')
          : '+ Thêm máy vào giỏ hàng';
      }
    }

    if (toggleAllBtn) {
      toggleAllBtn.addEventListener('click', function () {
        var allChecked = checks.every(function (cb) { return cb.checked; });
        checks.forEach(function (cb) { cb.checked = !allChecked; });
        recalc();
      });
    }

    checks.forEach(function (cb) { cb.addEventListener('change', recalc); });
    document.addEventListener('shop:variantChanged', recalc);
    recalc();

    if (addBtn) {
      addBtn.addEventListener('click', function () {
        var detailStorage = document.getElementById('detailSelectedStorage');
        var detailColor = document.getElementById('detailSelectedColor');
        var queue = [{
          productId: mainId,
          qty: 1,
          selectedStorage: detailStorage ? detailStorage.value : '',
          selectedColor: detailColor ? detailColor.value : ''
        }];
        checks.forEach(function (cb) {
          if (cb.checked) {
            var pid = Number(cb.getAttribute('data-pid') || 0);
            if (pid) queue.push({ productId: pid, qty: 1 });
          }
        });

        var oldText = addBtn.textContent;
        addBtn.disabled = true;
        addBtn.textContent = 'Đang thêm gói...';

        var lastData = null;
        var addedCount = 0;
        var failedMsgs = [];
        queue.reduce(function (p, item) {
          return p.then(function () {
            return fetch('/api/shop/cart/add', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
              body: JSON.stringify(item)
            })
              .then(function (r) { return r.json().then(function (b) { return { ok: r.ok, body: b }; }); })
              .then(function (res) {
                if (res.ok && res.body && res.body.success) {
                  addedCount++;
                  if (res.body.data) lastData = res.body.data;
                } else {
                  failedMsgs.push((res.body && res.body.message) || 'Có sản phẩm không đủ tồn kho.');
                }
              });
          });
        }, Promise.resolve())
          .then(function () {
            if (lastData) {
              updateCartBadge(lastData.totalQty, true);
              renderMiniCartPayload(lastData);
            }
            if (addedCount > 0 && failedMsgs.length === 0) {
              showShopToast('success', 'Đã thêm trọn gói ' + addedCount + ' sản phẩm vào giỏ hàng!');
            } else if (addedCount > 0 && failedMsgs.length > 0) {
              showShopToast('error', 'Đã thêm ' + addedCount + '/' + queue.length + ' SP. Lưu ý: ' + failedMsgs[0]);
            } else {
              showShopToast('error', failedMsgs[0] || 'Không thể thêm trọn gói sản phẩm.');
            }
            if (addedCount > 0) {
              var trigger = document.getElementById('shopCartTrigger');
              if (trigger) trigger.click();
            }
          })
          .catch(function () {
            showShopToast('error', 'Không thể thêm trọn gói sản phẩm.');
          })
          .finally(function () {
            addBtn.disabled = false;
            addBtn.textContent = oldText;
          });
      });
    }
  }

  function initScrollProgressBar() {
    var bar = document.getElementById('shopScrollProgress');
    if (!bar) return;
    function update() {
      var doc = document.documentElement;
      var max = Math.max(1, doc.scrollHeight - doc.clientHeight);
      var pct = Math.min(100, Math.max(0, (window.scrollY / max) * 100));
      bar.style.width = pct.toFixed(1) + '%';
    }
    window.addEventListener('scroll', update, { passive: true });
    update();
  }

  function initSmartProductFinder() {
    var openBtn = document.getElementById('shopFinderOpenBtn');
    var modal = document.getElementById('shopFinderModal');
    var submitBtn = document.getElementById('shopFinderSubmit');
    if (!openBtn || !modal) return;

    var state = { cat: '', price: '', sort: 'default' };

    openBtn.addEventListener('click', function () {
      openShopModal('shopFinderModal');
    });

    modal.addEventListener('click', function (e) {
      if (e.target === modal || e.target.closest('.js-close-modal')) {
        closeShopModal('shopFinderModal');
        return;
      }
      var catBtn = e.target.closest('.js-finder-cat');
      if (catBtn) {
        state.cat = catBtn.getAttribute('data-cat') || '';
        modal.querySelectorAll('.js-finder-cat').forEach(function (b) { b.classList.toggle('is-active', b === catBtn); });
        return;
      }
      var priceBtn = e.target.closest('.js-finder-price');
      if (priceBtn) {
        state.price = priceBtn.getAttribute('data-price') || '';
        modal.querySelectorAll('.js-finder-price').forEach(function (b) { b.classList.toggle('is-active', b === priceBtn); });
        return;
      }
      var sortBtn = e.target.closest('.js-finder-sort');
      if (sortBtn) {
        state.sort = sortBtn.getAttribute('data-sort') || 'default';
        modal.querySelectorAll('.js-finder-sort').forEach(function (b) { b.classList.toggle('is-active', b === sortBtn); });
      }
    });

    if (submitBtn) {
      submitBtn.addEventListener('click', function () {
        var params = new URLSearchParams();
        if (state.cat) params.set('categoryId', state.cat);
        if (state.price) params.set('priceRange', state.price);
        if (state.sort && state.sort !== 'default') params.set('sort', state.sort);
        var inStockEl = document.getElementById('finderInStockOnly');
        if (inStockEl && inStockEl.checked) params.set('inStockOnly', 'true');
        var q = params.toString();
        window.location.href = '/shop' + (q ? '?' + q : '') + '#catalogSection';
      });
    }
  }

  function initCheckoutExtras() {
    var modeBtns = document.querySelectorAll('.js-checkout-delivery');
    var showroomPicker = document.getElementById('checkoutShowroomPicker');
    var branchBtns = document.querySelectorAll('.js-showroom-branch');
    var vatToggle = document.getElementById('checkoutVatToggle');
    var vatFields = document.getElementById('checkoutVatFields');
    var noteEl = document.getElementById('orderNote');
    var phoneEl = document.getElementById('receiverPhone');
    var addrEl = document.getElementById('shippingAddress');
    var phoneFb = document.getElementById('checkoutPhoneFeedback');
    var submitBtn = document.getElementById('btnCheckoutSubmit');
    var selectedMode = 'Giao hỏa tốc 2H tận nơi';
    var deliveryType = 'ship';
    var savedHomeAddress = '';
    var LS_SHIP = 'inv_shop_last_shipping_v1';

    // Restore saved shipping phone & address cleanly if fields are blank
    try {
      var rawShip = localStorage.getItem(LS_SHIP);
      if (rawShip) {
        var saved = JSON.parse(rawShip);
        if (phoneEl && !phoneEl.value.trim() && saved.phone) phoneEl.value = saved.phone;
        if (addrEl && !addrEl.value.trim() && saved.address) addrEl.value = saved.address;
      }
    } catch (e) {}
    if (addrEl) savedHomeAddress = addrEl.value.trim();

    function validateVnPhone() {
      if (!phoneEl || !phoneFb) return true;
      var digits = (phoneEl.value || '').replace(/\s+/g, '');
      if (!digits) {
        phoneFb.textContent = '';
        return true;
      }
      var valid = /^0(3|5|7|8|9)[0-9]{8}$/.test(digits);
      if (valid) {
        phoneFb.className = 'small mt-1 text-success fw-medium';
        phoneFb.textContent = '✓ Số điện thoại hợp lệ.';
      } else {
        phoneFb.className = 'small mt-1 text-danger';
        phoneFb.textContent = 'Vui lòng nhập SĐT Việt Nam gồm 10 chữ số (bắt đầu bằng 03, 05, 07, 08, 09).';
      }
      return valid;
    }

    if (phoneEl) {
      phoneEl.addEventListener('input', validateVnPhone);
      phoneEl.addEventListener('blur', validateVnPhone);
      validateVnPhone();
    }

    modeBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        selectedMode = btn.getAttribute('data-mode') || selectedMode;
        var nextType = btn.getAttribute('data-delivery-type') || 'ship';
        modeBtns.forEach(function (b) { b.classList.toggle('is-active', b === btn); });
        if (nextType === 'showroom') {
          if (deliveryType !== 'showroom' && addrEl && addrEl.value.trim().indexOf('Showroom ') !== 0) {
            savedHomeAddress = addrEl.value.trim();
          }
          if (showroomPicker) showroomPicker.classList.remove('d-none');
          var activeBranch = document.querySelector('.js-showroom-branch.is-active') || branchBtns[0];
          if (activeBranch && addrEl) {
            addrEl.value = activeBranch.getAttribute('data-address') || '';
          }
        } else {
          if (showroomPicker) showroomPicker.classList.add('d-none');
          if (addrEl && addrEl.value.trim().indexOf('Showroom ') === 0) {
            addrEl.value = savedHomeAddress || '';
          }
        }
        deliveryType = nextType;
      });
    });

    branchBtns.forEach(function (b) {
      b.addEventListener('click', function () {
        branchBtns.forEach(function (x) { x.classList.toggle('is-active', x === b); });
        if (addrEl) addrEl.value = b.getAttribute('data-address') || '';
        showShopToast('success', 'Đã chọn địa chỉ ' + b.textContent.trim() + '.');
      });
    });

    if (vatToggle && vatFields) {
      vatToggle.addEventListener('change', function () {
        vatFields.classList.toggle('d-none', !vatToggle.checked);
      });
    }

    if (noteEl && noteEl.form) {
      var isSubmitting = false;
      var origSubmitHtml = submitBtn ? submitBtn.innerHTML : '';
      var nameEl = document.getElementById('receiverName');

      window.addEventListener('pageshow', function () {
        isSubmitting = false;
        if (submitBtn) {
          submitBtn.disabled = false;
          if (origSubmitHtml) submitBtn.innerHTML = origSubmitHtml;
        }
      });

      noteEl.form.addEventListener('submit', function (e) {
        if (isSubmitting) {
          e.preventDefault();
          return;
        }
        if (nameEl) {
          var nameVal = (nameEl.value || '').trim();
          nameEl.value = nameVal;
          if (nameVal.length < 2) {
            e.preventDefault();
            nameEl.focus();
            showShopToast('error', 'Vui lòng nhập họ và tên người nhận (tối thiểu 2 ký tự).');
            return;
          }
        }
        if (phoneEl) {
          var phoneVal = (phoneEl.value || '').replace(/\s+/g, '');
          phoneEl.value = phoneVal;
          if (!phoneVal || !validateVnPhone()) {
            e.preventDefault();
            phoneEl.focus();
            showShopToast('error', 'Vui lòng nhập đúng số điện thoại Việt Nam 10 chữ số trước khi đặt hàng.');
            return;
          }
        }
        if (addrEl) {
          var addrVal = (addrEl.value || '').trim();
          addrEl.value = addrVal;
          if (addrVal.length < 8) {
            e.preventDefault();
            addrEl.focus();
            showShopToast('error', 'Vui lòng nhập địa chỉ giao hàng chi tiết (tối thiểu 8 ký tự).');
            return;
          }
        }
        if (vatToggle && vatToggle.checked) {
          var vatNameEl = document.getElementById('vatCompanyName');
          var vatTaxEl = document.getElementById('vatTaxCode');
          var cnameVal = vatNameEl ? vatNameEl.value.trim() : '';
          var mstRaw = vatTaxEl ? vatTaxEl.value.trim() : '';
          var mstDigits = mstRaw.replace(/[^0-9]/g, '');
          if (cnameVal.length < 2) {
            e.preventDefault();
            if (vatNameEl) vatNameEl.focus();
            showShopToast('error', 'Vui lòng nhập đầy đủ Tên công ty khi yêu cầu xuất hóa đơn VAT.');
            return;
          }
          if (mstDigits.length !== 10 && mstDigits.length !== 13) {
            e.preventDefault();
            if (vatTaxEl) vatTaxEl.focus();
            showShopToast('error', 'Mã số thuế doanh nghiệp (MST) phải gồm 10 hoặc 13 chữ số.');
            return;
          }
          if (vatNameEl) vatNameEl.value = cnameVal;
          if (vatTaxEl) vatTaxEl.value = mstRaw;
        }
        isSubmitting = true;
        if (submitBtn) {
          submitBtn.disabled = true;
          submitBtn.innerHTML = '<span class="shop-btn-spinner" aria-hidden="true"></span><span>Đang tạo đơn hàng...</span>';
        }
        try {
          localStorage.setItem(LS_SHIP, JSON.stringify({
            phone: phoneEl ? phoneEl.value.trim() : '',
            address: (deliveryType === 'ship' && addrEl) ? addrEl.value.trim() : savedHomeAddress
          }));
        } catch (err) {}
        var tags = [];
        if (selectedMode) tags.push('[' + selectedMode + ']');
        if (vatToggle && vatToggle.checked) {
          var cname = (document.getElementById('vatCompanyName') || {}).value || '';
          var mst = (document.getElementById('vatTaxCode') || {}).value || '';
          if (cname.trim() || mst.trim()) {
            tags.push('[VAT: ' + cname.trim() + (mst.trim() ? ' - MST ' + mst.trim() : '') + ']');
          }
        }
        if (tags.length) {
          var prefix = tags.join(' ');
          if (noteEl.value.indexOf(prefix) === -1) {
            noteEl.value = noteEl.value.trim() ? (prefix + ' ' + noteEl.value.trim()) : prefix;
          }
        }
      });
    }
  }

  function initFooterNewsletter() {
    var form = document.getElementById('shopNewsletterForm');
    if (!form) return;
    form.addEventListener('submit', function (e) {
      e.preventDefault();
      var input = document.getElementById('shopNewsletterEmail');
      var email = input ? input.value.trim() : '';
      if (!email) return;
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText('WELCOME500K').catch(function () {});
      }
      showShopToast('success', 'Đăng ký thành công! Mã WELCOME500K đã được sao chép sẵn cho ' + email);
      if (input) input.value = '';
    });
  }

  function initHolidaySnow() {
    var canvas = document.getElementById('shopSnowCanvas');
    if (!canvas || !canvas.getContext) return;
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;

    var ctx = canvas.getContext('2d');
    var toggleBtn = document.getElementById('shopSnowToggle');
    var enabled = true;
    try {
      if (localStorage.getItem('shop_xmas_snow') === '0') enabled = false;
    } catch (e) {}

    // Pre-bake high-DPI offscreen snow sprites once for silky 60fps rendering
    function createOrbSprite(iceTint) {
      var sz = 32;
      var c = document.createElement('canvas');
      c.width = sz;
      c.height = sz;
      var g = c.getContext('2d');
      var cx = sz / 2;
      var grad = g.createRadialGradient(cx, cx, 1, cx, cx, cx - 2);
      if (iceTint) {
        grad.addColorStop(0, 'rgba(255, 255, 255, 0.98)');
        grad.addColorStop(0.42, 'rgba(186, 230, 253, 0.78)');
        grad.addColorStop(0.75, 'rgba(125, 211, 252, 0.24)');
        grad.addColorStop(1, 'rgba(125, 211, 252, 0)');
      } else {
        grad.addColorStop(0, 'rgba(255, 255, 255, 0.96)');
        grad.addColorStop(0.48, 'rgba(226, 238, 252, 0.72)');
        grad.addColorStop(0.8, 'rgba(148, 163, 184, 0.16)');
        grad.addColorStop(1, 'rgba(148, 163, 184, 0)');
      }
      g.fillStyle = grad;
      g.beginPath();
      g.arc(cx, cx, cx - 2, 0, Math.PI * 2);
      g.fill();
      return c;
    }

    function createCrystalSprite(variant) {
      var sz = 44;
      var c = document.createElement('canvas');
      c.width = sz;
      c.height = sz;
      var g = c.getContext('2d');
      var cx = sz / 2;
      var arm = 16;

      // Soft frosted halo behind crystal so it remains delicately visible on light & dark sections
      var halo = g.createRadialGradient(cx, cx, 1, cx, cx, cx - 2);
      halo.addColorStop(0, 'rgba(255, 255, 255, 0.55)');
      halo.addColorStop(0.55, 'rgba(186, 230, 253, 0.22)');
      halo.addColorStop(1, 'rgba(186, 230, 253, 0)');
      g.fillStyle = halo;
      g.beginPath();
      g.arc(cx, cx, cx - 2, 0, Math.PI * 2);
      g.fill();

      g.translate(cx, cx);
      g.lineCap = 'round';
      g.lineJoin = 'round';

      // Subtle cool shadow outline for contrast on white cards
      g.strokeStyle = 'rgba(100, 145, 195, 0.36)';
      g.lineWidth = 2.6;
      for (var k = 0; k < 6; k++) {
        g.save();
        g.rotate((k * Math.PI) / 3);
        g.beginPath();
        g.moveTo(0, 0);
        g.lineTo(0, -arm);
        g.moveTo(0, -arm * 0.56);
        g.lineTo(-4.4, -arm * 0.8);
        g.moveTo(0, -arm * 0.56);
        g.lineTo(4.4, -arm * 0.8);
        if (variant === 1) {
          g.moveTo(0, -arm * 0.3);
          g.lineTo(-3.2, -arm * 0.48);
          g.moveTo(0, -arm * 0.3);
          g.lineTo(3.2, -arm * 0.48);
        }
        g.stroke();
        g.restore();
      }

      // Crisp bright icy-white crystal core
      g.strokeStyle = variant === 1 ? 'rgba(240, 249, 255, 0.98)' : 'rgba(255, 255, 255, 0.98)';
      g.lineWidth = 1.45;
      for (var i = 0; i < 6; i++) {
        g.save();
        g.rotate((i * Math.PI) / 3);
        g.beginPath();
        g.moveTo(0, 0);
        g.lineTo(0, -arm);
        g.moveTo(0, -arm * 0.56);
        g.lineTo(-4.4, -arm * 0.8);
        g.moveTo(0, -arm * 0.56);
        g.lineTo(4.4, -arm * 0.8);
        if (variant === 1) {
          g.moveTo(0, -arm * 0.3);
          g.lineTo(-3.2, -arm * 0.48);
          g.moveTo(0, -arm * 0.3);
          g.lineTo(3.2, -arm * 0.48);
        }
        g.stroke();
        g.restore();
      }

      // Center diamond highlight
      g.fillStyle = '#FFFFFF';
      g.beginPath();
      g.arc(0, 0, 1.9, 0, Math.PI * 2);
      g.fill();
      return c;
    }

    var sprites = {
      orbWhite: createOrbSprite(false),
      orbIce: createOrbSprite(true),
      crystalA: createCrystalSprite(0),
      crystalB: createCrystalSprite(1)
    };

    var width = 0;
    var height = 0;
    var flakes = [];
    var rafId = null;
    var gustTime = 0;
    var pointerBreeze = 0;
    var targetBreeze = 0;

    function resize() {
      width = window.innerWidth;
      height = window.innerHeight;
      var dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function seedFlakes() {
      var isMobile = width < 768;
      var total = isMobile ? 34 : 68;
      flakes = [];
      for (var i = 0; i < total; i++) {
        // 3 depth layers: 0 = far mist (45%), 1 = mid ice glow (33%), 2 = foreground rotating 6-point crystal (22%)
        var roll = Math.random();
        var layer = roll < 0.45 ? 0 : (roll < 0.78 ? 1 : 2);
        var size = layer === 0
          ? (4.5 + Math.random() * 3.5)
          : (layer === 1 ? (7.5 + Math.random() * 5.0) : (12.5 + Math.random() * 7.5));
        var vy = layer === 0
          ? (0.35 + Math.random() * 0.4)
          : (layer === 1 ? (0.65 + Math.random() * 0.55) : (0.95 + Math.random() * 0.75));
        var sprite = layer === 2
          ? (i % 2 === 0 ? sprites.crystalA : sprites.crystalB)
          : (i % 3 === 0 ? sprites.orbIce : sprites.orbWhite);

        flakes.push({
          layer: layer,
          sprite: sprite,
          x: Math.random() * width,
          y: Math.random() * height,
          size: size,
          vy: vy,
          vx: (Math.random() - 0.5) * (layer === 2 ? 0.5 : 0.3),
          swayAmp: 0.25 + Math.random() * (layer === 2 ? 0.65 : 0.4),
          swaySpeed: 0.009 + Math.random() * 0.014,
          phase: Math.random() * Math.PI * 2,
          shimmerPhase: Math.random() * Math.PI * 2,
          rot: Math.random() * Math.PI * 2,
          rotSpeed: (Math.random() - 0.5) * (layer === 2 ? 0.024 : 0.008),
          alpha: layer === 0
            ? (0.32 + Math.random() * 0.26)
            : (layer === 1 ? (0.52 + Math.random() * 0.3) : (0.68 + Math.random() * 0.28))
        });
      }
    }

    function step() {
      if (!enabled || document.hidden) {
        rafId = null;
        return;
      }
      ctx.clearRect(0, 0, width, height);
      gustTime += 0.008;
      var windGust = Math.sin(gustTime) * 0.35 + Math.sin(gustTime * 0.43) * 0.22;
      pointerBreeze += (targetBreeze - pointerBreeze) * 0.04;
      targetBreeze *= 0.96;

      for (var i = 0; i < flakes.length; i++) {
        var f = flakes[i];
        var depthScale = f.layer === 0 ? 0.45 : (f.layer === 1 ? 0.8 : 1.25);
        f.phase += f.swaySpeed;
        f.shimmerPhase += 0.028;
        f.rot += f.rotSpeed;
        f.y += f.vy;
        f.x += f.vx + Math.sin(f.phase) * f.swayAmp + (windGust + pointerBreeze) * depthScale;

        var pad = f.size + 6;
        if (f.y > height + pad) {
          f.y = -pad;
          f.x = Math.random() * width;
        }
        if (f.x > width + pad) f.x = -pad;
        if (f.x < -pad) f.x = width + pad;

        // Soft fade near bottom edge + delicate crystalline twinkle
        var edgeFade = f.y > height - 70 ? Math.max(0, (height - f.y) / 70) : 1;
        var twinkle = 0.78 + 0.22 * Math.sin(f.shimmerPhase);
        var drawAlpha = Math.max(0.05, Math.min(1, f.alpha * twinkle * edgeFade));

        ctx.globalAlpha = drawAlpha;
        if (f.layer === 2) {
          ctx.save();
          ctx.translate(f.x, f.y);
          ctx.rotate(f.rot);
          ctx.drawImage(f.sprite, -f.size / 2, -f.size / 2, f.size, f.size);
          ctx.restore();
        } else {
          ctx.drawImage(f.sprite, f.x - f.size / 2, f.y - f.size / 2, f.size, f.size);
        }
      }
      ctx.globalAlpha = 1;
      rafId = window.requestAnimationFrame(step);
    }

    function syncState() {
      canvas.classList.toggle('is-off', !enabled);
      if (toggleBtn) toggleBtn.classList.toggle('is-on', enabled);
      var snowLbl = document.getElementById('shopSnowLabel');
      if (snowLbl) snowLbl.textContent = enabled ? 'Tuyết: Bật' : 'Tuyết: Tắt';
      if (enabled) {
        if (!rafId) rafId = window.requestAnimationFrame(step);
      } else {
        if (rafId) {
          window.cancelAnimationFrame(rafId);
          rafId = null;
        }
        ctx.clearRect(0, 0, width, height);
      }
    }

    resize();
    seedFlakes();
    syncState();

    window.addEventListener('resize', function () {
      resize();
      seedFlakes();
    });

    // Subtle wind breeze following horizontal mouse movement
    window.addEventListener('pointermove', function (e) {
      if (!enabled || width <= 0) return;
      var ratio = (e.clientX / width) - 0.5;
      targetBreeze = ratio * 0.9;
    }, { passive: true });

    document.addEventListener('visibilitychange', function () {
      if (!document.hidden && enabled && !rafId) {
        rafId = window.requestAnimationFrame(step);
      }
    });

    if (toggleBtn) {
      toggleBtn.addEventListener('click', function () {
        enabled = !enabled;
        try { localStorage.setItem('shop_xmas_snow', enabled ? '1' : '0'); } catch (e) {}
        syncState();
      });
    }
  }

  function initFlashSaleBuy() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.js-flash-buy');
      if (!btn || btn.disabled) return;
      e.preventDefault();
      e.stopPropagation();

      var pid = Number(btn.getAttribute('data-product-id') || 0);
      if (!pid) return;
      var card = btn.closest('.shop-flash-card');
      var oldLabel = btn.textContent;
      btn.disabled = true;
      btn.textContent = 'Đang giữ...';

      var selectedColor = '';
      var detailColorEl = document.getElementById('detailSelectedColor');
      var qvAddEl = btn.closest('#shopQuickViewModal') ? document.getElementById('qvAddCartBtn') : null;
      if (qvAddEl) selectedColor = qvAddEl.getAttribute('data-selected-color') || '';
      else if (detailColorEl) selectedColor = detailColorEl.value || '';

      fetch('/api/shop/flash-sale/buy', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
        body: JSON.stringify({ productId: pid, qty: 1, selectedColor: selectedColor })
      })
        .then(function (r) {
          return r.json().then(function (body) { return { ok: r.ok, body: body }; });
        })
        .then(function (res) {
          if (res.ok && res.body && res.body.success && res.body.data) {
            var d = res.body.data;
            if (d.cart) {
              updateCartBadge(d.cart.totalQty, true);
              renderMiniCartPayload(d.cart);
              closeShopModal('shopQuickViewModal');
              if (miniCartDrawer) {
                openSlideDrawer(miniCartDrawer);
              }
            }
            // Broadcast Flash Sale quota update across ALL cards & buttons for this productId on the page
            var matchedCards = document.querySelectorAll('.shop-flash-card[data-flash-pid="' + pid + '"]');
            var matchedBtns = document.querySelectorAll('.js-flash-buy[data-product-id="' + pid + '"]');
            var isSoldOut = Boolean(d.soldOut) || Number(d.remaining || 0) <= 0;
            var pct = isSoldOut ? 100 : Math.max(12, Number(d.soldPercent || 0));

            matchedCards.forEach(function (fc) {
              var barFill = fc.querySelector('.js-flash-bar-fill');
              var statusEl = fc.querySelector('.js-flash-status');
              var overlay = fc.querySelector('.js-flash-overlay');
              if (barFill) barFill.style.width = pct + '%';
              if (isSoldOut) {
                fc.classList.add('is-sold-out');
                if (overlay) overlay.classList.remove('d-none');
                if (statusEl) statusEl.innerHTML = '<span class="shop-flash-soldout-txt">Suất đã bán hết</span>';
              } else if (statusEl) {
                statusEl.innerHTML =
                  '<svg class="shop-flame-icon" xmlns="http://www.w3.org/2000/svg" width="11" height="11" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2c.5 2.5-1.5 4.2-1.5 6.5 0 1.3.9 2.2 2 2.2 1.5 0 2.5-1.4 2.5-3.2 2.5 1.8 4 4.4 4 7.3 0 4-3.1 7.2-7 7.2s-7-3.2-7-7.2c0-2.6 1.2-5 3.1-6.7-.1 1.1.4 2.1 1.2 2.6-.7-2.6.5-6.1 2.7-8.7z"/></svg>' +
                  '<span>Còn ' + Number(d.remaining) + '/' + Number(d.total) + ' suất</span>';
              }
            });

            if (isSoldOut) {
              matchedBtns.forEach(function (b) {
                b.disabled = true;
                b.textContent = 'Đã bán hết';
              });
              showShopToast('error', 'Số lượng Flash Sale của sản phẩm này đã bán hết!');
            } else {
              btn.disabled = false;
              btn.textContent = oldLabel;
              showShopToast('success', res.body.message || ('Đã giữ 1 suất Flash Sale! Còn ' + d.remaining + ' suất.'));
            }
          } else {
            var errMsg = (res.body && res.body.message) || 'Số lượng Flash Sale đã bán hết!';
            showShopToast('error', errMsg);
            if (errMsg.toLowerCase().indexOf('bán hết') !== -1 && card) {
              card.classList.add('is-sold-out');
              var ov = card.querySelector('.js-flash-overlay');
              var st = card.querySelector('.js-flash-status');
              var bf = card.querySelector('.js-flash-bar-fill');
              if (ov) ov.classList.remove('d-none');
              if (bf) bf.style.width = '100%';
              if (st) st.innerHTML = '<span class="shop-flash-soldout-txt">Suất đã bán hết</span>';
              btn.disabled = true;
              btn.textContent = 'Đã bán hết';
            } else {
              btn.disabled = false;
              btn.textContent = oldLabel;
            }
          }
        })
        .catch(function () {
          showShopToast('error', 'Không thể kết nối máy chủ Flash Sale.');
          btn.disabled = false;
          btn.textContent = oldLabel;
        });
    });
  }

  function refreshFlashHoldCountdowns() {
    var els = document.querySelectorAll('.js-flash-hold-countdown[data-expires-at]');
    if (!els.length) return;
    var now = Date.now();
    var anyJustExpired = false;
    els.forEach(function (el) {
      var exp = Number(el.getAttribute('data-expires-at') || 0);
      if (!exp) return;
      var remSec = Math.max(0, Math.floor((exp - now) / 1000));
      if (remSec <= 0) {
        if (!el.classList.contains('is-expired')) {
          el.classList.remove('is-urgent');
          el.classList.add('is-expired');
          el.textContent = 'Hết hạn giữ suất 15p';
          anyJustExpired = true;
        }
        return;
      }
      var mins = Math.floor(remSec / 60);
      var secs = remSec % 60;
      var mm = mins < 10 ? '0' + mins : String(mins);
      var ss = secs < 10 ? '0' + secs : String(secs);
      el.textContent = '\u23F3 Giữ suất Flash Sale: ' + mm + ':' + ss;
      el.classList.toggle('is-urgent', remSec <= 120);
    });
    if (anyJustExpired) {
      showShopToast('error', 'Suất giữ Flash Sale (tối đa 15 phút) đã hết hạn. Đang cập nhật lại giỏ hàng...');
      setTimeout(function () {
        if (window.location.pathname === '/cart' || window.location.pathname === '/checkout') {
          window.location.reload();
        } else {
          fetchAndRenderMiniCart();
        }
      }, 1400);
    }
  }

  function initFlashHoldCountdowns() {
    refreshFlashHoldCountdowns();
    setInterval(refreshFlashHoldCountdowns, 1000);
  }

  function initVoucherBannerModalAndAutofill() {
    // 1. Open crisp Voucher Banner Preview Modal on Storefront
    var modal = document.getElementById('shopVoucherPreviewModal');
    if (modal) {
      modal.addEventListener('click', function (e) {
        if (e.target === modal || e.target.closest('.js-close-modal')) {
          closeShopModal('shopVoucherPreviewModal');
        }
      });
      document.addEventListener('click', function (e) {
        var trigger = e.target.closest('.js-voucher-banner-open');
        if (!trigger) return;
        e.preventDefault();
        var code = trigger.getAttribute('data-code') || '';
        var banner = trigger.getAttribute('data-banner') || '';
        var name = trigger.getAttribute('data-name') || '';
        var cond = trigger.getAttribute('data-cond') || '';
        var rem = trigger.getAttribute('data-rem') || '';
        var end = trigger.getAttribute('data-end') || '';

        var elCode = document.getElementById('svpCodeTitle');
        var elImg = document.getElementById('svpBannerImg');
        var elDesc = document.getElementById('svpDesc');
        var elCond = document.getElementById('svpCond');
        var elRem = document.getElementById('svpRem');
        var elEnd = document.getElementById('svpEnd');
        var elCopy = document.getElementById('svpCopyBtn');

        if (elCode) elCode.textContent = code;
        if (elImg) elImg.src = banner;
        if (elDesc) elDesc.textContent = name;
        if (elCond) elCond.textContent = cond;
        if (elRem) elRem.textContent = 'Còn ' + rem + ' lượt';
        if (elEnd) elEnd.textContent = 'HSD: ' + end;
        if (elCopy) {
          elCopy.setAttribute('data-voucher-code', code);
          elCopy.textContent = 'Sao chép mã ' + code;
        }
        openShopModal('shopVoucherPreviewModal');
      });
    }

    // 2. Auto-prefill copied voucher code on Cart / Checkout if input is empty
    var vInput = document.getElementById('voucherCodeInput');
    if (vInput && !vInput.value.trim()) {
      try {
        var savedCode = sessionStorage.getItem('shop_last_voucher') || '';
        if (savedCode) {
          vInput.value = savedCode;
          var fb = document.getElementById('voucherFeedback');
          if (fb && !fb.textContent.trim()) {
            fb.className = 'small mt-2 fw-medium text-primary';
            fb.textContent = 'Đã điền sẵn mã ' + savedCode + ' bạn vừa sao chép — nhấn Áp dụng!';
          }
        }
      } catch (e) {}
    }
  }

  function initFlashOnlyGridFilter() {
    var flashBtn = document.getElementById('btnFilterFlashOnly');
    var grid = document.getElementById('shopProductGrid');
    var countEl = document.getElementById('shopVisibleCount');
    if (!flashBtn || !grid) return;

    var onlyFlash = false;
    var emptyEl = null;

    function ensureEmptyEl() {
      if (emptyEl) return emptyEl;
      emptyEl = document.createElement('div');
      emptyEl.id = 'flashFilterEmptyState';
      emptyEl.className = 'shop-empty-state my-3 d-none';
      emptyEl.innerHTML =
        '<div class="shop-empty-icon" aria-hidden="true">' +
          '<svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/></svg>' +
        '</div>' +
        '<div class="fw-bold text-dark mb-1">Không có sản phẩm Flash Sale trong danh mục này</div>' +
        '<p class="small text-muted mb-3">Thử bỏ bộ lọc nhanh để xem đầy đủ các thiết bị trong danh mục hiện tại.</p>' +
        '<button type="button" class="btn btn-primary btn-sm rounded-pill px-4 fw-semibold js-reset-flash-filter">Hiện lại tất cả sản phẩm</button>';
      if (grid.parentNode) {
        grid.parentNode.insertBefore(emptyEl, grid.nextSibling);
      }
      var resetBtn = emptyEl.querySelector('.js-reset-flash-filter');
      if (resetBtn) {
        resetBtn.addEventListener('click', function () {
          onlyFlash = false;
          flashBtn.classList.remove('is-active');
          applyGridQuickFilters(false);
        });
      }
      return emptyEl;
    }

    function applyGridQuickFilters(notify) {
      var cols = grid.querySelectorAll('.js-grid-col');
      var visible = 0;
      cols.forEach(function (col) {
        var card = col.querySelector('[data-product-json-id]');
        var fp = card ? Number(card.getAttribute('data-product-flash-price') || 0) : 0;
        var show = !onlyFlash || fp > 0;
        col.classList.toggle('d-none', !show);
        if (show) visible++;
      });
      if (countEl) countEl.textContent = String(visible);
      var emptyBox = ensureEmptyEl();
      emptyBox.classList.toggle('d-none', visible > 0);
      if (notify) {
        if (visible > 0) {
          showShopToast('success', 'Đang lọc ' + visible + ' thiết bị Flash Sale Giờ Vàng!');
        } else {
          showShopToast('info', 'Không có thiết bị Flash Sale nào trong danh mục hiện tại.');
        }
      }
    }

    flashBtn.addEventListener('click', function () {
      onlyFlash = !onlyFlash;
      flashBtn.classList.toggle('is-active', onlyFlash);
      applyGridQuickFilters(onlyFlash);
    });
  }

  function initFlashSaleLivePolling() {
    var hasFlashCards = document.querySelectorAll('.shop-flash-card[data-flash-pid]').length > 0;
    if (!hasFlashCards) return;

    var flashPollInFlight = false;
    function syncAllFlashQuota() {
      if (document.hidden || flashPollInFlight) return;
      flashPollInFlight = true;
      safeFetchJson('/api/shop/flash-sale/status', { headers: { 'Accept': 'application/json' } })
        .then(function (res) {
          var payload = res.body;
          if (!res.ok || !payload || !payload.success || !Array.isArray(payload.data)) return;
          payload.data.forEach(function (d) {
            var pid = Number(d.productId || 0);
            if (!pid) return;
            var isSoldOut = Boolean(d.soldOut) || Number(d.remaining || 0) <= 0;
            var pct = isSoldOut ? 100 : Math.max(12, Number(d.soldPercent || 0));
            document.querySelectorAll('.shop-flash-card[data-flash-pid="' + pid + '"]').forEach(function (fc) {
              var barFill = fc.querySelector('.js-flash-bar-fill');
              var statusEl = fc.querySelector('.js-flash-status');
              var overlay = fc.querySelector('.js-flash-overlay');
              if (barFill) barFill.style.width = pct + '%';
              fc.classList.toggle('is-sold-out', isSoldOut);
              if (overlay) overlay.classList.toggle('d-none', !isSoldOut);
              if (statusEl) {
                if (isSoldOut) {
                  statusEl.innerHTML = '<span class="shop-flash-soldout-txt">Suất đã bán hết</span>';
                } else {
                  statusEl.innerHTML =
                    '<svg class="shop-flame-icon" xmlns="http://www.w3.org/2000/svg" width="11" height="11" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2c.5 2.5-1.5 4.2-1.5 6.5 0 1.3.9 2.2 2 2.2 1.5 0 2.5-1.4 2.5-3.2 2.5 1.8 4 4.4 4 7.3 0 4-3.1 7.2-7 7.2s-7-3.2-7-7.2c0-2.6 1.2-5 3.1-6.7-.1 1.1.4 2.1 1.2 2.6-.7-2.6.5-6.1 2.7-8.7z"/></svg>' +
                    '<span>Còn ' + Number(d.remaining) + '/' + Number(d.total) + ' suất</span>';
                }
              }
            });
            document.querySelectorAll('.js-flash-buy[data-product-id="' + pid + '"]').forEach(function (b) {
              if (isSoldOut) {
                b.disabled = true;
                b.textContent = 'Đã bán hết';
              } else if (b.disabled && b.textContent.indexOf('hết') !== -1) {
                b.disabled = false;
                b.textContent = '⚡ Mua ngay';
              }
            });
          });
        })
        .catch(function () {})
        .finally(function () {
          flashPollInFlight = false;
        });
    }

    setInterval(syncAllFlashQuota, 20000);
  }

  function initSideBanners() {
    var leftBanner = document.getElementById('shopSideBannerLeft');
    var rightBanner = document.getElementById('shopSideBannerRight');
    if (!leftBanner && !rightBanner) return;

    var scope = (leftBanner && leftBanner.getAttribute('data-banner-scope'))
      || (rightBanner && rightBanner.getAttribute('data-banner-scope'))
      || 'guest';

    // Nếu người dùng vừa đăng nhập phiên mới (scope thay đổi) -> tự động mở lại cả 2 banner
    try {
      var prevScope = sessionStorage.getItem('shop_side_banner_scope');
      if (prevScope !== scope) {
        sessionStorage.removeItem('shop_side_banner_left');
        sessionStorage.removeItem('shop_side_banner_right');
        sessionStorage.setItem('shop_side_banner_scope', scope);
      }
    } catch (e) {}

    ['left', 'right'].forEach(function (side) {
      var el = side === 'left' ? leftBanner : rightBanner;
      if (!el) return;
      try {
        if (sessionStorage.getItem('shop_side_banner_' + side) === scope) {
          el.classList.add('is-dismissed');
        }
      } catch (e) {}
    });

    document.querySelectorAll('.js-side-banner-close').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var side = btn.getAttribute('data-side');
        var banner = btn.closest('.shop-side-banner');
        if (banner) banner.classList.add('is-dismissed');
        try {
          sessionStorage.setItem('shop_side_banner_scope', scope);
          sessionStorage.setItem('shop_side_banner_' + side, scope);
        } catch (e) {}
      });
    });
  }

  function initCustomerNotifications() {
    var wrap = document.getElementById('shopNotifWrap');
    var trigger = document.getElementById('shopNotifTrigger');
    var dropdown = document.getElementById('shopNotifDropdown');
    var badge = document.getElementById('shopNotifBadge');
    var listEl = document.getElementById('shopNotifList');
    var markAllBtn = document.getElementById('shopNotifMarkAll');
    var unreadPill = document.getElementById('shopNotifUnreadPill');
    var tabUnreadCount = document.getElementById('shopNotifTabUnreadCount');
    var filterTabs = dropdown ? dropdown.querySelectorAll('.js-notif-tab') : [];
    var tierChip = document.getElementById('shopHeaderTierChip');
    if (!wrap || !trigger || !dropdown || !listEl) return;

    var LS_READ_NOTIFS = 'shop_notif_read_ids_v1';
    var loadedItems = [];
    var activeFilter = 'all';

    function getReadSet() {
      var arr = readStore(LS_READ_NOTIFS);
      var set = {};
      arr.forEach(function (id) { set[String(id)] = true; });
      return set;
    }

    function saveReadIds(ids) {
      var uniq = [];
      var seen = {};
      ids.forEach(function (id) {
        var k = String(id);
        if (!seen[k]) {
          seen[k] = true;
          uniq.push(k);
        }
      });
      writeStore(LS_READ_NOTIFS, uniq.slice(-100));
    }

    function resolveNotifVisual(it) {
      var type = String(it.type || 'warning');
      var badgeTxt = String(it.badge || '').toLowerCase();
      if (type === 'invoice' && badgeTxt.indexOf('hóa đơn') !== -1) {
        return {
          cls: 'is-invoice',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z"/><path d="m9 12 2 2 4-4"/></svg>'
        };
      }
      if (type === 'invoice') {
        return {
          cls: 'is-invoice',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><path d="m9 11 3 3L22 4"/></svg>'
        };
      }
      if (type === 'shipping' && badgeTxt.indexOf('giao') !== -1) {
        return {
          cls: 'is-shipping',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/></svg>'
        };
      }
      if (type === 'shipping') {
        return {
          cls: 'is-shipping',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m7.5 4.27 9 5.15"/><path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z"/><path d="m3.3 7 8.7 5 8.7-5"/><path d="M12 22V12"/></svg>'
        };
      }
      if (type === 'danger') {
        return {
          cls: 'is-danger',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/></svg>'
        };
      }
      if (badgeTxt.indexOf('ck') !== -1 || badgeTxt.indexOf('xác nhận') !== -1) {
        return {
          cls: 'is-info',
          svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>'
        };
      }
      return {
        cls: 'is-warning',
        svg: '<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/></svg>'
      };
    }

    function formatNotifTitle(rawTitle) {
      var safe = escapeHtml(rawTitle || '');
      return safe.replace(/(DH-[A-Z0-9-]+)/g, '<span class="shop-notif-code">$1</span>');
    }

    function renderEmptyNotif(title, sub) {
      return (
        '<div class="shop-notif-empty">' +
          '<span class="shop-notif-empty-ico" aria-hidden="true">' +
            '<svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><path d="m9 11 3 3L22 4"/></svg>' +
          '</span>' +
          '<div class="shop-notif-empty-title">' + escapeHtml(title) + '</div>' +
          '<div class="shop-notif-empty-sub">' + escapeHtml(sub) + '</div>' +
        '</div>'
      );
    }

    function renderNotifications() {
      var readSet = getReadSet();
      var unread = 0;
      loadedItems.forEach(function (it) {
        if (!readSet[String(it.id)]) unread++;
      });

      if (badge) {
        badge.textContent = unread > 9 ? '9+' : String(unread);
        badge.classList.toggle('is-empty', unread <= 0);
      }
      if (unreadPill) {
        unreadPill.textContent = unread + ' mới';
        unreadPill.classList.toggle('d-none', unread <= 0);
      }
      if (tabUnreadCount) {
        tabUnreadCount.textContent = String(unread);
        tabUnreadCount.classList.toggle('d-none', unread <= 0);
      }
      if (markAllBtn) {
        markAllBtn.disabled = unread <= 0;
        markAllBtn.classList.toggle('is-disabled', unread <= 0);
      }

      if (!loadedItems.length) {
        listEl.innerHTML = renderEmptyNotif(
          'Chưa có thông báo đơn hàng',
          'Đặt đơn đầu tiên để theo dõi duyệt kho, vận chuyển và Hóa đơn GTGT realtime tại đây.'
        );
        return;
      }

      var filtered = loadedItems.filter(function (it) {
        if (activeFilter === 'unread') return !readSet[String(it.id)];
        if (activeFilter === 'invoice') return it.type === 'invoice' && String(it.id || '').indexOf('inv-') === 0;
        return true;
      });

      if (!filtered.length) {
        if (activeFilter === 'unread') {
          listEl.innerHTML = renderEmptyNotif('Bạn đã đọc hết thông báo', 'Mọi cập nhật đơn hàng và hóa đơn mới nhất đều đã được xem.');
        } else {
          listEl.innerHTML = renderEmptyNotif('Chưa có Hóa đơn GTGT', 'Hóa đơn GTGT sẽ tự động mở ngay sau khi đơn hàng được xác nhận thanh toán.');
        }
        return;
      }

      listEl.innerHTML = filtered.map(function (it) {
        var isUnread = !readSet[String(it.id)];
        var vis = resolveNotifVisual(it);
        return (
          '<a href="' + escapeHtml(it.url || '/my-orders') + '" class="shop-notif-item ' + (isUnread ? 'is-unread' : 'is-read') + ' js-notif-link" data-notif-id="' + escapeHtml(it.id) + '">' +
            '<span class="shop-notif-ico ' + vis.cls + '" aria-hidden="true">' + vis.svg + '</span>' +
            '<div class="flex-grow-1 min-w-0">' +
              '<div class="shop-notif-title-row">' +
                '<div class="shop-notif-title">' + formatNotifTitle(it.title || '') + '</div>' +
                (isUnread ? '<span class="shop-notif-unread-dot" title="Thông báo mới chưa đọc" aria-label="Chưa đọc"></span>' : '') +
              '</div>' +
              '<div class="shop-notif-sub">' + escapeHtml(it.subtitle || '') + '</div>' +
              '<div class="shop-notif-meta">' +
                '<span class="shop-notif-pill ' + vis.cls + '">' + escapeHtml(it.badge || 'Đơn hàng') + '</span>' +
                '<span class="shop-notif-time shop-num">' +
                  '<svg xmlns="http://www.w3.org/2000/svg" width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>' +
                  '<span>' + escapeHtml(it.time || '') + '</span>' +
                '</span>' +
              '</div>' +
            '</div>' +
            '<span class="shop-notif-chevron" aria-hidden="true">' +
              '<svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>' +
            '</span>' +
          '</a>'
        );
      }).join('');
    }

    filterTabs.forEach(function (tab) {
      tab.addEventListener('click', function (e) {
        e.stopPropagation();
        activeFilter = tab.getAttribute('data-notif-filter') || 'all';
        filterTabs.forEach(function (t) {
          var isAct = t === tab;
          t.classList.toggle('is-active', isAct);
          t.setAttribute('aria-selected', isAct ? 'true' : 'false');
        });
        renderNotifications();
      });
    });

    function fetchNotifications() {
      fetch('/api/shop/notifications', { headers: { 'Accept': 'application/json' } })
        .then(function (r) { return r.json(); })
        .then(function (body) {
          if (!body || !body.success || !body.data) return;
          loadedItems = Array.isArray(body.data.items) ? body.data.items : [];
          renderNotifications();
          if (tierChip && body.data.loyalty && body.data.loyalty.tierName) {
            tierChip.textContent = (body.data.loyalty.tierIcon || '') + ' ' + body.data.loyalty.tierName;
            tierChip.classList.remove('d-none');
          }
        })
        .catch(function () {});
    }

    trigger.addEventListener('click', function (e) {
      e.stopPropagation();
      var opening = !dropdown.classList.contains('is-open');
      dropdown.classList.toggle('is-open', opening);
      trigger.setAttribute('aria-expanded', opening ? 'true' : 'false');
      if (opening) fetchNotifications();
    });

    listEl.addEventListener('click', function (e) {
      var link = e.target.closest('.js-notif-link');
      if (!link) return;
      var id = link.getAttribute('data-notif-id');
      if (id) {
        var cur = readStore(LS_READ_NOTIFS);
        cur.push(id);
        saveReadIds(cur);
      }
    });

    if (markAllBtn) {
      markAllBtn.addEventListener('click', function (e) {
        e.stopPropagation();
        if (markAllBtn.disabled) return;
        var cur = readStore(LS_READ_NOTIFS);
        loadedItems.forEach(function (it) { cur.push(it.id); });
        saveReadIds(cur);
        renderNotifications();
        showShopToast('success', 'Đã đánh dấu tất cả thông báo là đã đọc.');
      });
    }

    document.addEventListener('click', function (e) {
      if (!wrap.contains(e.target)) {
        dropdown.classList.remove('is-open');
        trigger.setAttribute('aria-expanded', 'false');
      }
    });

    fetchNotifications();
  }

  function initReviewFiltersAndHelpful() {
    var listEl = document.getElementById('shopReviewList');
    var emptyEl = document.getElementById('shopReviewFilterEmpty');
    if (!listEl) return;

    // 1. Star / Verified / Comment filter pills
    var filterBtns = document.querySelectorAll('.js-review-filter');
    filterBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var mode = btn.getAttribute('data-filter') || 'all';
        filterBtns.forEach(function (b) { b.classList.toggle('is-active', b === btn); });
        var visible = 0;
        listEl.querySelectorAll('.js-review-item').forEach(function (item) {
          var rating = Number(item.getAttribute('data-rating') || 0);
          var verified = item.getAttribute('data-verified') === 'true';
          var hasComment = item.getAttribute('data-has-comment') === 'true';
          var show = true;
          if (mode === '5') show = rating === 5;
          else if (mode === '4') show = rating === 4;
          else if (mode === 'verified') show = verified;
          else if (mode === 'comment') show = hasComment;
          item.classList.toggle('d-none', !show);
          if (show) visible++;
        });
        if (emptyEl) emptyEl.classList.toggle('d-none', visible > 0);
      });
    });

    // 2. Helpful vote toggle with localStorage memory
    var LS_HELPFUL = 'shop_review_helpful_votes_v1';
    var votedIds = readStore(LS_HELPFUL).map(String);
    listEl.querySelectorAll('.js-review-helpful').forEach(function (btn) {
      var rid = String(btn.getAttribute('data-review-id') || '');
      if (votedIds.indexOf(rid) !== -1) {
        btn.classList.add('is-voted');
      }
      btn.addEventListener('click', function () {
        if (!rid || btn.disabled) return;
        var alreadyVoted = btn.classList.contains('is-voted');
        var add = !alreadyVoted;
        btn.disabled = true;
        var body = new URLSearchParams();
        body.append('add', add ? 'true' : 'false');
        fetch('/api/shop/reviews/' + encodeURIComponent(rid) + '/helpful', {
          method: 'POST',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' },
          body: body.toString()
        })
          .then(function (r) { return r.json(); })
          .then(function (res) {
            if (res && res.success && res.data) {
              var countSpan = btn.querySelector('.js-helpful-count');
              if (countSpan) countSpan.textContent = '(' + Number(res.data.helpfulCount || 0) + ')';
              btn.classList.toggle('is-voted', add);
              var latest = readStore(LS_HELPFUL).map(String).filter(function (x) { return x !== rid; });
              if (add) latest.push(rid);
              writeStore(LS_HELPFUL, latest);
            }
          })
          .catch(function () {})
          .finally(function () { btn.disabled = false; });
      });
    });
  }

  function initStockNotifyModal() {
    var modal = document.getElementById('shopStockNotifyModal');
    var form = document.getElementById('stockNotifyForm');
    if (!modal || !form) return;

    var pidInput = document.getElementById('stockNotifyProductId');
    var nameEl = document.getElementById('stockNotifyProductName');
    var imgEl = document.getElementById('stockNotifyProductImg');
    var feedbackEl = document.getElementById('stockNotifyFeedback');
    var submitBtn = document.getElementById('btnSubmitStockNotify');

    modal.addEventListener('click', function (e) {
      if (e.target === modal || e.target.closest('.js-close-modal')) {
        closeShopModal('shopStockNotifyModal');
      }
    });

    document.addEventListener('click', function (e) {
      var trigger = e.target.closest('.js-open-stock-notify');
      if (!trigger) return;
      e.preventDefault();
      var pid = trigger.getAttribute('data-product-id') || '';
      var pname = trigger.getAttribute('data-product-name') || 'Sản phẩm Apple VN/A';
      var pimg = trigger.getAttribute('data-product-img') || '';
      if (pidInput) pidInput.value = pid;
      if (nameEl) nameEl.textContent = pname;
      if (imgEl) {
        imgEl.src = pimg;
        imgEl.style.display = pimg ? 'block' : 'none';
      }
      if (feedbackEl) {
        feedbackEl.className = 'small d-none';
        feedbackEl.textContent = '';
      }
      openShopModal('shopStockNotifyModal');
    });

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      if (!pidInput || !pidInput.value) return;
      var phoneInput = form.querySelector('input[name="phone"]');
      var emailInput = form.querySelector('input[name="email"]');
      var phoneVal = phoneInput ? phoneInput.value.trim() : '';
      var emailVal = emailInput ? emailInput.value.trim() : '';
      if (!/^[0-9+\-\s().]{8,20}$/.test(phoneVal)) {
        if (feedbackEl) {
          feedbackEl.className = 'small text-danger fw-medium';
          feedbackEl.textContent = 'Vui lòng nhập số điện thoại hợp lệ (8-20 chữ số).';
        }
        if (phoneInput) phoneInput.focus();
        return;
      }
      if (emailVal && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(emailVal)) {
        if (feedbackEl) {
          feedbackEl.className = 'small text-danger fw-medium';
          feedbackEl.textContent = 'Địa chỉ email không đúng định dạng.';
        }
        if (emailInput) emailInput.focus();
        return;
      }
      if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.innerHTML = '<span class="shop-btn-spinner" aria-hidden="true"></span><span>Đang đăng ký...</span>';
      }
      var params = new URLSearchParams(new FormData(form));
      safeFetchJson('/api/shop/stock-notify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' },
        body: params.toString()
      })
        .then(function (res) {
          var msg = (res.body && res.body.message) || 'Không thể đăng ký nhận thông báo.';
          if (res.ok && res.body && res.body.success) {
            if (feedbackEl) {
              feedbackEl.className = 'small text-success fw-semibold';
              feedbackEl.textContent = '✓ ' + msg;
            }
            showShopToast('success', msg);
            window.setTimeout(function () {
              closeShopModal('shopStockNotifyModal');
            }, 1300);
          } else {
            if (feedbackEl) {
              feedbackEl.className = 'small text-danger fw-medium';
              feedbackEl.textContent = msg;
            }
          }
        })
        .catch(function () {
          if (feedbackEl) {
            feedbackEl.className = 'small text-danger fw-medium';
            feedbackEl.textContent = 'Lỗi kết nối. Vui lòng thử lại sau.';
          }
        })
        .finally(function () {
          if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = '🔔 Đăng ký nhận thông báo';
          }
        });
    });
  }

  function initWarrantyBarcodeScanner() {
    var openBtn = document.getElementById('btnOpenWarrantyScanner');
    var modal = document.getElementById('shopWarrantyScannerModal');
    var orderInput = document.getElementById('lookupOrderCode');
    var phoneInput = document.getElementById('lookupPhone');
    if (!openBtn || !modal || !orderInput) return;

    // Auto-focus phone field when a guest scanned a barcode and needs phone verification
    if (phoneInput && phoneInput.classList.contains('is-invalid')) {
      window.setTimeout(function () {
        phoneInput.focus();
      }, 220);
    }

    var tabs = modal.querySelectorAll('.js-scan-tab');
    var panes = {
      camera: document.getElementById('scanPaneCamera'),
      upload: document.getElementById('scanPaneUpload'),
      usb: document.getElementById('scanPaneUsb')
    };
    var camStatus = document.getElementById('scanCameraStatus');
    var feedbackEl = document.getElementById('warrantyScannerFeedback');
    var nativeVideo = document.getElementById('warrantyNativeVideo');
    var readerDiv = document.getElementById('warrantyCameraReader');
    var fileInput = document.getElementById('warrantyScanFileInput');
    var dropZone = document.getElementById('warrantyDropZone');
    var previewWrap = document.getElementById('scanUploadPreviewWrap');
    var previewImg = document.getElementById('scanUploadPreviewImg');
    var usbInput = document.getElementById('warrantyUsbScanInput');
    var restartCamBtn = document.getElementById('btnRestartCamera');

    var activeMode = 'camera';
    var html5QrInstance = null;
    var nativeStream = null;
    var nativeRaf = 0;
    var scanLocked = false;
    var libPromise = null;
    var jsQrPromise = null;

    function setFeedback(kind, text) {
      if (!feedbackEl) return;
      if (!text) {
        feedbackEl.className = 'small mt-3 d-none';
        feedbackEl.textContent = '';
        return;
      }
      var cls = kind === 'ok' ? 'alert alert-success py-2 px-3 small mt-3 mb-0 fw-semibold'
        : (kind === 'err' ? 'alert alert-danger py-2 px-3 small mt-3 mb-0'
        : 'alert alert-info py-2 px-3 small mt-3 mb-0');
      feedbackEl.className = cls;
      feedbackEl.textContent = text;
    }

    function parseScannedPayload(rawText) {
      var raw = String(rawText || '').trim();
      if (!raw) return null;

      // 1. Short Signed QR URL (/w/{orderCode}/{token}) or Full Query URL
      var shortMatch = raw.match(/\/w\/([A-Za-z0-9\-]+)\/([A-Za-z0-9]+)/i);
      if (shortMatch) {
        return { orderCode: shortMatch[1].toUpperCase(), token: shortMatch[2], phone: '' };
      }

      if (/^https?:\/\//i.test(raw) || raw.indexOf('orderCode=') !== -1) {
        try {
          var parsedUrl = new URL(/^https?:\/\//i.test(raw) ? raw : (window.location.origin + (raw.charAt(0) === '/' ? raw : '/' + raw)));
          var oc = (parsedUrl.searchParams.get('orderCode') || '').trim().toUpperCase();
          var tk = (parsedUrl.searchParams.get('token') || '').trim();
          var ph = (parsedUrl.searchParams.get('phone') || '').trim();
          if (oc) {
            return { orderCode: oc, token: tk, phone: ph };
          }
        } catch (e) {}
      }

      // 2. Direct Code 128B order code (DH-..., XK-DH-..., HD-GTGT-DH-...)
      var upper = raw.toUpperCase();
      var dhMatch = upper.match(/DH-[A-Z0-9\-]{4,32}/);
      if (dhMatch) {
        return { orderCode: dhMatch[0], token: '', phone: '' };
      }

      // 3. Fallback: clean alphanumeric barcode text
      var cleaned = upper.replace(/[^A-Z0-9\-]/g, '');
      if (cleaned.length >= 5) {
        return { orderCode: cleaned, token: '', phone: '' };
      }
      return null;
    }

    function handleDecodedValue(rawText) {
      if (scanLocked) return;
      var parsed = parseScannedPayload(rawText);
      if (!parsed || !parsed.orderCode) {
        setFeedback('err', 'Đã đọc được chuỗi "' + rawText + '" nhưng không phải mã đơn hàng hợp lệ (VD: DH-20261211-9702).');
        return;
      }
      scanLocked = true;
      stopCamera();
      setFeedback('ok', '✓ Đã nhận diện mã đơn ' + parsed.orderCode + '! Đang mở thông tin bảo hành...');
      showShopToast('success', 'Đã quét mã đơn ' + parsed.orderCode + ' — đang tra cứu...');

      var params = new URLSearchParams();
      params.set('orderCode', parsed.orderCode);
      var existingPhone = parsed.phone || (phoneInput ? phoneInput.value.trim() : '');
      if (existingPhone) params.set('phone', existingPhone);
      if (parsed.token) params.set('token', parsed.token);
      params.set('scanned', 'true');

      window.setTimeout(function () {
        window.location.href = '/shop/warranty/lookup?' + params.toString();
      }, 360);
    }

    function ensureHtml5QrLib() {
      if (window.Html5Qrcode) return Promise.resolve(window.Html5Qrcode);
      if (libPromise) return libPromise;
      libPromise = new Promise(function (resolve) {
        var s = document.createElement('script');
        s.src = 'https://cdn.jsdelivr.net/npm/html5-qrcode@2.3.8/html5-qrcode.min.js';
        s.async = true;
        s.onload = function () { resolve(window.Html5Qrcode || null); };
        s.onerror = function () { resolve(null); };
        document.head.appendChild(s);
      });
      return libPromise;
    }

    function ensureJsQrLib() {
      if (window.jsQR) return Promise.resolve(window.jsQR);
      if (jsQrPromise) return jsQrPromise;
      jsQrPromise = new Promise(function (resolve) {
        var s = document.createElement('script');
        s.src = 'https://cdn.jsdelivr.net/npm/jsqr@1.4.0/dist/jsQR.min.js';
        s.async = true;
        s.onload = function () { resolve(window.jsQR || null); };
        s.onerror = function () { resolve(null); };
        document.head.appendChild(s);
      });
      return jsQrPromise;
    }

    function stopCamera() {
      if (nativeRaf) {
        window.cancelAnimationFrame(nativeRaf);
        nativeRaf = 0;
      }
      if (nativeStream) {
        try {
          nativeStream.getTracks().forEach(function (t) { t.stop(); });
        } catch (e) {}
        nativeStream = null;
      }
      if (nativeVideo) {
        nativeVideo.srcObject = null;
        nativeVideo.classList.add('d-none');
      }
      if (html5QrInstance) {
        var inst = html5QrInstance;
        html5QrInstance = null;
        try {
          inst.stop().then(function () {
            try { inst.clear(); } catch (e) {}
          }).catch(function () {
            try { inst.clear(); } catch (e) {}
          });
        } catch (e) {}
      }
    }

    function startNativeCameraScanner() {
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        if (camStatus) camStatus.textContent = 'Trình duyệt không hỗ trợ Camera. Hãy chuyển sang tab "Tải ảnh phiếu đơn".';
        return;
      }
      if (!('BarcodeDetector' in window)) {
        if (camStatus) camStatus.textContent = 'Không thể tải bộ quét camera trực tiếp. Hãy chuyển sang tab "Tải ảnh phiếu đơn" hoặc dùng máy quét USB.';
        return;
      }
      if (camStatus) camStatus.textContent = 'Đang mở camera (chế độ BarcodeDetector)...';
      navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
        .then(function (stream) {
          nativeStream = stream;
          if (nativeVideo) {
            nativeVideo.srcObject = stream;
            nativeVideo.classList.remove('d-none');
            nativeVideo.play().catch(function () {});
          }
          if (camStatus) camStatus.textContent = 'Camera đã sẵn sàng — Đưa mã vạch hoặc mã QR vào khung ngắm.';
          var detector = new window.BarcodeDetector({ formats: ['code_128', 'qr_code', 'code_39', 'ean_13'] });
          function tick() {
            if (!nativeStream || scanLocked) return;
            if (nativeVideo && nativeVideo.readyState >= 2) {
              detector.detect(nativeVideo)
                .then(function (codes) {
                  if (codes && codes.length && codes[0].rawValue) {
                    handleDecodedValue(codes[0].rawValue);
                  } else if (nativeStream && !scanLocked) {
                    nativeRaf = window.requestAnimationFrame(tick);
                  }
                })
                .catch(function () {
                  if (nativeStream && !scanLocked) nativeRaf = window.requestAnimationFrame(tick);
                });
            } else {
              nativeRaf = window.requestAnimationFrame(tick);
            }
          }
          nativeRaf = window.requestAnimationFrame(tick);
        })
        .catch(function () {
          if (camStatus) camStatus.textContent = 'Không có quyền truy cập Camera hoặc thiết bị không có Webcam. Hãy dùng tab "Tải ảnh phiếu đơn".';
        });
    }

    function startCamera() {
      stopCamera();
      scanLocked = false;
      setFeedback('', '');
      if (camStatus) camStatus.textContent = 'Đang khởi động camera...';

      ensureHtml5QrLib().then(function (Html5QrcodeCls) {
        if (activeMode !== 'camera' || !modal.classList.contains('is-open')) return;
        if (!Html5QrcodeCls) {
          startNativeCameraScanner();
          return;
        }
        try {
          if (readerDiv) readerDiv.innerHTML = '';
          var formats = window.Html5QrcodeSupportedFormats ? [
            window.Html5QrcodeSupportedFormats.CODE_128,
            window.Html5QrcodeSupportedFormats.QR_CODE,
            window.Html5QrcodeSupportedFormats.CODE_39
          ] : undefined;
          html5QrInstance = new Html5QrcodeCls('warrantyCameraReader', formats ? { formatsToSupport: formats, verbose: false } : false);
          html5QrInstance.start(
            { facingMode: 'environment' },
            { fps: 12, qrbox: { width: 280, height: 150 }, aspectRatio: 1.5 },
            function (decodedText) {
              handleDecodedValue(decodedText);
            },
            function () {}
          ).then(function () {
            if (camStatus) camStatus.textContent = 'Camera đã sẵn sàng — Hướng mã vạch Code 128 hoặc QR vào giữa khung.';
          }).catch(function () {
            stopCamera();
            if (camStatus) camStatus.textContent = 'Không tìm thấy Camera hoặc chưa cấp quyền. Hãy chuyển sang tab "Tải ảnh phiếu đơn".';
          });
        } catch (e) {
          startNativeCameraScanner();
        }
      });
    }

    // Pure-JS offline Code 128B horizontal scanline decoder fallback for uploaded screenshots
    var C128_TABLE = [
      '212222','222122','222221','121223','121322','131222','122213','122312','132212','221213',
      '221312','231212','112232','122132','122231','113222','123122','123221','223211','221132',
      '221231','213212','223112','312131','311222','321122','321221','312212','322112','322211',
      '212123','212321','232121','111323','131123','131321','112313','132113','132311','211313',
      '231113','231311','112133','112331','132131','113123','113321','133121','313121','211331',
      '231131','213113','213311','213131','311123','311321','331121','312113','312311','332111',
      '314111','221411','431111','111224','111422','121124','121421','141122','141221','112214',
      '112412','122114','122411','142112','142211','241211','221114','413111','241112','134111',
      '111242','121142','121241','114212','124112','124211','411212','421112','421211','212141',
      '214121','412121','111143','111341','131141','114113','114311','411113','411311','113141',
      '114131','311141','411131','211412','211214','211232','2331112'
    ];
    var C128_MAP = {};
    C128_TABLE.forEach(function (pat, idx) { C128_MAP[pat] = idx; });

    function decodeCode128FromImage(img) {
      try {
        var scales = [1, 2];
        for (var si = 0; si < scales.length; si++) {
          var mul = scales[si];
          var canvas = document.createElement('canvas');
          var baseW = Math.min(1400, img.naturalWidth);
          var w = Math.max(1, Math.round(baseW * mul));
          var h = Math.max(1, Math.round((img.naturalHeight * (baseW / Math.max(1, img.naturalWidth))) * mul));
          canvas.width = w;
          canvas.height = h;
          var ctx = canvas.getContext('2d');
          ctx.imageSmoothingEnabled = false;
          ctx.drawImage(img, 0, 0, w, h);
          var data = ctx.getImageData(0, 0, w, h).data;

          for (var rowIdx = 2; rowIdx < 38; rowIdx++) {
            var y = Math.floor((h * rowIdx) / 40);
            var luma = new Uint8Array(w);
            for (var x = 0; x < w; x++) {
              var p = (y * w + x) * 4;
              luma[x] = Math.round(0.299 * data[p] + 0.587 * data[p + 1] + 0.114 * data[p + 2]);
            }
            // Test multiple contrast thresholds to handle dark blue banner + white card cleanly
            var thresholds = [128, 105, 155, 85, 175];
            for (var ti = 0; ti < thresholds.length; ti++) {
              var thresh = thresholds[ti];
              var runs = [];
              var isBlack = luma[0] < thresh;
              var runLen = 1;
              for (var x2 = 1; x2 < w; x2++) {
                var b = luma[x2] < thresh;
                if (b === isBlack) {
                  runLen++;
                } else {
                  runs.push({ b: isBlack, w: runLen });
                  isBlack = b;
                  runLen = 1;
                }
              }
              runs.push({ b: isBlack, w: runLen });

              for (var s = 0; s + 18 < runs.length; s++) {
                if (!runs[s].b) continue;
                var startSum = runs[s].w + runs[s + 1].w + runs[s + 2].w + runs[s + 3].w + runs[s + 4].w + runs[s + 5].w;
                var unit = startSum / 11;
                if (unit < 0.75) continue;
                var startPat = '';
                for (var k = 0; k < 6; k++) startPat += String(Math.max(1, Math.min(4, Math.round(runs[s + k].w / unit))));
                if (startPat !== '211214' && startPat !== '211232') continue;

                var startCode = startPat === '211232' ? 105 : 104;
                var codes = [startCode];
                var pos = s + 6;
                var valid = false;
                while (pos + 6 <= runs.length) {
                  var segSum = runs[pos].w + runs[pos + 1].w + runs[pos + 2].w + runs[pos + 3].w + runs[pos + 4].w + runs[pos + 5].w;
                  var u = segSum / 11;
                  if (pos + 7 <= runs.length) {
                    var stopSum = segSum + runs[pos + 6].w;
                    var us = stopSum / 13;
                    var sp = '';
                    for (var ks = 0; ks < 7; ks++) sp += String(Math.max(1, Math.min(4, Math.round(runs[pos + ks].w / us))));
                    if (sp === '2331112') {
                      valid = true;
                      break;
                    }
                  }
                  var pat = '';
                  for (var k2 = 0; k2 < 6; k2++) pat += String(Math.max(1, Math.min(4, Math.round(runs[pos + k2].w / u))));
                  var val = C128_MAP[pat];
                  if (val === undefined || val >= 103) break;
                  codes.push(val);
                  pos += 6;
                }
                if (valid && codes.length >= 4) {
                  var checkVal = codes[codes.length - 1];
                  var sum = codes[0];
                  var inC = (codes[0] === 105);
                  var out = '';
                  for (var ci = 1; ci < codes.length - 1; ci++) {
                    var cVal = codes[ci];
                    sum += cVal * ci;
                    if (inC) {
                      if (cVal === 100) { inC = false; }
                      else if (cVal <= 99) { out += (cVal < 10 ? '0' + cVal : String(cVal)); }
                    } else {
                      if (cVal === 99) { inC = true; }
                      else if (cVal <= 94) { out += String.fromCharCode(cVal + 32); }
                    }
                  }
                  if ((sum % 103) === checkVal && out.length >= 4) {
                    return out;
                  }
                }
              }
            }
          }
        }
      } catch (e) {}
      return null;
    }

    function runJsQrMultiRegion(img, jsQR) {
      if (!jsQR) return null;
      // Scan full image + right-half crop (where Warranty QR sits on Order Slip) at 1x and 2.5x upscale
      var regions = [
        { sx: 0, sy: 0, sw: 1, sh: 1, scale: 1 },
        { sx: 0, sy: 0, sw: 1, sh: 1, scale: 2 },
        { sx: 0.45, sy: 0, sw: 0.55, sh: 1, scale: 2.5 },
        { sx: 0.55, sy: 0.05, sw: 0.45, sh: 0.9, scale: 3 }
      ];
      for (var i = 0; i < regions.length; i++) {
        var r = regions[i];
        try {
          var sx = Math.floor(img.naturalWidth * r.sx);
          var sy = Math.floor(img.naturalHeight * r.sy);
          var sw = Math.max(1, Math.floor(img.naturalWidth * r.sw));
          var sh = Math.max(1, Math.floor(img.naturalHeight * r.sh));
          var cw = Math.min(1600, Math.max(1, Math.round(sw * r.scale)));
          var ch = Math.min(1600, Math.max(1, Math.round(sh * r.scale)));
          var canvas = document.createElement('canvas');
          canvas.width = cw;
          canvas.height = ch;
          var ctx = canvas.getContext('2d');
          ctx.imageSmoothingEnabled = false;
          ctx.drawImage(img, sx, sy, sw, sh, 0, 0, cw, ch);
          var imgData = ctx.getImageData(0, 0, cw, ch);
          var found = jsQR(imgData.data, cw, ch, { inversionAttempts: 'attemptBoth' });
          if (found && found.data) return found.data;
        } catch (e) {}
      }
      return null;
    }

    function createUpscaledCanvas(img, factor) {
      var canvas = document.createElement('canvas');
      var w = Math.min(1800, Math.max(1, Math.round(img.naturalWidth * factor)));
      var h = Math.min(1800, Math.max(1, Math.round(img.naturalHeight * factor)));
      canvas.width = w;
      canvas.height = h;
      var ctx = canvas.getContext('2d');
      ctx.imageSmoothingEnabled = false;
      ctx.drawImage(img, 0, 0, w, h);
      return canvas;
    }

    function decodeUploadedFile(file) {
      if (!file) return;
      scanLocked = false;
      setFeedback('info', 'Đang phân tích mã vạch Code 128 & mã QR từ ảnh...');

      var reader = new FileReader();
      reader.onload = function (ev) {
        var dataUrl = ev.target && ev.target.result ? String(ev.target.result) : '';
        if (previewImg && previewWrap && dataUrl) {
          previewImg.src = dataUrl;
          previewWrap.classList.remove('d-none');
        }

        var img = new Image();
        img.onload = function () {
          // Layer 1: Native BarcodeDetector on original + 2x upscaled canvas
          var tryNative = ('BarcodeDetector' in window)
            ? (function () {
                var det = new window.BarcodeDetector({ formats: ['qr_code', 'code_128', 'code_39', 'ean_13'] });
                return det.detect(img)
                  .then(function (list) {
                    if (list && list.length && list[0].rawValue) return list[0].rawValue;
                    return det.detect(createUpscaledCanvas(img, 2))
                      .then(function (list2) { return (list2 && list2.length && list2[0].rawValue) ? list2[0].rawValue : null; });
                  })
                  .catch(function () { return null; });
              })()
            : Promise.resolve(null);

          tryNative.then(function (nativeRes) {
            if (nativeRes) {
              handleDecodedValue(nativeRes);
              return;
            }
            // Layer 2: Pure-JS offline Code 128B/C multi-threshold decoder
            var offlineCode128 = decodeCode128FromImage(img);
            if (offlineCode128) {
              handleDecodedValue(offlineCode128);
              return;
            }
            // Layer 3: jsQR multi-region (full image + zoomed QR half!)
            ensureJsQrLib().then(function (jsQR) {
              var qrRes = runJsQrMultiRegion(img, jsQR);
              if (qrRes) {
                handleDecodedValue(qrRes);
                return;
              }
              // Layer 4: html5-qrcode (explicit CODE_128 + QR_CODE formats)
              ensureHtml5QrLib().then(function (Html5QrcodeCls) {
                if (!Html5QrcodeCls) {
                  setFeedback('err', 'Không đọc được mã từ ảnh này. Hãy mở lại Phiếu đơn (F5) để lấy bản mã vạch/QR rõ nét mới nhất rồi chụp lại nhé!');
                  return;
                }
                var tempId = 'warrantyFileDecodeHost';
                var host = document.getElementById(tempId);
                if (!host) {
                  host = document.createElement('div');
                  host.id = tempId;
                  host.style.display = 'none';
                  document.body.appendChild(host);
                }
                var formats = window.Html5QrcodeSupportedFormats ? [
                  window.Html5QrcodeSupportedFormats.QR_CODE,
                  window.Html5QrcodeSupportedFormats.CODE_128,
                  window.Html5QrcodeSupportedFormats.CODE_39
                ] : undefined;
                var scanner = new Html5QrcodeCls(tempId, formats ? { formatsToSupport: formats, verbose: false } : false);
                scanner.scanFile(file, false)
                  .then(function (decoded) {
                    try { scanner.clear(); } catch (e) {}
                    handleDecodedValue(decoded);
                  })
                  .catch(function () {
                    try { scanner.clear(); } catch (e) {}
                    setFeedback('err', 'Ảnh hơi mờ hoặc mã quá nhỏ nên chưa đọc được. Hãy F5 lại Phiếu đơn (bản v48 có mã vạch & QR to rõ hơn) hoặc cắt gần vào vùng mã vạch / QR!');
                  });
              });
            });
          });
        };
        img.src = dataUrl;
      };
      reader.readAsDataURL(file);
    }

    function switchMode(mode) {
      activeMode = mode;
      tabs.forEach(function (t) {
        t.classList.toggle('is-active', t.getAttribute('data-mode') === mode);
      });
      Object.keys(panes).forEach(function (k) {
        if (panes[k]) panes[k].classList.toggle('is-active', k === mode);
      });
      setFeedback('', '');
      if (mode === 'camera') {
        startCamera();
      } else {
        stopCamera();
        if (mode === 'usb' && usbInput) {
          usbInput.value = '';
          window.setTimeout(function () { usbInput.focus(); }, 100);
        }
      }
    }

    function closeScannerModal() {
      stopCamera();
      closeShopModal('shopWarrantyScannerModal');
    }

    openBtn.addEventListener('click', function () {
      openShopModal('shopWarrantyScannerModal');
      switchMode('camera');
    });

    tabs.forEach(function (tab) {
      tab.addEventListener('click', function () {
        switchMode(tab.getAttribute('data-mode') || 'camera');
      });
    });

    if (restartCamBtn) {
      restartCamBtn.addEventListener('click', function () {
        startCamera();
      });
    }

    modal.addEventListener('click', function (e) {
      if (e.target === modal || e.target.closest('.js-close-scanner')) {
        closeScannerModal();
      }
    });

    document.addEventListener('keydown', function (e) {
      if (e.key === 'Escape' && modal.classList.contains('is-open')) {
        closeScannerModal();
      }
    });

    if (fileInput) {
      fileInput.addEventListener('change', function () {
        if (fileInput.files && fileInput.files[0]) {
          decodeUploadedFile(fileInput.files[0]);
        }
      });
    }

    if (dropZone) {
      ['dragenter', 'dragover'].forEach(function (evt) {
        dropZone.addEventListener(evt, function (e) {
          e.preventDefault();
          dropZone.classList.add('is-dragover');
        });
      });
      ['dragleave', 'drop'].forEach(function (evt) {
        dropZone.addEventListener(evt, function (e) {
          e.preventDefault();
          dropZone.classList.remove('is-dragover');
        });
      });
      dropZone.addEventListener('drop', function (e) {
        var f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
        if (f) decodeUploadedFile(f);
      });
    }

    if (usbInput) {
      usbInput.addEventListener('keydown', function (e) {
        if (e.key === 'Enter') {
          e.preventDefault();
          handleDecodedValue(usbInput.value);
        }
      });
    }

    // Global rapid-keystroke listener for USB handheld POS barcode scanners directly on /shop/warranty
    var usbBuf = '';
    var usbLastTs = 0;
    document.addEventListener('keydown', function (e) {
      if (modal.classList.contains('is-open')) return;
      var tag = (e.target && e.target.tagName) ? e.target.tagName.toUpperCase() : '';
      if (tag === 'TEXTAREA' || (tag === 'INPUT' && e.target !== orderInput)) return;
      var now = Date.now();
      if (now - usbLastTs > 120) usbBuf = '';
      usbLastTs = now;
      if (e.key === 'Enter') {
        if (usbBuf.length >= 8 && /DH-[A-Z0-9\-]{4,}/i.test(usbBuf)) {
          e.preventDefault();
          handleDecodedValue(usbBuf);
        }
        usbBuf = '';
      } else if (e.key && e.key.length === 1) {
        usbBuf += e.key;
      }
    });
  }

  function initVietQrCountdownAndPolling() {
    var box = document.getElementById('vietQrHoldBox');
    var valEl = document.getElementById('vietQrCountdownVal');
    if (!box || !valEl) return;

    var orderCode = (box.getAttribute('data-order-code') || '').trim();
    if (box.getAttribute('data-timer-bound') !== '1') {
      box.setAttribute('data-timer-bound', '1');
      var remAttr = box.getAttribute('data-remaining-sec');
      var expAttr = box.getAttribute('data-expires-at');
      var storageKey = 'shop_vietqr_exp_' + (orderCode || 'ORDER');
      var remSec;
      if (remAttr !== null && remAttr !== '' && !isNaN(Number(remAttr))) {
        remSec = Math.max(0, Math.floor(Number(remAttr)));
      } else if (expAttr !== null && expAttr !== '' && !isNaN(Number(expAttr)) && Number(expAttr) > 0) {
        remSec = Math.max(0, Math.min(900, Math.floor((Number(expAttr) - Date.now()) / 1000)));
      } else {
        var savedExp = 0;
        try { savedExp = Number(sessionStorage.getItem(storageKey) || 0); } catch (e) {}
        if (!savedExp || savedExp < Date.now() - 60000) {
          savedExp = Date.now() + 15 * 60 * 1000;
          try { sessionStorage.setItem(storageKey, String(savedExp)); } catch (e) {}
        }
        remSec = Math.max(0, Math.floor((savedExp - Date.now()) / 1000));
      }

      function tick() {
        var expired = remSec <= 0;
        box.classList.toggle('is-expired', expired);
        if (expired) {
          valEl.textContent = '00:00 (Hết hạn)';
          return false;
        }
        var mm = Math.floor(remSec / 60);
        var ss = remSec % 60;
        valEl.textContent = (mm < 10 ? '0' + mm : String(mm)) + ':' + (ss < 10 ? '0' + ss : String(ss));
        return true;
      }
      if (tick()) {
        var timerId = window.setInterval(function () {
          remSec = Math.max(0, remSec - 1);
          if (!tick()) window.clearInterval(timerId);
        }, 1000);
      }
    }

    if (orderCode) {
      var qrPollInFlight = false;
      var pollTimer = window.setInterval(function () {
        if (document.hidden || qrPollInFlight) return;
        qrPollInFlight = true;
        safeFetchJson('/api/shop/orders/' + encodeURIComponent(orderCode) + '/payment-status', { headers: { 'Accept': 'application/json' } })
          .then(function (resp) {
            if (resp.status === 401 || resp.status === 403 || resp.status === 404) {
              window.clearInterval(pollTimer);
              return;
            }
            var res = resp.body;
            if (!resp.ok || !res || !res.success || !res.data) return;
            if (String(res.data.status || '').toUpperCase() === 'CANCELLED') {
              window.clearInterval(pollTimer);
              var note = document.getElementById('vietQrAutoPollNote');
              if (note) note.classList.add('d-none');
              return;
            }
            if (res.data.paid) {
              window.clearInterval(pollTimer);
              showShopToast('success', '✓ Đã nhận thanh toán VietQR tự động! Đang mở Hóa đơn GTGT...');
              window.setTimeout(function () { window.location.reload(); }, 900);
            }
          })
          .catch(function () {})
          .finally(function () {
            qrPollInFlight = false;
          });
      }, 10000);
    }
  }

  function initCursorSpotlight() {
    if (window.matchMedia && (
      window.matchMedia('(prefers-reduced-motion: reduce)').matches ||
      window.matchMedia('(hover: none)').matches ||
      window.matchMedia('(pointer: coarse)').matches
    )) {
      return;
    }
    var targets = document.querySelectorAll('.shop-order-banner, .shop-warranty-banner, .shop-tradein-panel');
    if (!targets.length) return;

    targets.forEach(function (el) {
      var rafId = 0;
      var nextX = 0;
      var nextY = 0;
      el.classList.add('shop-spotlight-surface');

      el.addEventListener('pointermove', function (e) {
        if (e.pointerType === 'touch') return;
        var rect = el.getBoundingClientRect();
        nextX = Math.round(e.clientX - rect.left);
        nextY = Math.round(e.clientY - rect.top);
        if (!rafId) {
          rafId = window.requestAnimationFrame(function () {
            el.style.setProperty('--mx', nextX + 'px');
            el.style.setProperty('--my', nextY + 'px');
            el.classList.add('is-spotlight-on');
            rafId = 0;
          });
        }
      }, { passive: true });

      el.addEventListener('pointerleave', function () {
        if (rafId) {
          window.cancelAnimationFrame(rafId);
          rafId = 0;
        }
        el.classList.remove('is-spotlight-on');
      });
    });
  }

  function initPdp360Viewer() {
    var stage360 = document.getElementById('pdp360Stage');
    var photoStage = document.getElementById('pdpPhotoStage');
    var btn360 = document.getElementById('pdpToggle360Btn');
    var btnPhoto = document.getElementById('pdpViewPhotoBtn');
    if (!stage360 || !photoStage || !btn360 || !btnPhoto) return;

    var pdpInstance = null;
    var activeColorHex = '';
    var baseMeta = {
      name: stage360.getAttribute('data-pdp-name') || '',
      code: stage360.getAttribute('data-pdp-code') || '',
      category: stage360.getAttribute('data-pdp-cat') || '',
      glbUrl: stage360.getAttribute('data-pdp-glb') || '',
      poster: stage360.getAttribute('data-pdp-poster') || ''
    };

    function getCurrentMeta() {
      return {
        name: baseMeta.name,
        code: baseMeta.code,
        category: baseMeta.category,
        glbUrl: baseMeta.glbUrl,
        poster: baseMeta.poster,
        colorHex: activeColorHex
      };
    }

    function open360() {
      photoStage.classList.add('d-none');
      stage360.classList.remove('d-none');
      btnPhoto.classList.remove('is-active');
      btn360.classList.add('is-active');
      if (!pdpInstance && window.Shop360Viewer) {
        pdpInstance = window.Shop360Viewer.mount(stage360, getCurrentMeta());
      } else if (pdpInstance) {
        pdpInstance.setProduct(getCurrentMeta());
        pdpInstance.resize();
      }
    }

    function openPhoto() {
      stage360.classList.add('d-none');
      photoStage.classList.remove('d-none');
      btn360.classList.remove('is-active');
      btnPhoto.classList.add('is-active');
    }

    btn360.addEventListener('click', open360);
    btnPhoto.addEventListener('click', openPhoto);

    // Sync live 3D metallic finish whenever customer picks a color swatch on PDP
    document.querySelectorAll('.js-color-option').forEach(function (colBtn) {
      colBtn.addEventListener('click', function () {
        var dot = colBtn.querySelector('.shop-color-dot');
        if (dot && dot.style && dot.style.background) {
          var bg = dot.style.background;
          var m = bg.match(/#([0-9a-fA-F]{6})/);
          if (m) {
            activeColorHex = '#' + m[1];
          } else {
            var rgb = window.getComputedStyle(dot).backgroundColor;
            var rm = rgb && rgb.match(/rgb\((\d+),\s*(\d+),\s*(\d+)\)/);
            if (rm) {
              var hex = function (n) { return ('0' + Number(n).toString(16)).slice(-2); };
              activeColorHex = '#' + hex(rm[1]) + hex(rm[2]) + hex(rm[3]);
            }
          }
          if (pdpInstance) {
            pdpInstance.setProduct(getCurrentMeta());
          }
        }
      });
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    initCursorSpotlight();
    initPdp360Viewer();
    initSideBanners();
    initCustomerNotifications();
    initReviewFiltersAndHelpful();
    initStockNotifyModal();
    initWarrantyBarcodeScanner();
    initVietQrCountdownAndPolling();
    initScrollProgressBar();
    initHolidaySnow();
    initAnnouncementBar();
    initHeroSpotlight();
    initSmartProductFinder();
    initFlashOnlyGridFilter();
    initFlashSaleLivePolling();
    initVoucherBannerModalAndAutofill();
    initFlashDealTimer();
    initFlashSaleBuy();
    initFlashHoldCountdowns();
    initVariantSelectors();
    initDeliveryEstimator();
    initBundleCrossSell();
    initCheckoutExtras();
    initFooterNewsletter();
    initGridDensityToggle();
    initTradeInCalculator();
    initStickyProductBar();
    initMobileDockBindings();
    initHoverImageLazyLoad();
    initMotionPolish();
    initDrawers();
    initQuickAddToCart();
    initLiveSearch();
    initInstallmentCalculator();
    initQuickViewModal();
    initProductGallery();
    initWishlist();
    initCompare();
    initRecentlyViewed();
    initVoucherChips();
    initVoucherApply();
    initQtySteppers();
    initWarrantySampleFill();
    initCheckoutPaymentToggle();
    initShopAiAdvisor();
    initQrFallback();
    initGenericCopyAndOrderFilters();
  });
})();
