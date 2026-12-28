document.querySelectorAll('[data-contract-search]').forEach((picker) => {
  const input = picker.querySelector('[role="combobox"]');
  const value = picker.querySelector('[name="contractId"]');
  const results = picker.querySelector('[role="listbox"]');
  const status = picker.querySelector('[data-search-status]');
  const form = picker.closest('form');
  const senderInput = form.querySelector('[name="customerId"]');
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

  function select(contract) {
    clearTimeout(timer);
    request?.abort();
    input.value = contract.contractNo;
    value.value = contract.id;
    input.setCustomValidity('');
    close();
  }

  function highlight(index) {
    active = index;
    Array.from(results.children).forEach((item, itemIndex) => {
      item.setAttribute('aria-selected', String(itemIndex === index));
    });
    input.setAttribute('aria-activedescendant', results.children[index].id);
    results.children[index].scrollIntoView({ block: 'nearest' });
  }

  async function search(term) {
    const customerId = form.querySelector('[name="customerId"]').value;
    if (!customerId) {
      status.textContent = 'Choose a sender first';
      return;
    }
    request = new AbortController();
    const current = request;
    const url = new URL(picker.dataset.searchUrl, window.location.href);
    url.searchParams.set('customerId', customerId);
    url.searchParams.set('q', term);
    try {
      const response = await fetch(url, { signal: current.signal });
      if (!response.ok) throw new Error('Contract search failed');
      const contracts = await response.json();
      if (current.signal.aborted || input.value.trim() !== term) return;
      options = contracts;
      results.replaceChildren();
      active = -1;
      input.removeAttribute('aria-activedescendant');
      status.textContent = contracts.length ? `${contracts.length} contract suggestions` : 'No contracts found';
      contracts.forEach((contract, index) => {
        const item = document.createElement('li');
        item.id = `${results.id}-${index}`;
        item.setAttribute('role', 'option');
        item.setAttribute('aria-selected', 'false');
        item.textContent = contract.contractNo;
        item.addEventListener('pointerdown', (event) => event.preventDefault());
        item.addEventListener('click', () => select(contract));
        results.append(item);
      });
      results.hidden = !contracts.length;
      input.setAttribute('aria-expanded', String(Boolean(contracts.length)));
    } catch (error) {
      if (error.name !== 'AbortError') status.textContent = 'Contract search unavailable';
    }
  }

  input.addEventListener('input', () => {
    clearTimeout(timer);
    request?.abort();
    value.value = '';
    const term = input.value.trim();
    input.setCustomValidity('');
    close();
    if (term.length >= 1) timer = setTimeout(() => search(term), 180);
  });
  input.addEventListener('focus', () => search(input.value.trim()));
  senderInput.addEventListener('input', () => {
    value.value = '';
    input.value = '';
    input.setCustomValidity('');
    close();
  });
  input.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      clearTimeout(timer);
      request?.abort();
      close();
    } else if (!results.hidden && options.length) {
      if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
        event.preventDefault();
        const step = event.key === 'ArrowDown' ? 1 : -1;
        highlight((active + step + options.length) % options.length);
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
