(() => {
  const wireDialog = ({ dialogId, openSelector, closeSelector, focusSelector }) => {
    const dialog = document.getElementById(dialogId);
    if (!dialog) return;

    let lastTrigger = null;
    const openDialog = (trigger = null) => {
      lastTrigger = trigger;
      if (typeof dialog.showModal === "function") {
        dialog.showModal();
      } else {
        dialog.setAttribute("open", "open");
      }
      if (focusSelector) dialog.querySelector(focusSelector)?.focus();
    };

    const closeDialog = () => {
      if (typeof dialog.close === "function" && dialog.open) {
        dialog.close();
      } else {
        dialog.removeAttribute("open");
      }
      if (lastTrigger?.isConnected) lastTrigger.focus();
    };

    document.querySelectorAll(openSelector).forEach((btn) => {
      btn.addEventListener("click", () => openDialog(btn));
    });

    dialog.querySelectorAll(closeSelector).forEach((btn) => {
      btn.addEventListener("click", closeDialog);
    });

    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) closeDialog();
    });

    if (dialog.dataset.autoOpen === "true") {
      openDialog(null);
    }
  };

  wireDialog({
    dialogId: "ar-record-payment-dialog",
    openSelector: "[data-record-payment-open]",
    closeSelector: "[data-record-payment-close]",
    focusSelector: "#ar-payment-amount",
  });

  wireDialog({
    dialogId: "ar-adjust-debt-dialog",
    openSelector: "[data-adjust-debt-open]",
    closeSelector: "[data-adjust-debt-close]",
    focusSelector: "#ar-adjustment-amount",
  });

  const paymentDialog = document.getElementById("ar-record-payment-dialog");
  const amountInput = document.getElementById("ar-payment-amount");
  const fillBtn = paymentDialog?.querySelector("[data-ar-fill-balance]");
  fillBtn?.addEventListener("click", () => {
    if (!amountInput) return;
    if (window.KargoMoneyInput) window.KargoMoneyInput.setValue(amountInput, fillBtn.dataset.balance || "");
    else amountInput.value = fillBtn.dataset.balance || "";
    amountInput.focus();
  });
})();
