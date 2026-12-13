(function () {
  const queryInput = document.getElementById("filter-query");
  const statusTabs = Array.from(document.querySelectorAll("[data-status-filter]"));
  const filterFrom = document.getElementById("filter-from");
  const filterTo = document.getElementById("filter-to");
  const rows = Array.from(document.querySelectorAll("#price-tables-grid tbody tr[data-row]"));
  const emptyFilterRow = document.getElementById("empty-filter-row");

  let activeStatusFilter = "ACTIVE";

  function applyFilters() {
    const q = (queryInput?.value || "").trim().toLowerCase();
    const fromVal = filterFrom?.value || "";
    const toVal = filterTo?.value || "";
    let visibleCount = 0;

    rows.forEach((tr) => {
      const code = (tr.dataset.code || "").toLowerCase();
      const name = (tr.dataset.name || "").toLowerCase();
      const status = tr.dataset.status || "";
      const rowFrom = tr.dataset.from || "";
      const rowTo = tr.dataset.to || "";

      const matchQuery = !q || code.includes(q) || name.includes(q);
      const matchStatus = activeStatusFilter === "ALL" || status === activeStatusFilter;
      const matchFrom = !fromVal || !rowTo || rowTo >= fromVal;
      const matchTo = !toVal || !rowFrom || rowFrom <= toVal;

      const visible = matchQuery && matchStatus && matchFrom && matchTo;
      tr.hidden = !visible;
      if (visible) visibleCount++;
    });

    if (emptyFilterRow) {
      emptyFilterRow.hidden = rows.length === 0 || visibleCount > 0;
    }
  }

  queryInput?.addEventListener("input", applyFilters);
  filterFrom?.addEventListener("change", applyFilters);
  filterTo?.addEventListener("change", applyFilters);

  statusTabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      activeStatusFilter = tab.dataset.statusFilter || "ALL";
      statusTabs.forEach((t) => {
        const isSelected = t === tab;
        t.classList.toggle("is-active", isSelected);
        t.setAttribute("aria-selected", String(isSelected));
      });
      applyFilters();
    });
  });

  applyFilters();
})();
