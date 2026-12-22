(() => {
  const page = document.querySelector(".payroll-period-detail-page");
  const drawer = page?.querySelector("#payroll-pay-detail-drawer");
  const backdrop = page?.querySelector(".drawer-backdrop");
  let lastTrigger = null;
  if (!page || !drawer || !backdrop) return;

  const setText = (id, value) => {
    const target = drawer.querySelector(`#${id}`);
    if (target) target.textContent = value || "—";
  };
  const formatMoney = (value) => value === "" || value == null
    ? "—"
    : `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(Number(value) || 0)}\u00a0₫`;
  const setMoney = (id, value) => {
    const target = drawer.querySelector(`#${id}`);
    if (target) target.textContent = formatMoney(value);
  };
  const closeDrawer = () => {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (lastTrigger?.isConnected) lastTrigger.focus();
  };

  page.querySelectorAll("[data-payroll-drawer-open]").forEach((button) => {
    button.addEventListener("click", () => {
      const row = button.closest(".payroll-detail-row");
      if (!row) return;
      lastTrigger = button;
      setText("payroll-pay-detail-title", row.dataset.staff);
      setText("payroll-pay-detail-meta", `${row.dataset.staffType || ""} · Policy: ${row.dataset.policy || "—"}`);
      setText("payroll-drawer-workload", row.dataset.workload);
      setMoney("payroll-drawer-gross", row.dataset.gross);
      setMoney("payroll-drawer-deductions", row.dataset.deductions);
      setMoney("payroll-drawer-net-pay", row.dataset.netPay);
      setMoney("payroll-drawer-order-pay", row.dataset.orderPay);
      setMoney("payroll-drawer-trip-pay", row.dataset.tripPay);
      setMoney("payroll-drawer-bonus", row.dataset.bonus);
      setMoney("payroll-drawer-allowance", row.dataset.allowance);
      setMoney("payroll-drawer-penalties", row.dataset.penalties);
      const formula = drawer.querySelector("#payroll-drawer-formula");
      formula.textContent = row.dataset.gross === "" || row.dataset.deductions === ""
        ? ""
        : `Net pay = ${formatMoney(row.dataset.gross)} – ${formatMoney(row.dataset.deductions)}`;
      drawer.classList.add("is-open");
      backdrop.classList.add("is-open");
      drawer.setAttribute("aria-hidden", "false");
      drawer.querySelector("[data-payroll-drawer-close]")?.focus();
    });
  });

  page.querySelectorAll("[data-payroll-drawer-close]").forEach((control) => control.addEventListener("click", closeDrawer));
  document.addEventListener("keydown", (event) => {
    if (!drawer.classList.contains("is-open")) return;
    if (event.key === "Escape") {
      closeDrawer();
      return;
    }
    if (event.key !== "Tab") return;
    const focusable = [...drawer.querySelectorAll('button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled])')];
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last?.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first?.focus();
    }
  });

  const paymentDialog = page.querySelector("#payroll-payment-dialog");
  const paymentForm = page.querySelector("#payroll-payment-dialog-form");
  const paymentMeta = page.querySelector("#payroll-payment-dialog-meta");
  const paymentDateInput = page.querySelector("#payroll-payment-date");
  if (paymentDialog && paymentForm) {
    let lastPaymentTrigger = null;
    const closePaymentDialog = () => {
      if (typeof paymentDialog.close === "function" && paymentDialog.open) {
        paymentDialog.close();
      } else {
        paymentDialog.removeAttribute("open");
      }
      if (lastPaymentTrigger?.isConnected) lastPaymentTrigger.focus();
    };

    page.querySelectorAll("[data-payment-dialog-open]").forEach((button) => {
      button.addEventListener("click", () => {
        const row = button.closest(".payroll-detail-row");
        const payAction = button.dataset.payAction;
        if (!payAction) return;
        lastPaymentTrigger = button;
        paymentForm.action = payAction;
        paymentForm.reset();
        if (paymentDateInput?.max) {
          paymentDateInput.value = paymentDateInput.max;
        }
        if (paymentMeta) {
          const staff = row?.dataset.staff || "Staff";
          const netPay = formatMoney(row?.dataset.netPay);
          paymentMeta.textContent = `${staff} · Net pay: ${netPay}`;
        }
        if (typeof paymentDialog.showModal === "function") {
          paymentDialog.showModal();
        } else {
          paymentDialog.setAttribute("open", "open");
        }
        paymentDateInput?.focus();
      });
    });

    paymentDialog.querySelectorAll("[data-payment-dialog-close]").forEach((button) => {
      button.addEventListener("click", closePaymentDialog);
    });
    paymentDialog.addEventListener("click", (event) => {
      if (event.target === paymentDialog) closePaymentDialog();
    });
  }
})();
