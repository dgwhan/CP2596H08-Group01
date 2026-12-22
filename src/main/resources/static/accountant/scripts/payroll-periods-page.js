(() => {
  const dialog = document.getElementById("open-period-dialog");

  document.querySelectorAll("[data-open-period-dialog]").forEach((button) => {
    button.addEventListener("click", () => dialog?.showModal());
  });
  document.querySelectorAll("[data-close-period-dialog]").forEach((button) => {
    button.addEventListener("click", () => dialog?.close());
  });
  if (dialog?.dataset.open === "true") dialog.showModal();
})();
