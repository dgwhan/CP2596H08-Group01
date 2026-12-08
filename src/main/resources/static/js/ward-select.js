// Chọn tỉnh thì tải xã/phường tương ứng từ danh mục trong DB.
const province = document.getElementById('provinceId');
const ward = document.getElementById('wardId');
province.addEventListener('change', async () => {
  ward.replaceChildren(new Option('Choose a ward', ''));
  if (!province.value) return;
  const res = await fetch(`${province.dataset.url}?provinceId=${province.value}`);
  if (!res.ok) return;
  for (const w of await res.json()) ward.add(new Option(w.name, w.id));
});
