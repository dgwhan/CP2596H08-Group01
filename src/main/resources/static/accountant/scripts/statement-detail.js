(() => {
  const drawer = document.getElementById("statement-line-drawer");
  const backdrop = document.querySelector(".drawer-backdrop[data-statement-line-close]");
  if (!drawer || !backdrop) return;

  const setText = (id, val) => {
    const el = document.getElementById(id);
    if (el) el.textContent = val && val !== "" ? val : "—";
  };

  let lastTrigger = null;
  const closeDrawer = () => {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (lastTrigger?.isConnected) lastTrigger.focus();
  };

  document.querySelectorAll("[data-statement-line-open]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const row = btn.closest(".statement-line-row");
      if (!row) return;
      const d = row.dataset;
      lastTrigger = btn;

      setText("statement-drawer-waybill", d.waybill);
      setText("statement-drawer-amount", d.amount);
      setText("statement-drawer-kv-waybill", d.waybill);
      setText("statement-drawer-kv-type", d.typeLabel);
      setText("statement-drawer-kv-note", d.note);

      const typeBadge = document.getElementById("statement-drawer-type");
      if (typeBadge) {
        typeBadge.textContent = d.typeLabel || "—";
        typeBadge.className = `badge ${d.type === "COD" ? "badge--delivered" : (d.type === "DELIVERY_FEE" ? "badge--confirmed" : "badge--draft")}`;
      }

      const holdSection = document.getElementById("statement-drawer-hold-section");
      const orderIdInput = document.getElementById("statement-drawer-order-id");
      const reasonInput = document.getElementById("statement-hold-reason");
      if (holdSection && orderIdInput) {
        if (d.orderId) {
          orderIdInput.value = d.orderId;
          if (reasonInput) reasonInput.value = "";
          holdSection.hidden = false;
        } else {
          holdSection.hidden = true;
        }
      }

      drawer.classList.add("is-open");
      backdrop.classList.add("is-open");
      drawer.setAttribute("aria-hidden", "false");
      drawer.querySelector("[data-statement-line-close]")?.focus();
    });
  });

  document.querySelectorAll("[data-statement-line-close]").forEach((el) => {
    el.addEventListener("click", closeDrawer);
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && drawer.classList.contains("is-open")) {
      closeDrawer();
    }
  });
})();

