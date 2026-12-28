document.querySelectorAll('[data-sender-search]').forEach((picker) => {
  const input = picker.querySelector('[role="combobox"]');
  const value = picker.querySelector('[name="customerId"]');
  const results = picker.querySelector('[role="listbox"]');
  const status = picker.querySelector('[data-search-status]');
  let timer;
  let request;
  let active = -1;
  let options = [];

  function close() {
    results.hidden = true;
    input.setAttribute('aria-expanded', 'false');
    input.removeAttribute('aria-activedescendant');
    active = -1;
  }

  function select(sender) {
    clearTimeout(timer);
    request?.abort();
    input.value = `${sender.code} · ${sender.name}`;
    value.value = sender.id;
    input.setCustomValidity('');
    close();
  }

  function highlight(index) {
    active = index;
    Array.from(results.children).forEach((item, i) => item.setAttribute('aria-selected', String(i === index)));
    input.setAttribute('aria-activedescendant', results.children[index].id);
    results.children[index].scrollIntoView({ block: 'nearest' });
  }

  async function search(term) {
    request = new AbortController();
    const current = request;
    const url = new URL(picker.dataset.searchUrl, window.location.href);
    url.searchParams.set('q', term);
    try {
      const response = await fetch(url, { signal: current.signal });
      if (!response.ok) throw new Error('Search failed');
      const senders = await response.json();
      if (current.signal.aborted || input.value.trim() !== term) return;
      options = senders;
      results.replaceChildren();
      active = -1;
      input.removeAttribute('aria-activedescendant');
      status.textContent = senders.length ? `${senders.length} sender suggestions` : 'No senders found';
      senders.forEach((sender, index) => {
        const item = document.createElement('li');
        item.id = `${results.id}-${index}`;
        item.setAttribute('role', 'option');
        item.setAttribute('aria-selected', 'false');
        item.textContent = `${sender.code} · ${sender.name}`;
        item.addEventListener('pointerdown', (event) => event.preventDefault());
        item.addEventListener('click', () => select(sender));
        results.append(item);
      });
      results.hidden = !senders.length;
      input.setAttribute('aria-expanded', String(Boolean(senders.length)));
    } catch (error) {
      if (error.name !== 'AbortError') status.textContent = 'Sender search unavailable';
    }
  }

  input.addEventListener('input', () => {
    clearTimeout(timer);
    request?.abort();
    value.value = '';
    const term = input.value.trim();
    input.setCustomValidity(term ? 'Select a sender from the suggestions.' : '');
    close();
    if (term.length >= 1) timer = setTimeout(() => search(term), 250);
  });
  input.addEventListener('focus', () => {
    const term = value.value ? '' : input.value.trim();
    search(term);
  });
  input.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      clearTimeout(timer);
      request?.abort();
      close();
    } else if (!results.hidden && options.length) {
      if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
        event.preventDefault();
        highlight((active + (event.key === 'ArrowDown' ? 1 : active < 0 ? 0 : -1) + options.length) % options.length);
      } else if (event.key === 'Enter' && active >= 0) {
        event.preventDefault();
        select(options[active]);
      }
    }
  });
  input.addEventListener('blur', () => {
    clearTimeout(timer);
    request?.abort();
    close();
  });
});
