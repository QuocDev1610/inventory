/**
 * Inventory Pro - Unified Client UI Controller
 * Handles topbar breadcrumb sync, custom confirm modal,
 * toast notifications, low-stock alert badge, AJAX code checks, image previews,
 * interactive menu permission toggles, and AI Chat drawer.
 */
(function (window, document) {
  'use strict';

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

    var tone = type === 'danger' ? 'is-danger' : (type === 'warning' ? 'is-warning' : 'is-success');
    var toastEl = document.createElement('div');
    toastEl.className = 'ui-toast ' + tone;
    toastEl.setAttribute('role', 'status');

    var iconWrap = document.createElement('span');
    iconWrap.className = 'ui-toast-icon';
    iconWrap.setAttribute('aria-hidden', 'true');
    iconWrap.innerHTML = tone === 'is-danger'
      ? '<svg xmlns="http://www.w3.org/2000/svg" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/></svg>'
      : (tone === 'is-warning'
        ? '<svg xmlns="http://www.w3.org/2000/svg" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>'
        : '<svg xmlns="http://www.w3.org/2000/svg" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>');

    var textSpan = document.createElement('span');
    textSpan.className = 'flex-grow-1';
    textSpan.textContent = message;

    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'btn-close btn-sm';
    closeBtn.setAttribute('aria-label', 'Đóng thông báo');
    function dismissToast() {
      if (!toastEl.parentNode) return;
      toastEl.classList.add('is-leaving');
      window.setTimeout(function () { toastEl.remove(); }, 200);
    }
    closeBtn.addEventListener('click', dismissToast);

    toastEl.appendChild(iconWrap);
    toastEl.appendChild(textSpan);
    toastEl.appendChild(closeBtn);
    container.appendChild(toastEl);

    window.setTimeout(dismissToast, 4600);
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
    var cardEl = document.getElementById('uiConfirmModalCard');
    var msgEl = document.getElementById('uiConfirmModalBody');
    var titleEl = document.getElementById('uiConfirmModalTitle');
    var badgeEl = document.getElementById('uiConfirmModalBadge');
    var noteEl = document.getElementById('uiConfirmModalNote');
    var altEl = document.getElementById('uiConfirmModalAlt');
    var cancelBtn = document.getElementById('uiConfirmModalCancel');
    var confirmActionBtn = document.getElementById('uiConfirmModalSubmit');
    if (!modalEl || !msgEl || !confirmActionBtn) return;

    var pendingAction = null;

    function renderMultiline(container, rawText) {
      container.textContent = '';
      var lines = String(rawText || '').replace(/\\n/g, '\n').split(/\n+/).map(function (s) {
        return s.trim();
      }).filter(Boolean);
      if (!lines.length) {
        lines = ['Bạn có chắc chắn muốn thực hiện thao tác này?'];
      }
      lines.forEach(function (line) {
        var p = document.createElement('p');
        p.textContent = line;
        container.appendChild(p);
      });
    }

    function openConfirm(opts, onConfirm) {
      pendingAction = onConfirm;
      var tone = (opts.tone || 'danger').toLowerCase();
      if (tone !== 'warning' && tone !== 'primary') tone = 'danger';

      if (cardEl) {
        cardEl.classList.remove('is-danger', 'is-warning', 'is-primary');
        cardEl.classList.add('is-' + tone);
      }

      if (titleEl) {
        titleEl.textContent = opts.title || 'Xác nhận thao tác';
      }
      renderMultiline(msgEl, opts.message);

      if (badgeEl) {
        if (opts.badge) {
          badgeEl.textContent = opts.badge;
          badgeEl.classList.remove('d-none');
        } else {
          badgeEl.classList.add('d-none');
        }
      }

      if (noteEl) {
        if (opts.note) {
          noteEl.textContent = opts.note;
          noteEl.classList.remove('d-none');
        } else {
          noteEl.classList.add('d-none');
        }
      }

      if (altEl) {
        if (opts.altHref) {
          altEl.setAttribute('href', opts.altHref);
          altEl.textContent = opts.altLabel || 'Xem chi tiết';
          altEl.classList.remove('d-none');
        } else {
          altEl.classList.add('d-none');
        }
      }

      if (cancelBtn) {
        cancelBtn.textContent = opts.cancelLabel || 'Hủy bỏ';
      }

      confirmActionBtn.disabled = false;
      confirmActionBtn.textContent = opts.okLabel || 'Xác nhận';
      confirmActionBtn.classList.remove('btn-danger', 'btn-warning', 'btn-primary');
      confirmActionBtn.classList.add(tone === 'warning' ? 'btn-warning' : (tone === 'primary' ? 'btn-primary' : 'btn-danger'));

      if (window.bootstrap && window.bootstrap.Modal) {
        window.bootstrap.Modal.getOrCreateInstance(modalEl).show();
      } else if (typeof onConfirm === 'function') {
        onConfirm();
      }
    }

    function readOptions(el) {
      return {
        message: el.getAttribute('data-confirm') || 'Bạn có chắc chắn muốn thực hiện thao tác này?',
        title: el.getAttribute('data-confirm-title') || 'Xác nhận thao tác',
        badge: el.getAttribute('data-confirm-badge') || '',
        note: el.getAttribute('data-confirm-note') || '',
        tone: el.getAttribute('data-confirm-tone') || 'danger',
        okLabel: el.getAttribute('data-confirm-ok') || 'Xác nhận',
        cancelLabel: el.getAttribute('data-confirm-cancel') || 'Hủy bỏ',
        altHref: el.getAttribute('data-confirm-alt-href') || '',
        altLabel: el.getAttribute('data-confirm-alt-label') || ''
      };
    }

    document.addEventListener('click', function (e) {
      var trigger = e.target.closest('[data-confirm]');
      if (!trigger || trigger.tagName === 'FORM') return;

      e.preventDefault();
      var href = trigger.getAttribute('href');
      var parentForm = trigger.closest('form');
      var opts = readOptions(trigger);

      if (href && href !== '#' && href !== 'javascript:void(0);') {
        openConfirm(opts, function () {
          window.location.href = href;
        });
      } else if (parentForm) {
        openConfirm(opts, function () {
          parentForm.dataset.confirmBypass = '1';
          parentForm.submit();
        });
      }
    });

    document.addEventListener('submit', function (e) {
      var form = e.target;
      if (!form || !form.matches || !form.matches('form[data-confirm]')) return;
      if (form.dataset.confirmBypass === '1') {
        delete form.dataset.confirmBypass;
        return;
      }
      e.preventDefault();
      openConfirm(readOptions(form), function () {
        form.dataset.confirmBypass = '1';
        form.submit();
      });
    });

    confirmActionBtn.addEventListener('click', function () {
      if (typeof pendingAction === 'function') {
        var fn = pendingAction;
        pendingAction = null;
        confirmActionBtn.disabled = true;
        fn();
      }
    });

    modalEl.addEventListener('hidden.bs.modal', function () {
      pendingAction = null;
      confirmActionBtn.disabled = false;
    });

    window.InventoryUI = window.InventoryUI || {};
    window.InventoryUI.confirm = openConfirm;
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
            btn.setAttribute('aria-pressed', String(granted));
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

  // A lookup must never change the record targeted by the form.
  function initCodeCheck() {
    const button = document.querySelector('[data-code-endpoint]');
    if (!button) return;
    const form = button.form;
    const input = form.querySelector('#code, #userName');
    const label = input.id === 'userName' ? 'Tên đăng nhập' : 'Mã';
    const feedback = form.querySelector('#codeCheckFeedback');
    const identity = form.querySelector('#id');

    function message(text, valid) {
      feedback.className = 'mt-2 small fw-medium ' + (valid ? 'text-success' : 'text-danger');
      feedback.textContent = text;
    }

    input.addEventListener('input', () => feedback.replaceChildren());
    button.addEventListener('click', async () => {
      const code = input.value.trim();
      if (!code) {
        message('Nhập ' + label.toLowerCase() + ' cần kiểm tra.', false);
        input.focus();
        return;
      }
      button.disabled = true;
      button.setAttribute('aria-busy', 'true');
      try {
        const url = new URL(button.dataset.codeEndpoint, location.origin);
        url.searchParams.set('code', code);
        const response = await fetch(url, { headers: { Accept: 'application/json' } });
        const data = await response.json();
        if (input.value.trim() !== code) return;
        if (response.status === 404 && data.success === false) {
          message(label + ' chưa được sử dụng.', true);
        } else if (!response.ok || !(data.code || data.userName)) {
          message('Không thể xác minh thông tin này.', false);
        } else if (identity && data.id && identity.value === String(data.id)) {
          message(label + ' đang dùng cho bản ghi này.', true);
        } else {
          message(label + ' đã được sử dụng. ', false);
          if (Number.isInteger(data.id) && data.id > 0) {
            const link = document.createElement('a');
            link.href = button.dataset.editPath + data.id;
            link.textContent = 'Mở bản ghi hiện có ↗';
            link.target = '_blank';
            link.rel = 'noopener';
            feedback.append(link);
          }
        }
      } catch {
        if (input.value.trim() === code) message('Không thể kiểm tra lúc này.', false);
      } finally {
        button.disabled = false;
        button.removeAttribute('aria-busy');
      }
    });
  }

  function initInvoiceTotal() {
    const total = document.getElementById('invoiceTotalPreview');
    if (!total) return;
    const qty = document.getElementById('qty');
    const price = document.getElementById('price');
    function update() {
      const amount = (qty.valueAsNumber || 0) * (price.valueAsNumber || 0);
      total.textContent = amount.toLocaleString('vi-VN') + ' ₫';
    }
    qty.addEventListener('input', update);
    price.addEventListener('input', update);
    update();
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

  // Order details, dashboard and voucher list share the same feedback.
  function initCopyButtons() {
    document.addEventListener('click', function (event) {
      var btn = event.target.closest('.js-admin-copy, .js-admin-copy-code, .js-dash-copy-code');
      if (!btn || btn.disabled) return;
      var value = btn.dataset.copy || btn.dataset.code;
      if (!value) return;
      function manualCopy() {
        window.prompt('Chọn và sao chép nội dung', value);
      }
      if (!navigator.clipboard || !navigator.clipboard.writeText) return manualCopy();
      navigator.clipboard.writeText(value).then(function () {
        if (!btn.dataset.originalLabel) btn.dataset.originalLabel = btn.textContent;
        window.clearTimeout(btn.copyTimer);
        btn.classList.add('is-copied');
        btn.textContent = 'Đã chép';
        btn.copyTimer = window.setTimeout(function () {
          btn.textContent = btn.dataset.originalLabel;
          btn.classList.remove('is-copied');
        }, 1600);
      }, manualCopy);
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    initCodeCheck();
    initInvoiceTotal();
    bindImagePreview('#multipartFile', '#productPreview');
    initCopyButtons();
    syncTopbarBreadcrumb();
    initFlashToastsAndAlerts();
    initConfirmModal();
    loadLowStockBadge();
    initPermissionToggles();
    initAiChatWidget();
  });

  window.InventoryUI = {
    showToast: showToast
  };
})(window, document);
