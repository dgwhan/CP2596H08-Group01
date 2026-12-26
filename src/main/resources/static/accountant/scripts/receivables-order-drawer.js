(() => {
  const drawer = document.getElementById("order-detail-drawer");
  const backdrop = document.getElementById("order-detail-backdrop");
  const body = document.getElementById("order-detail-body");
  const close = document.getElementById("order-detail-close");
  const waybill = drawer?.querySelector("[data-order-waybill]");
  if (!drawer || !backdrop || !body || !close || !waybill) return;

  drawer.classList.add("drawer--wide");
  let trigger = null;
  let request = null;

  const closeDrawer = () => {
    request?.abort();
    request = null;
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    body.replaceChildren();
    waybill.textContent = "";
    if (trigger?.isConnected) trigger.focus();
  };

  const openDrawer = async (link) => {
    request?.abort();
    const current = new AbortController();
    request = current;
    trigger = link;
    waybill.textContent = "";
    body.textContent = "Loading order details…";
    drawer.classList.add("is-open");
    backdrop.classList.add("is-open");
    drawer.setAttribute("aria-hidden", "false");
    close.focus();

    try {
      const url = new URL(link.href, window.location.href);
      url.searchParams.set("drawer", "true");
      const response = await fetch(url, { signal: current.signal, headers: { Accept: "text/html" } });
      if (!response.ok || response.redirected) throw new Error("Unable to load order details");
      const html = await response.text();
      if (request !== current) return;
      body.innerHTML = html;
      waybill.textContent = body.querySelector("[data-waybill]")?.dataset.waybill || "";
    } catch (error) {
      if (current.signal.aborted || request !== current) return;
      const message = document.createElement("p");
      message.textContent = "Unable to load order details.";
      const fallback = document.createElement("a");
      fallback.className = "table-action__link";
      fallback.href = link.href;
      fallback.textContent = "Open full details";
      body.replaceChildren(message, fallback);
    }
  };

  document.addEventListener("click", (event) => {
    const link = event.target.closest("a[data-order-drawer]");
    if (!link || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    openDrawer(link);
  });
  close.addEventListener("click", closeDrawer);
  backdrop.addEventListener("click", closeDrawer);
  drawer.querySelectorAll("[data-order-drawer-close]").forEach((button) => button.addEventListener("click", closeDrawer));
  document.addEventListener("keydown", (event) => {
    if (!drawer.classList.contains("is-open")) return;
    if (event.key === "Escape") {
      event.preventDefault();
      closeDrawer();
    } else if (event.key === "Tab") {
      const controls = [...drawer.querySelectorAll("button:not([disabled]), a[href], input:not([disabled])")];
      const first = controls[0];
      const last = controls[controls.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }
  });
})();
