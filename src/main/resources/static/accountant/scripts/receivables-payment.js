(() => {
  const fill = document.querySelector("[data-fill-balance]");
  const invoice = document.querySelector("[data-payment-invoice]");
  const amount = document.getElementById("payment-amount");
  if (!fill || !amount) return;

  const updateBalance = () => {
    if (!invoice) return;
    const selected = invoice.selectedOptions[0];
    const balance = selected?.dataset.balance ?? invoice.dataset.balance;
    if (balance == null) return;
    fill.dataset.balance = balance;
    const formatted = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(Number(balance));
    fill.textContent = `Fill full balance (${formatted} đ)`;
  };

  invoice?.addEventListener("change", updateBalance);
  updateBalance();
  fill.addEventListener("click", () => {
    if (window.KargoMoneyInput) window.KargoMoneyInput.setValue(amount, fill.dataset.balance);
    else amount.value = fill.dataset.balance;
    amount.focus();
  });
})();
