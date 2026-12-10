(function () {
  const api = window.PriceRateDrawer;
  if (!api) return;

  const rows = Array.from(document.querySelectorAll("#price-rates-grid tbody tr[data-row]"));

  document.getElementById("btn-open-rate-create")?.addEventListener("click", () => {
    api.openCreate();
  });

  rows.forEach((tr) => {
    tr.addEventListener("click", (e) => {
      if (e.target.closest("[data-no-row-click]")) return;
      api.openDetail(api.readRowData(tr), tr);
    });

    tr.addEventListener("keydown", (e) => {
      if (e.key === "Enter" && e.target === tr) {
        api.openDetail(api.readRowData(tr), tr);
      }
    });

    tr.querySelector('[data-action="detail"]')?.addEventListener("click", (e) => {
      e.stopPropagation();
      api.openDetail(api.readRowData(tr), tr);
    });

    tr.querySelector('[data-action="edit"]')?.addEventListener("click", (e) => {
      e.stopPropagation();
      api.openUpdate(api.readRowData(tr), tr);
    });
  });
})();