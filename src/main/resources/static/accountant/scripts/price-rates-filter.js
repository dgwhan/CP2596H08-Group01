(function () {
  const queryInput = document.getElementById("rate-filter-query");
  const serviceTabs = Array.from(document.querySelectorAll("[data-service-filter]"));
  const rows = Array.from(document.querySelectorAll("#price-rates-grid tbody tr[data-row]"));
  const emptyFilterRow = document.getElementById("empty-rate-filter-row");

  let activeServiceFilter = "ALL";

  function applyFilters() {
    const q = (queryInput?.value || "").trim().toLowerCase();
    let visibleCount = 0;

    rows.forEach((tr) => {
      const fromLabel = (tr.dataset.fromZoneLabel || "").toLowerCase();
      const toLabel = (tr.dataset.toZoneLabel || "").toLowerCase();
      const service = tr.dataset.service || "";

      const matchQuery = !q || fromLabel.includes(q) || toLabel.includes(q);
      const matchService = activeServiceFilter === "ALL" || service === activeServiceFilter;

      const visible = matchQuery && matchService;
      tr.hidden = !visible;
      if (visible) visibleCount++;
    });

    if (emptyFilterRow) {
      emptyFilterRow.hidden = rows.length === 0 || visibleCount > 0;
    }
  }

  queryInput?.addEventListener("input", applyFilters);

  serviceTabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      activeServiceFilter = tab.dataset.serviceFilter || "ALL";
      serviceTabs.forEach((t) => {
        const isSelected = t === tab;
        t.classList.toggle("is-active", isSelected);
        t.setAttribute("aria-selected", String(isSelected));
      });
      applyFilters();
    });
  });
})();