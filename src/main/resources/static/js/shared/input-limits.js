// Chặn ký tự sai và số quá dài ngay khi gõ hoặc dán. Giới hạn đọc từ thuộc tính của ô, server vẫn kiểm tra lại.
// - type="number": min quyết định có dấu trừ không, step quyết định số chữ số thập phân, max quyết định số chữ số nguyên.
// - data-allow="0-9": ô chữ chỉ nhận các ký tự trong nhóm này, maxlength giới hạn độ dài.
(() => {
  const NUMBER = 'input[type="number"]';
  const ALLOW = 'input[data-allow]';
  const before = new WeakMap(); // giá trị ngay trước lần gõ, để hoàn lại khi vượt giới hạn

  const decimalsOf = (el) => (el.step.split('.')[1] || '').length;
  const parts = (value) => {
    const [whole, fraction = ''] = value.replace('-', '').split('.');
    return { whole: whole.length, fraction: fraction.length };
  };

  document.addEventListener('beforeinput', (e) => {
    const el = e.target;
    if (el.matches?.(NUMBER)) {
      before.set(el, el.value);
      const allowed = `0-9${decimalsOf(el) ? '.,' : ''}${el.min !== '' && Number(el.min) >= 0 ? '' : '\\-'}`;
      if (e.data && new RegExp(`[^${allowed}]`).test(e.data)) e.preventDefault();
    } else if (el.matches?.(ALLOW) && e.data && e.inputType === 'insertText'
        && !new RegExp(`[${el.dataset.allow}]`).test(e.data)) {
      e.preventDefault();
    }
  });

  // capture: hoàn lại trước khi script khác của trang đọc giá trị
  document.addEventListener('input', (e) => {
    const el = e.target;
    if (el.matches?.(NUMBER) && e.inputType?.startsWith('insert') && el.value !== '') {
      const old = before.get(el) ?? '';
      const now = parts(el.value);
      const was = parts(old);
      // giá trị có sẵn dài hơn giới hạn thì vẫn cho sửa, chỉ không cho dài thêm
      const maxWhole = el.max === '' ? Infinity : parts(el.max).whole;
      if (now.whole > Math.max(maxWhole, was.whole) || now.fraction > Math.max(decimalsOf(el), was.fraction)) el.value = old;
    } else if (el.matches?.(ALLOW) && !e.isComposing) {
      // bộ gõ tiếng Việt và bàn phím điện thoại không chặn được ở beforeinput
      const clean = el.value.replace(new RegExp(`[^${el.dataset.allow}]`, 'g'), '');
      if (clean !== el.value) el.value = clean;
    }
  }, true);

  // Dán "0912 345 678" vào ô số điện thoại: bỏ ký tự thừa trước, để maxlength không cắt mất chữ số thật
  document.addEventListener('paste', (e) => {
    const el = e.target;
    if (!el.matches?.(ALLOW) || el.readOnly) return;
    e.preventDefault();
    const text = e.clipboardData.getData('text').replace(new RegExp(`[^${el.dataset.allow}]`, 'g'), '');
    const room = el.maxLength < 0 ? text.length : el.maxLength - el.value.length + (el.selectionEnd - el.selectionStart);
    el.setRangeText(text.slice(0, Math.max(room, 0)), el.selectionStart, el.selectionEnd, 'end');
    el.dispatchEvent(new Event('input', { bubbles: true }));
  });

  // Không có max thì ô ngày cho gõ năm tới 6 chữ số
  document.querySelectorAll('input[type="date"]:not([max])').forEach((el) => { el.max = '9999-12-31'; });
})();
