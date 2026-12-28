// Form tạo đơn: điền địa chỉ lấy hàng đã lưu và xem phí dự kiến. Cần ward-select.js nạp trước.
const form = document.getElementById('order-form');
const panel = document.getElementById('estimate');
const field = (name) => form.elements[name];
const vnd = (n) => `${n.toLocaleString('en-US')} ₫`;

const saved = document.getElementById('savedAddress');
saved?.addEventListener('change', async () => {
  const d = saved.selectedOptions[0].dataset;
  if (!d.ward) return;
  field('pickupContact').value = d.contact;
  field('pickupPhone').value = d.phone;
  field('pickupAddressLine').value = d.address;
  const province = document.getElementById('pickupProvince');
  province.value = d.province;
  await loadWards(province, d.ward);
  estimate();
});

const goods = document.getElementById('goods');
const blocks = () => [...goods.querySelectorAll('[data-goods]')];
const prefixOf = (i) => (i === 0 ? '' : `more[${i - 1}].`);

const SHARED = ['pickupWardCode', 'deliveryWardCode', 'pickupDate'];
const GOODS = ['goodsType', 'quantity', 'weightKg', 'lengthCm', 'widthCm', 'heightCm', 'serviceType'];
let latest = 0;

// Trả về báo giá của một đơn, hoặc { error } khi chưa đủ dữ liệu hay không tính được
async function quote(prefix) {
  const own = (name) => field(prefix + name);
  const required = [...SHARED.map(field), ...GOODS.map(own)];
  if (required.some((el) => !el.value || !el.checkValidity()) || !own('codAmount').checkValidity()) {
    return { error: 'Fill in the addresses, goods, service and pickup date to see the fee.' };
  }
  try {
    const res = await fetch(form.dataset.quoteUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': field('_csrf').value },
      body: JSON.stringify({
        pickupWardCode: field('pickupWardCode').value,
        pickupAddressLine: field('pickupAddressLine').value || '-', // chưa ảnh hưởng giá nhưng API bắt buộc có
        deliveryWardCode: field('deliveryWardCode').value,
        deliveryAddressLine: field('deliveryAddressLine').value || '-',
        pickupDate: field('pickupDate').value,
        serviceType: own('serviceType').value,
        items: [{
          itemType: own('goodsType').value,
          quantity: own('quantity').value,
          weightKg: own('weightKg').value,
          lengthCm: own('lengthCm').value,
          widthCm: own('widthCm').value,
          heightCm: own('heightCm').value,
        }],
        requirements: document.getElementById(`${prefix}fragile`).checked ? ['FRAGILE'] : [],
        codAmountVnd: own('codAmount').value || 0,
      }),
    });
    const body = await res.json();
    return res.ok ? body : { error: body.message };
  } catch {
    return { error: 'The fee could not be calculated right now. You can still save the order.' };
  }
}

async function estimate() {
  const turn = ++latest;
  const quotes = await Promise.all(blocks().map((_, i) => quote(prefixOf(i))));
  if (turn !== latest) return; // đã có lần tính mới hơn
  if (quotes.length === 1 && quotes[0].error) {
    panel.textContent = quotes[0].error;
    return;
  }
  const table = document.createElement('table');
  table.className = 'table';
  const row = (section, name, amount) => {
    const tr = section.insertRow();
    tr.insertCell().textContent = name;
    const cell = tr.insertCell();
    cell.className = 'num';
    cell.textContent = amount;
    return tr;
  };
  quotes.forEach((q, i) => {
    const lines = table.createTBody();
    if (quotes.length > 1) {
      const title = document.createElement('strong');
      title.textContent = `Order ${i + 1}`;
      row(lines, '', q.error ? '' : vnd(q.totalVnd)).cells[0].append(title);
    }
    if (q.error) row(lines, q.error, '');
    else q.feeLines.forEach((l) => row(lines, l.name, vnd(l.amountVnd)));
  });
  const priced = quotes.filter((q) => !q.error);
  const total = priced.reduce((sum, q) => sum + q.totalVnd, 0);
  const label = quotes.length === 1 ? 'Estimated total' : `Estimated total for ${priced.length} of ${quotes.length} orders`;
  if (priced.length) row(table.createTFoot(), label, vnd(total));
  const note = document.createElement('p');
  note.className = 'field__help';
  note.textContent = priced.length
    ? `Billable weight ${priced.map((q) => `${q.weights.chargeableKg} kg`).join(', ')}, price table ${priced[0].priceTable.code}.` : '';
  panel.replaceChildren(table, note);
}

// ---- nhiều đơn cho một người nhận
const add = document.getElementById('add-order'); // không có khi sửa đơn

// Tên ô phải liền mạch more[0], more[1]... để server đọc đủ
function renumber() {
  const all = blocks();
  all.forEach((block, i) => {
    const rename = (value) => value.replace(/^(_?)(?:more\[\d+\]\.)?/, `$1${prefixOf(i)}`);
    block.querySelectorAll('[name]').forEach((el) => { el.name = rename(el.name); });
    block.querySelectorAll('[id]').forEach((el) => { el.id = rename(el.id); });
    block.querySelectorAll('label[for]').forEach((el) => { el.htmlFor = rename(el.htmlFor); });
    block.querySelectorAll('[aria-describedby]').forEach((el) => el.setAttribute('aria-describedby', rename(el.getAttribute('aria-describedby'))));
    block.querySelector('[data-goods-title]').textContent = all.length === 1 ? 'Goods and service' : `Order ${i + 1}`;
    block.querySelector('[data-goods-remove]').hidden = i === 0;
    block.querySelector('[data-goods-remove]').setAttribute('aria-label', `Remove order ${i + 1}`);
  });
  if (add) add.disabled = all.length >= Number(goods.dataset.max);
}

add?.addEventListener('click', () => {
  const block = blocks()[0].cloneNode(true);
  const service = field('serviceType').value; // cloneNode không giữ lựa chọn của select
  block.querySelectorAll('.is-invalid').forEach((el) => el.classList.remove('is-invalid'));
  block.querySelectorAll('.field__error').forEach((el) => { el.textContent = ''; });
  block.querySelectorAll('input:not([type="hidden"]), select').forEach((el) => {
    if (el.type === 'checkbox') el.checked = false;
    else if (el.name === 'quantity') el.value = '1';
    else el.value = el.name === 'serviceType' ? service : '';
  });
  goods.append(block);
  renumber();
  block.querySelector('select').focus();
  estimate();
});

goods.addEventListener('click', (e) => {
  const button = e.target.closest('[data-goods-remove]');
  if (!button) return;
  button.closest('[data-goods]').remove();
  renumber();
  add?.focus();
  estimate();
});

form.addEventListener('change', (e) => {
  if (e.target !== saved) estimate();
});
renumber();
estimate();
