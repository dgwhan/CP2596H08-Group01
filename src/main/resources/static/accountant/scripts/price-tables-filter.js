(function () {
  const PAGE_SIZE = 20;
  const queryInput = document.getElementById("filter-query");
  const statusTabs = Array.from(document.querySelectorAll("[data-status-filter]"));
  const filterFrom = document.getElementById("filter-from");
  const filterTo = document.getElementById("filter-to");
  const rows = Array.from(document.querySelectorAll("#price-tables-grid tbody tr[data-row]"));
  const emptyFilterRow = document.getElementById("empty-filter-row");
  const paginationBar = document.getElementById("price-table-pagination");
  const paginationInfo = document.getElementById("price-table-pagination-info");
  const pageNumbersEl = document.getElementById("pt-page-numbers");
  const prevBtn = document.getElementById("pt-page-prev");
  const nextBtn = document.getElementById("pt-page-next");

  let activeStatusFilter = "ALL";
  let currentPage = 1;
  let filteredRows = rows;

  function renderPageNumbers(totalPages) {
    if (!pageNumbersEl) return;
    pageNumbersEl.replaceChildren();
    const pages = [];
    for (let p = 1; p <= totalPages; p++) {
      if (p === 1 || p === totalPages || (p >= currentPage - 1 && p <= currentPage + 1)) {
        pages.push(p);
      }
    }
    let last = 0;
    pages.forEach((p) => {
      if (last && p - last > 1) {
        const gap = document.createElement("span");
        gap.className = "pagination-gap";
        gap.textContent = "…";
        pageNumbersEl.appendChild(gap);
      }
      if (p === currentPage) {
        const cur = document.createElement("span");
        cur.className = "pagination-current";
        cur.setAttribute("aria-current", "page");
        cur.textContent = String(p);
        pageNumbersEl.appendChild(cur);
      } else {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "pagination-link";
        btn.textContent = String(p);
        btn.addEventListener("click", () => {
          currentPage = p;
          renderPage();
        });
        pageNumbersEl.appendChild(btn);
      }
      last = p;
    });
  }

  function renderPage() {
    const total = filteredRows.length;
    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    currentPage = Math.min(Math.max(1, currentPage), totalPages);
    const startIdx = (currentPage - 1) * PAGE_SIZE;
    const endIdx = Math.min(total, startIdx + PAGE_SIZE);

    rows.forEach((tr) => { tr.hidden = true; });
    filteredRows.slice(startIdx, endIdx).forEach((tr) => { tr.hidden = false; });

    if (emptyFilterRow) {
      emptyFilterRow.hidden = rows.length === 0 || total > 0;
    }
    if (paginationBar) {
      paginationBar.hidden = total === 0;
    }
    if (paginationInfo) {
      paginationInfo.textContent = total === 0
        ? "0 price tables"
        : `Showing ${startIdx + 1}–${endIdx} of ${total} price tables`;
    }
    if (prevBtn) prevBtn.disabled = currentPage <= 1;
    if (nextBtn) nextBtn.disabled = currentPage >= totalPages;
    renderPageNumbers(totalPages);
  }

  function applyFilters() {
    const q = (queryInput?.value || "").trim().toLowerCase();
    const fromVal = filterFrom?.value || "";
    const toVal = filterTo?.value || "";

    filteredRows = rows.filter((tr) => {
      const code = (tr.dataset.code || "").toLowerCase();
      const name = (tr.dataset.name || "").toLowerCase();
      const status = tr.dataset.status || "";
      const rowFrom = tr.dataset.from || "";
      const rowTo = tr.dataset.to || "";

      const matchQuery = !q || code.includes(q) || name.includes(q);
      const matchStatus = activeStatusFilter === "ALL" || status === activeStatusFilter;
      const matchFrom = !fromVal || !rowTo || rowTo >= fromVal;
      const matchTo = !toVal || !rowFrom || rowFrom <= toVal;
      return matchQuery && matchStatus && matchFrom && matchTo;
    });

    currentPage = 1;
    renderPage();
  }

  prevBtn?.addEventListener("click", () => {
    if (currentPage > 1) {
      currentPage--;
      renderPage();
    }
  });
  nextBtn?.addEventListener("click", () => {
    const totalPages = Math.max(1, Math.ceil(filteredRows.length / PAGE_SIZE));
    if (currentPage < totalPages) {
      currentPage++;
      renderPage();
    }
  });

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
