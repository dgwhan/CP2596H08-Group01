// Chọn tỉnh thì tải xã/phường tương ứng từ danh mục trong DB.
// <select data-ward="id ô xã/phường" data-url="...">; ô xã/phường dùng id, hoặc mã khi có data-key="code".
async function loadWards(province, selected = '') {
  const ward = document.getElementById(province.dataset.ward);
  ward.replaceChildren(new Option('Choose a ward', ''));
  const id = province.value;
  if (!id) return;
  const res = await fetch(`${province.dataset.url}?provinceId=${id}`);
  if (!res.ok) return;
  const wards = await res.json();
  if (province.value !== id) return; // đã đổi tỉnh khác trong lúc chờ
  for (const w of wards) ward.add(new Option(w.name, w[ward.dataset.key || 'id']));
  ward.value = selected;
}
document.querySelectorAll('select[data-ward]').forEach((p) => p.addEventListener('change', () => loadWards(p)));
