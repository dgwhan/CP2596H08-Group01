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
})();
