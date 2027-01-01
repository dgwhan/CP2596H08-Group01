(() => {
  const page = document.querySelector(".payroll-period-detail-page, .payslip-page");
  if (!page) return;

  const formatMoney = (value) => value === "" || value == null
    ? "—"
    : `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(Number(value) || 0)}\u00a0₫`;

  const resolveMeta = (button, prefix) => {
    const row = button.closest(".payroll-detail-row");
    const staff = button.dataset.staffLabel || row?.dataset.staff || "Staff";
    const netPay = formatMoney(button.dataset.netPay ?? row?.dataset.netPay);
    return `${staff} · ${prefix}: ${netPay}`;
  };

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
        const payAction = button.dataset.payAction;
        if (!payAction) return;
        lastPaymentTrigger = button;
        paymentForm.action = payAction;
        paymentForm.reset();
        const returnTo = paymentForm.querySelector('[name="returnTo"]');
        if (returnTo) returnTo.value = button.dataset.returnTo || "period";
        if (paymentDateInput?.max) {
          paymentDateInput.value = paymentDateInput.max;
        }
        if (paymentMeta) {
          paymentMeta.textContent = resolveMeta(button, "Net pay");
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

  const adjustDialog = page.querySelector("#payroll-adjustment-dialog");
  const adjustForm = page.querySelector("#payroll-adjustment-dialog-form");
  const adjustMeta = page.querySelector("#payroll-adjustment-dialog-meta");
  const adjustAmount = page.querySelector("#payroll-adjustment-amount");
  if (adjustDialog && adjustForm) {
    let lastAdjustTrigger = null;
    const closeAdjustDialog = () => {
      if (typeof adjustDialog.close === "function" && adjustDialog.open) {
        adjustDialog.close();
      } else {
        adjustDialog.removeAttribute("open");
      }
      if (lastAdjustTrigger?.isConnected) lastAdjustTrigger.focus();
    };

    page.querySelectorAll("[data-adjustment-dialog-open]").forEach((button) => {
      button.addEventListener("click", () => {
        const adjustAction = button.dataset.adjustAction;
        if (!adjustAction) return;
        lastAdjustTrigger = button;
        adjustForm.action = adjustAction;
        adjustForm.reset();
        if (adjustMeta) {
          adjustMeta.textContent = resolveMeta(button, "Current net pay");
        }
        if (typeof adjustDialog.showModal === "function") {
          adjustDialog.showModal();
        } else {
          adjustDialog.setAttribute("open", "open");
        }
        adjustAmount?.focus();
      });
    });

    adjustDialog.querySelectorAll("[data-adjustment-dialog-close]").forEach((button) => {
      button.addEventListener("click", closeAdjustDialog);
    });
    adjustDialog.addEventListener("click", (event) => {
      if (event.target === adjustDialog) closeAdjustDialog();
    });
  }
})();

