// EXE: tọa độ lúc giao hàng và quét QR bằng camera điện thoại.
(() => {
  // mở hộp thoại là lấy tọa độ; bị từ chối hoặc không định vị được thì để trống
  document.addEventListener('click', (e) => {
    const id = e.target.closest('[data-dialog-open]')?.dataset.dialogOpen;
    const form = id && document.getElementById(id).querySelector('form');
    if (!form?.elements.lat) return;
    navigator.geolocation?.getCurrentPosition(({ coords }) => {
      form.elements.lat.value = coords.latitude.toFixed(6);
      form.elements.lng.value = coords.longitude.toFixed(6);
    }, () => {}, { enableHighAccuracy: true, timeout: 10000 });
  });

  // shortcut: chỉ trình duyệt có BarcodeDetector (Chrome Android) quét được bằng camera, còn lại nhập tay;
  // thêm thư viện đọc QR khi cần hỗ trợ iPhone
  if (!('BarcodeDetector' in window) || !navigator.mediaDevices) return;
  document.querySelectorAll('[data-scan-into]').forEach((button) => {
    button.hidden = false;
    button.addEventListener('click', () => scan(document.getElementById(button.dataset.scanInto)));
  });

  async function scan(input) {
    let stream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
    } catch {
      input.setCustomValidity('The camera is not available. Type the waybill number.');
      input.reportValidity();
      input.setCustomValidity('');
      return;
    }
    const dialog = document.createElement('dialog');
    dialog.className = 'modal';
    dialog.setAttribute('aria-label', 'Scan the label');
    dialog.innerHTML = '<video playsinline muted style="width:100%"></video>'
      + '<button class="btn btn--secondary" type="button" data-dialog-close>Back</button>';
    dialog.addEventListener('close', () => {
      stream.getTracks().forEach((t) => t.stop());
      dialog.remove();
      input.focus();
    });
    document.body.append(dialog);
    dialog.showModal();
    const video = dialog.querySelector('video');
    video.srcObject = stream;
    await video.play();
    const detector = new BarcodeDetector({ formats: ['qr_code'] });
    while (dialog.open) {
      const [found] = await detector.detect(video).catch(() => []);
      if (found) {
        input.value = found.rawValue;
        dialog.close();
      }
      await new Promise((r) => setTimeout(r, 200));
    }
  }
})();
