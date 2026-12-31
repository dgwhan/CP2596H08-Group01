// Formats VND for display while submitting a decimal value to the server.
(() => {
  const fields = new WeakMap();

  const displayValue = (value) => {
    const [whole, fraction] = String(value ?? '').split('.');
    const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    return fraction === undefined ? grouped : `${grouped},${fraction}`;
  };

  const initialize = (input) => {
    if (fields.has(input) || !input.name) return;
    const initial = input.value;
    const minimum = input.getAttribute('min');
    const maximum = input.getAttribute('max');
    const step = input.getAttribute('step') || '0.01';
    const decimals = step === 'any' ? 2 : (step.split('.')[1] || '').length;
    const allowNegative = minimum === null || Number(minimum) < 0;
    const submitted = document.createElement('input');
    submitted.type = 'hidden';
    submitted.name = input.name;
    submitted.disabled = input.disabled;
    input.removeAttribute('name');
    input.type = 'text';
    input.inputMode = decimals ? 'decimal' : 'numeric';
    input.autocomplete = 'off';
    input.after(submitted);

    const validate = (value) => {
      if (!value || value === '-') return '';
      const number = Number(value);
      if (!Number.isFinite(number)) return 'Enter a valid amount.';
      if (minimum !== null && number < Number(minimum)) return `Minimum: ${displayValue(minimum)}.`;
      if (maximum !== null && number > Number(maximum)) return `Maximum: ${displayValue(maximum)}.`;
      return '';
    };

    const update = () => {
      const caret = input.selectionStart ?? input.value.length;
      const digitsBefore = (input.value.slice(0, caret).match(/\d/g) || []).length;
      const negative = allowNegative && input.value.trimStart().startsWith('-');
      const [integer, ...fractions] = input.value.replace(/\./g, '').split(',');
      const whole = integer.replace(/\D/g, '').replace(/^0+(?=\d)/, '');
      const fraction = fractions.join('').replace(/\D/g, '').slice(0, decimals);
      const hasComma = decimals > 0 && fractions.length > 0;
      const canonical = `${negative ? '-' : ''}${whole}${hasComma ? `.${fraction}` : ''}`;
      input.value = displayValue(canonical);
      submitted.value = whole || fraction ? canonical.replace(/\.$/, '') : '';
      input.setCustomValidity(validate(submitted.value));
      let position = 0;
      let count = 0;
      while (position < input.value.length && count < digitsBefore) {
        if (/\d/.test(input.value[position])) count++;
        position++;
      }
      if (input.value.endsWith(',') && caret >= input.value.length) position = input.value.length;
      input.setSelectionRange(position, position);
    };

    const setValue = (value) => {
      submitted.value = String(value ?? '');
      input.value = displayValue(submitted.value);
      input.setCustomValidity(validate(submitted.value));
    };
    fields.set(input, { setValue, submitted });
    setValue(initial);
    input.addEventListener('input', update);
    input.form?.addEventListener('reset', () => {
      setTimeout(() => setValue(initial), 0);
    });
    input.form?.addEventListener('submit', () => { submitted.disabled = input.disabled; });
  };

  window.KargoMoneyInput = {
    setValue(input, value) {
      if (!input) return;
      const field = fields.get(input);
      if (field) field.setValue(value);
      else input.value = value ?? '';
      input.dispatchEvent(new Event('input', { bubbles: true }));
    },
    getValue(input) { return fields.get(input)?.submitted.value ?? input?.value ?? ''; },
  };

  document.querySelectorAll('input[data-money-input]').forEach(initialize);
})();
