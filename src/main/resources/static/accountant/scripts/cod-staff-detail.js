(() => {
  const page = document.querySelector(".cod-staff-detail-page");
  const drawer = page?.querySelector("#cod-order-drawer");
  const backdrop = page?.querySelector(".drawer-backdrop[data-cod-order-close]");
  if (!page || !drawer || !backdrop) return;

  const setText = (id, value) => {
    const el = drawer.querySelector(`#${id}`);
    if (el) el.textContent = value && value !== "" ? value : "—";
  };

  const formatMoney = (value) => {
    if (value === "" || value == null) return "—";
    const num = Number(value) || 0;
    return `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(num)} đ`;
  };

  let lastTrigger = null;
  const closeDrawer = () => {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (lastTrigger?.isConnected) lastTrigger.focus();
  };

  page.querySelectorAll("[data-cod-order-open]").forEach((button) => {
    button.addEventListener("click", () => {
      const row = button.closest(".cod-order-row");
      if (!row) return;
      const d = row.dataset;
      lastTrigger = button;

      setText("cod-order-drawer-title", "Order details");
      setText("cod-drawer-status", d.orderStatus);
      const overdueBadge = drawer.querySelector("#cod-drawer-overdue");
      if (overdueBadge) overdueBadge.hidden = d.overdue !== "true";
      setText("cod-drawer-meta", `${d.waybill || "—"} · Order #${d.orderId || "—"}`);

      setText("cod-drawer-waybill-ref", `WAYBILL NO: ${d.waybill || "—"}`);
      setText("cod-drawer-collected-amount", formatMoney(d.collectedAmount));
      setText("cod-drawer-collected-total", formatMoney(d.collectedAmount));
      setText("cod-drawer-collected-at", d.collectedAt ? `COLLECTED AT: ${d.collectedAt}` : "COLLECTED AT: —");

      setText("cod-drawer-recipient", d.recipientName);
      setText("cod-drawer-recipient-phone", d.recipientPhone);
      setText("cod-drawer-delivery-address", d.deliveryAddress);

      setText("cod-drawer-pickup-contact", d.pickupContact);
      setText("cod-drawer-pickup-phone", d.pickupPhone);
      setText("cod-drawer-pickup-address", d.pickupAddress);

      setText("cod-drawer-cod-amount", formatMoney(d.codAmount));
      setText("cod-drawer-shipping-fee", formatMoney(d.shippingFee));
      setText("cod-drawer-total-fee", formatMoney(d.totalFee));
      setText("cod-drawer-fee-settlement", d.feeSettlement);
      setText("cod-drawer-service", d.serviceType);

      drawer.classList.add("is-open");
      backdrop.classList.add("is-open");
      drawer.setAttribute("aria-hidden", "false");
      drawer.querySelector("[data-cod-order-close]")?.focus();
    });
  });

  page.querySelectorAll("[data-cod-order-close]").forEach((el) => {
    el.addEventListener("click", closeDrawer);
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && drawer.classList.contains("is-open")) {
      closeDrawer();
    }
  });
})();

