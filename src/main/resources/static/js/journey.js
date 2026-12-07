// Mục "five legs" ở landing: cuộn trang đổi video và thẻ chặng; mỗi 1/5 quãng cuộn là một chặng.
// Chỉ video đang hiện được phát, và dừng khi mục ra khỏi màn hình. Giảm chuyển động: chỉ hiện poster, dừng cả video hero.
(() => {
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const hero = document.querySelector('.hero__video');
  if (still && hero) { hero.removeAttribute('autoplay'); hero.pause(); }

  const section = document.getElementById('journey');
  if (!section) return;
  const stops = [...section.querySelectorAll('.route__stop')];
  const clips = [...section.querySelectorAll('.journey__frame video')];
  const bar = section.querySelector('.journey__progress span');
  section.classList.add('journey--live');

  let active = -1, playing = null, queued = false;
  const play = (clip) => {
    if (clip === playing) return;
    if (playing) playing.pause();
    playing = clip;
    if (clip) { clip.preload = 'auto'; clip.play().catch(() => {}); } // trình duyệt chặn tự phát thì giữ poster
  };
  const update = () => {
    queued = false;
    const rect = section.getBoundingClientRect();
    const total = section.offsetHeight - innerHeight;
    const p = total > 0 ? Math.min(1, Math.max(0, -rect.top / total)) : 0;
    const idx = Math.min(stops.length - 1, Math.floor(p * stops.length));
    if (idx !== active) {
      active = idx;
      stops.forEach((s, i) => {
        s.classList.toggle('is-active', i === idx);
        s.classList.toggle('is-done', i < idx);
        if (i === idx) s.setAttribute('aria-current', 'step'); else s.removeAttribute('aria-current');
      });
      clips.forEach((v, i) => v.classList.toggle('is-active', i === idx));
      if (clips[idx + 1]) clips[idx + 1].preload = 'auto'; // tải trước chặng kế để đổi không bị trống
    }
    const visible = rect.bottom > 0 && rect.top < innerHeight;
    if (!still) play(visible ? clips[idx] : null);
    if (!still && clips[idx]) clips[idx].style.transform = `scale(${1.08 - 0.08 * (p * stops.length - idx)})`;
    if (bar) bar.style.transform = `scaleX(${p})`;
  };
  const queue = () => { if (!queued) { queued = true; requestAnimationFrame(update); } };
  addEventListener('scroll', queue, { passive: true });
  addEventListener('resize', queue);
  update();
})();
