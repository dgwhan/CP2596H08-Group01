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

const PRICED = ['pickupWardCode', 'deliveryWardCode', 'pickupDate', 'goodsType', 'quantity',
  'weightKg', 'lengthCm', 'widthCm', 'heightCm', 'serviceType'];
let latest = 0;

async function estimate() {
  const turn = ++latest;
  if (PRICED.some((n) => !field(n).value || !field(n).checkValidity()) || !field('codAmount').checkValidity()) {
    panel.textContent = 'Fill in the addresses, goods, service and pickup date to see the fee.';
    return;
  }
  let res;
  let body;
  try {
    res = await fetch(form.dataset.quoteUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': field('_csrf').value },
      body: JSON.stringify({
        pickupWardCode: field('pickupWardCode').value,
        pickupAddressLine: field('pickupAddressLine').value || '-', // chưa ảnh hưởng giá nhưng API bắt buộc có
        deliveryWardCode: field('deliveryWardCode').value,
        deliveryAddressLine: field('deliveryAddressLine').value || '-',
        pickupDate: field('pickupDate').value,
        serviceType: field('serviceType').value,
        items: [{
          itemType: field('goodsType').value,
          quantity: field('quantity').value,
          weightKg: field('weightKg').value,
          lengthCm: field('lengthCm').value,
          widthCm: field('widthCm').value,
          heightCm: field('heightCm').value,
        }],
        requirements: document.getElementById('fragile').checked ? ['FRAGILE'] : [],
        codAmountVnd: field('codAmount').value || 0,
      }),
    });
    body = await res.json();
  } catch {
    if (turn === latest) panel.textContent = 'The fee could not be calculated right now. You can still save the order.';
    return;
  }
  if (turn !== latest) return; // đã có lần tính mới hơn
  if (!res.ok) {
    panel.textContent = body.message;
    return;
  }
  const table = document.createElement('table');
  table.className = 'table';
  const row = (section, name, amount) => {
    const tr = section.insertRow();
    tr.insertCell().textContent = name;
    const cell = tr.insertCell();
    cell.className = 'num';
    cell.textContent = vnd(amount);
  };
  const lines = table.createTBody();
  body.feeLines.forEach((l) => row(lines, l.name, l.amountVnd));
  row(table.createTFoot(), 'Estimated total', body.totalVnd);
  const note = document.createElement('p');
  note.className = 'field__help';
  note.textContent = `Billable weight ${body.weights.chargeableKg} kg, price table ${body.priceTable.code}.`;
  panel.replaceChildren(table, note);
}

form.addEventListener('change', (e) => {
  if (e.target !== saved) estimate();
});
estimate();
