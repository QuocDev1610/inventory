/**
 * Inventory Pro - Unified Client UI Controller
 * Handles active sidebar highlight, topbar breadcrumb sync, custom confirm modal,
 * toast notifications, low-stock alert badge, AJAX code checks, image previews,
 * interactive menu permission toggles, and AI Chat drawer.
 */
(function (window, document) {
  'use strict';

  function initSidebarActiveState() {
    var currentPath = window.location.pathname;
    var menuItems = document.querySelectorAll('#layout-menu .menu-item');
    if (!menuItems.length) return;

    menuItems.forEach(function (item) {
      item.classList.remove('active', 'open');
    });

    var links = document.querySelectorAll('#layout-menu a.menu-link');
    var bestMatch = null;
    var bestLength = -1;

    links.forEach(function (link) {
      var href = link.getAttribute('href');
      if (!href || href === 'javascript:void(0);' || href === '#') return;

      var cleanHref = href.split('?')[0].replace(/\/+$/, '');
      var cleanPath = currentPath.replace(/\/+$/, '');

      var matched = cleanPath === cleanHref ||
        (cleanHref && cleanPath.startsWith(cleanHref + '/')) ||
        (cleanHref.endsWith('/list') && cleanPath.startsWith(cleanHref.slice(0, -5) + '/'));

      if (matched && cleanHref.length > bestLength) {
        bestMatch = link;
        bestLength = cleanHref.length;
      }
    });

    if (bestMatch) {
      var item = bestMatch.closest('.menu-item');
      while (item) {
        item.classList.add('active');
        if (item.querySelector('.menu-sub')) {
          item.classList.add('open');
        }
        item = item.parentElement ? item.parentElement.closest('.menu-item') : null;
      }
    }
  }

  function syncTopbarBreadcrumb() {
    var target = document.getElementById('uiBreadcrumbCurrent');
    if (!target) return;
    var heading = document.querySelector('h1[data-breadcrumb], h1.ui-page-title');
    if (heading) {
      var customLabel = heading.getAttribute('data-breadcrumb');
      target.textContent = (customLabel && customLabel.trim()) ? customLabel.trim() : heading.textContent.trim();
    } else if (document.title) {
      target.textContent = document.title.split('|')[0].trim();
    }
  }

  function showToast(type, message) {
    var container = document.getElementById('uiToastContainer');
    if (!container || !message) return;

    var toastEl = document.createElement('div');
    toastEl.className = 'ui-toast ' + (type === 'danger' ? 'is-danger' : 'is-success');
    toastEl.setAttribute('role', 'status');

    var textSpan = document.createElement('span');
    textSpan.textContent = message;

    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'btn-close btn-sm';
    closeBtn.setAttribute('aria-label', 'Đóng thông báo');
    closeBtn.addEventListener('click', function () {
      toastEl.remove();
    });

    toastEl.appendChild(textSpan);
    toastEl.appendChild(closeBtn);
    container.appendChild(toastEl);

    window.setTimeout(function () {
      toastEl.remove();
    }, 4500);
  }

  function initFlashToastsAndAlerts() {
    var flashSuccess = document.getElementById('uiFlashSuccessText');
    var flashError = document.getElementById('uiFlashErrorText');
    if (flashSuccess && flashSuccess.textContent.trim()) {
      showToast('success', flashSuccess.textContent.trim());
    }
    if (flashError && flashError.textContent.trim()) {
      showToast('danger', flashError.textContent.trim());
    }

    var alerts = document.querySelectorAll('.ui-auto-dismiss');
    if (!alerts.length) return;
    window.setTimeout(function () {
      alerts.forEach(function (alertEl) {
        if (window.bootstrap && window.bootstrap.Alert) {
          window.bootstrap.Alert.getOrCreateInstance(alertEl).close();
        } else {
          alertEl.remove();
        }
      });
    }, 5000);
  }

  function initConfirmModal() {
    var modalEl = document.getElementById('uiConfirmModal');
    var msgEl = document.getElementById('uiConfirmModalBody');
    var titleEl = document.getElementById('uiConfirmModalTitle');
    var confirmActionBtn = document.getElementById('uiConfirmModalSubmit');
    if (!modalEl || !msgEl || !confirmActionBtn) return;

    var pendingHref = null;

    document.addEventListener('click', function (e) {
      var trigger = e.target.closest('[data-confirm]');
      if (!trigger) return;

      e.preventDefault();
      pendingHref = trigger.getAttribute('href');
      msgEl.textContent = trigger.getAttribute('data-confirm') || 'Bạn có chắc chắn muốn thực hiện thao tác này?';
      if (titleEl) {
        titleEl.textContent = trigger.getAttribute('data-confirm-title') || 'Xác nhận thao tác';
      }

      var modal = window.bootstrap.Modal.getOrCreateInstance(modalEl);
      modal.show();
    });

    confirmActionBtn.addEventListener('click', function () {
      if (pendingHref) {
        confirmActionBtn.disabled = true;
        window.location.href = pendingHref;
      }
    });
  }

  function loadLowStockBadge() {
    var badge = document.getElementById('uiNavbarAlertCount');
    if (!badge) return;

    fetch('/api/dashboard/alerts-summary', {
      method: 'GET',
      headers: { 'Accept': 'application/json' }
    })
      .then(function (res) {
        if (!res.ok) return null;
        return res.json();
      })
      .then(function (data) {
        if (data && typeof data.totalAlerts === 'number' && data.totalAlerts > 0) {
          badge.textContent = data.totalAlerts > 99 ? '99+' : String(data.totalAlerts);
          badge.classList.remove('d-none');
        }
      })
      .catch(function () {});
  }

  function initPermissionToggles() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-role-id][data-menu-id]');
      if (!btn) return;

      var roleId = btn.getAttribute('data-role-id');
      var menuId = btn.getAttribute('data-menu-id');
      btn.disabled = true;

      var formBody = new URLSearchParams();
      formBody.append('roleId', roleId);
      formBody.append('menuId', menuId);

      fetch('/menu/toggle-auth', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
          'Accept': 'application/json'
        },
        body: formBody.toString()
      })
        .then(function (res) {
          return res.json().then(function (data) {
            return { ok: res.ok, data: data };
          });
        })
        .then(function (result) {
          if (result.ok && result.data && result.data.success) {
            var granted = result.data.permission === 1;
            btn.className = 'ui-badge ui-perm-toggle ' + (granted ? 'ui-badge-success' : 'ui-badge-neutral');
            btn.textContent = granted ? 'Cho phép' : 'Không';
            showToast('success', result.data.message || 'Đã cập nhật quyền menu.');
          } else {
            showToast('danger', (result.data && result.data.message) || 'Không thể cập nhật quyền.');
          }
        })
        .catch(function () {
          showToast('danger', 'Lỗi kết nối khi cập nhật phân quyền.');
        })
        .finally(function () {
          btn.disabled = false;
        });
    });
  }

  function showCodeFeedback(container, isSuccess, message) {
    if (!container) return;
    container.className = 'mt-2 small fw-medium ' + (isSuccess ? 'text-success' : 'text-danger');
    container.textContent = message;
  }

  function bindCodeLookup(options) {
    var btn = document.querySelector(options.buttonSelector);
    var input = document.querySelector(options.inputSelector);
    var feedback = options.feedbackSelector ? document.querySelector(options.feedbackSelector) : null;
    if (!btn || !input) return;

    btn.addEventListener('click', function () {
      var code = input.value ? input.value.trim() : '';
      if (!code) {
        showCodeFeedback(feedback, false, options.emptyMessage || 'Vui lòng nhập mã cần kiểm tra.');
        input.focus();
        return;
      }

      var originalHtml = btn.innerHTML;
      btn.disabled = true;
      btn.innerHTML = '<span class="spinner-border spinner-border-sm" role="status" aria-hidden="true"></span> Đang tìm';

      fetch(options.endpoint + '?code=' + encodeURIComponent(code), {
        method: 'GET',
        headers: { 'Accept': 'application/json' }
      })
        .then(function (res) {
          if (res.status === 401 || res.status === 403) {
            throw new Error('Bạn không có quyền thực hiện thao tác kiểm tra này.');
          }
          return res.json().then(function (data) {
            return { ok: res.ok, data: data };
          });
        })
        .then(function (result) {
          if (result.ok && result.data) {
            if (typeof options.onFound === 'function') {
              options.onFound(result.data);
            }
            var okMsg = options.foundMessage || 'Đã tìm thấy bản ghi hiện có và điền thông tin tương ứng.';
            showCodeFeedback(feedback, true, okMsg);
            showToast('success', okMsg);
          } else {
            var msg = (result.data && result.data.message) ? result.data.message : 'Mã chưa tồn tại, bạn có thể tạo mới.';
            showCodeFeedback(feedback, false, msg);
          }
        })
        .catch(function (err) {
          showCodeFeedback(feedback, false, err.message || 'Không thể kiểm tra mã lúc này.');
        })
        .finally(function () {
          btn.disabled = false;
          btn.innerHTML = originalHtml;
        });
    });
  }

  function bindImagePreview(inputSelector, previewSelector) {
    var input = document.querySelector(inputSelector);
    var preview = document.querySelector(previewSelector);
    if (!input || !preview) return;

    input.addEventListener('change', function () {
      var file = input.files && input.files[0];
      if (!file) return;
      var reader = new FileReader();
      reader.onload = function (e) {
        preview.src = e.target.result;
        preview.classList.remove('d-none');
      };
      reader.readAsDataURL(file);
    });
  }

  function initAiChatWidget() {
    var fab = document.getElementById('uiAiFab');
    var drawer = document.getElementById('uiAiDrawer');
    var closeBtn = document.getElementById('uiAiClose');
    var form = document.getElementById('uiAiForm');
    var input = document.getElementById('uiAiInput');
    var messagesEl = document.getElementById('uiAiMessages');
    var sendBtn = document.getElementById('uiAiSendBtn');

    if (!fab || !drawer || !form || !input || !messagesEl) return;

    function appendMessage(text, isUser) {
      var bubble = document.createElement('div');
      bubble.className = 'ui-ai-msg ' + (isUser ? 'is-user' : 'is-bot');
      bubble.textContent = text;
      messagesEl.appendChild(bubble);
      messagesEl.scrollTop = messagesEl.scrollHeight;
      return bubble;
    }

    fab.addEventListener('click', function () {
      var willOpen = !drawer.classList.contains('is-open');
      drawer.classList.toggle('is-open', willOpen);
      fab.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
      if (willOpen) {
        window.setTimeout(function () { input.focus(); }, 60);
      }
    });

    if (closeBtn) {
      closeBtn.addEventListener('click', function () {
        drawer.classList.remove('is-open');
        fab.setAttribute('aria-expanded', 'false');
      });
    }

    function submitAiQuestion(question) {
      if (!question) return;

      appendMessage(question, true);
      input.value = '';
      if (sendBtn) sendBtn.disabled = true;

      var pendingBubble = appendMessage('Đang xử lý câu hỏi...', false);

      fetch('/api/ai/chat', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
        },
        body: JSON.stringify({ message: question })
      })
        .then(function (res) {
          return res.json().then(function (payload) {
            return { ok: res.ok, payload: payload };
          });
        })
        .then(function (result) {
          if (result.ok && result.payload && result.payload.success && result.payload.data && result.payload.data.answer) {
            pendingBubble.textContent = result.payload.data.answer;
          } else {
            pendingBubble.textContent = (result.payload && result.payload.message)
              ? result.payload.message
              : 'Trợ lý AI hiện không phản hồi được. Vui lòng thử lại.';
          }
        })
        .catch(function () {
          pendingBubble.textContent = 'Không thể kết nối tới máy chủ trợ lý AI.';
        })
        .finally(function () {
          if (sendBtn) sendBtn.disabled = false;
          messagesEl.scrollTop = messagesEl.scrollHeight;
        });
    }

    drawer.querySelectorAll('[data-ai-prompt]').forEach(function (chipBtn) {
      chipBtn.addEventListener('click', function () {
        var promptText = chipBtn.getAttribute('data-ai-prompt');
        if (promptText && (!sendBtn || !sendBtn.disabled)) {
          submitAiQuestion(promptText.trim());
        }
      });
    });

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      var question = input.value ? input.value.trim() : '';
      submitAiQuestion(question);
    });
  }

  function initProductViewToggle() {
    var gridEl = document.getElementById('uiProductGridView');
    var tableEl = document.getElementById('uiProductTableView');
    var buttons = document.querySelectorAll('[data-view-mode]');
    if (!gridEl || !tableEl || !buttons.length) return;

    var storageKey = gridEl.getAttribute('data-view-key') || 'inventory_product_view';

    function applyMode(mode) {
      var isTable = mode === 'table';
      gridEl.classList.toggle('d-none', isTable);
      tableEl.classList.toggle('d-none', !isTable);
      buttons.forEach(function (btn) {
        var active = btn.getAttribute('data-view-mode') === (isTable ? 'table' : 'grid');
        btn.classList.toggle('is-active', active);
        btn.setAttribute('aria-pressed', active ? 'true' : 'false');
      });
    }

    var saved = 'grid';
    try {
      var stored = window.localStorage.getItem(storageKey);
      if (stored === 'table' || stored === 'grid') saved = stored;
    } catch (e) {}
    applyMode(saved);

    buttons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var mode = btn.getAttribute('data-view-mode') || 'grid';
        applyMode(mode);
        try { window.localStorage.setItem(storageKey, mode); } catch (e) {}
      });
    });
  }

  function initCategoryQuickFilter() {
    var tabsHost = document.getElementById('uiCategoryTabs');
    var gridItems = document.querySelectorAll('#uiProductGridView [data-product-category]');
    var tableRows = document.querySelectorAll('#uiProductTableView tbody tr[data-product-category]');
    if (!tabsHost || !gridItems.length) return;

    var counts = {};
    var order = [];
    gridItems.forEach(function (el) {
      var cate = (el.getAttribute('data-product-category') || 'Khác').trim();
      if (!Object.prototype.hasOwnProperty.call(counts, cate)) {
        counts[cate] = 0;
        order.push(cate);
      }
      counts[cate] += 1;
    });

    if (order.length <= 1) return;

    function createTab(label, value, count, isActive) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'ui-cate-tab' + (isActive ? ' is-active' : '');
      btn.setAttribute('data-cate-filter', value);
      btn.setAttribute('aria-pressed', isActive ? 'true' : 'false');

      var txt = document.createElement('span');
      txt.textContent = label;
      var num = document.createElement('span');
      num.className = 'ui-cate-tab-count';
      num.textContent = String(count);

      btn.appendChild(txt);
      btn.appendChild(num);
      return btn;
    }

    tabsHost.innerHTML = '';
    tabsHost.appendChild(createTab('Tất cả', '__ALL__', gridItems.length, true));
    order.forEach(function (cate) {
      tabsHost.appendChild(createTab(cate, cate, counts[cate], false));
    });

    tabsHost.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-cate-filter]');
      if (!btn) return;
      var selected = btn.getAttribute('data-cate-filter');

      tabsHost.querySelectorAll('[data-cate-filter]').forEach(function (b) {
        var active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', active ? 'true' : 'false');
      });

      gridItems.forEach(function (el) {
        var cate = (el.getAttribute('data-product-category') || 'Khác').trim();
        el.classList.toggle('d-none', selected !== '__ALL__' && cate !== selected);
      });

      tableRows.forEach(function (row) {
        var cate = (row.getAttribute('data-product-category') || 'Khác').trim();
        row.classList.toggle('d-none', selected !== '__ALL__' && cate !== selected);
      });
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    initSidebarActiveState();
    syncTopbarBreadcrumb();
    initFlashToastsAndAlerts();
    initConfirmModal();
    loadLowStockBadge();
    initPermissionToggles();
    initAiChatWidget();
    initProductViewToggle();
    initCategoryQuickFilter();
  });

  window.InventoryUI = {
    bindCodeLookup: bindCodeLookup,
    bindImagePreview: bindImagePreview,
    showToast: showToast
  };
})(window, document);
