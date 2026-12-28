// Hành vi dùng chung cho trang làm việc: mở/đóng sidebar trên màn hình nhỏ, đóng menu thả khi bấm ra ngoài.
(() => {
  const app = document.querySelector('.app');
  const toggle = document.querySelector('[data-nav-toggle]');

  if (app && toggle) {
    const setOpen = (open) => {
      app.classList.toggle('is-nav-open', open);
      toggle.setAttribute('aria-expanded', String(open));
      toggle.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
      if (open) document.querySelector('#sidebar a')?.focus();
    };
    toggle.addEventListener('click', () => setOpen(!app.classList.contains('is-nav-open')));
    document.querySelector('.sidebar-overlay')?.addEventListener('click', () => setOpen(false));
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && app.classList.contains('is-nav-open')) {
        setOpen(false);
        toggle.focus();
      }
    });
  }

  document.querySelectorAll('[data-sidebar-tree-toggle]').forEach((button) => {
    const children = document.getElementById(button.getAttribute('aria-controls'));
    if (!children) return;
    button.addEventListener('click', () => {
      const expanded = button.getAttribute('aria-expanded') === 'true';
      button.setAttribute('aria-expanded', String(!expanded));
      children.hidden = expanded;
      button.closest('.sidebar__tree')?.classList.toggle('is-expanded', !expanded);
    });
  });

  document.addEventListener('click', (e) => {
    document.querySelectorAll('details.dropdown[open]').forEach((d) => {
      if (!d.contains(e.target)) d.open = false;
    });
  });
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    document.querySelectorAll('details.dropdown[open]').forEach((d) => {
      d.open = false;
      d.querySelector('summary')?.focus();
    });
  });

  // Modal xác nhận: <dialog> tự giữ focus, đóng bằng Esc và trả focus về nút đã mở.
  document.addEventListener('click', (e) => {
    const opener = e.target.closest('[data-dialog-open]');
    if (opener) document.getElementById(opener.dataset.dialogOpen).showModal();
    e.target.closest('[data-dialog-close]')?.closest('dialog').close();
    e.target.closest('[data-toast-close]')?.closest('.toast')?.remove();
  });

  document.querySelectorAll('dialog[data-dialog-open-on-load="true"]').forEach((dialog) => {
    if (!dialog.open) dialog.showModal();
  });

  // Chống gửi đúp form POST. Trang được khôi phục từ bfcache thì cho gửi lại.
  document.addEventListener('submit', (e) => {
    if (e.defaultPrevented || e.target.method !== 'post') return;
    if (e.target.dataset.sending) e.preventDefault();
    e.target.dataset.sending = 'true';
  });
  window.addEventListener('pageshow', () => {
    document.querySelectorAll('form[data-sending]').forEach((f) => delete f.dataset.sending);
  });
})();
