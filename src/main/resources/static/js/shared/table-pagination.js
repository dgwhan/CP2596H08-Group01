/* Shared client-side pagination for tables marked with data-client-paginate.
 * Usage:
 *   <footer class="pagination-bar"
 *           data-client-paginate="#my-table-body"
 *           data-page-size="20"
 *           data-noun="items"
 *           hidden></footer>
 * Optionally set data-row-selector="tr.my-row" to restrict paginated rows.
 */
(() => {
  const initFooter = (footer) => {
    const tbody = document.querySelector(footer.dataset.clientPaginate);
    if (!tbody) return;

    const pageSize = Math.max(1, Number(footer.dataset.pageSize || 20));
    const noun = footer.dataset.noun || "items";
    const rowSelector = footer.dataset.rowSelector || "tr";
    const allRows = Array.from(tbody.querySelectorAll(rowSelector)).filter(
      (tr) => !tr.hasAttribute("data-shared-search-empty")
        && !tr.querySelector(".table-empty-state, .empty-state, .pay-policy-empty, .payroll-periods-table__empty-cell")
    );
    if (allRows.length === 0) {
      footer.hidden = true;
      return;
    }

    let currentPage = 1;

    const infoEl = document.createElement("span");
    const navEl = document.createElement("nav");
    navEl.className = "pagination-pages";
    navEl.setAttribute("aria-label", "Pagination");
    footer.replaceChildren(infoEl, navEl);

    const makeBtn = (label, page, disabled, isCurrent = false) => {
      if (isCurrent) {
        const cur = document.createElement("span");
        cur.className = "pagination-current";
        cur.setAttribute("aria-current", "page");
        cur.textContent = label;
        return cur;
      }
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = disabled ? "pagination-link is-disabled" : "pagination-link";
      btn.textContent = label;
      btn.disabled = disabled;
      if (disabled) btn.setAttribute("aria-disabled", "true");
      else {
        btn.addEventListener("click", () => {
          currentPage = page;
          render();
        });
      }
      return btn;
    };

    const render = () => {
      const total = allRows.length;
      const totalPages = Math.max(1, Math.ceil(total / pageSize));
      currentPage = Math.min(Math.max(1, currentPage), totalPages);
      const start = (currentPage - 1) * pageSize;
      const end = Math.min(total, start + pageSize);

      allRows.forEach((tr, idx) => {
        tr.hidden = idx < start || idx >= end;
      });

      footer.hidden = false;
      infoEl.textContent = `Showing ${start + 1}–${end} of ${total} ${noun}`;

      navEl.replaceChildren();
      navEl.appendChild(makeBtn("← Prev", currentPage - 1, currentPage <= 1));

      const pages = [];
      for (let p = 1; p <= totalPages; p++) {
        if (p === 1 || p === totalPages || (p >= currentPage - 1 && p <= currentPage + 1)) {
          pages.push(p);
        }
      }
      let prev = 0;
      pages.forEach((p) => {
        if (prev && p - prev > 1) {
          const gap = document.createElement("span");
          gap.className = "pagination-gap";
          gap.textContent = "…";
          navEl.appendChild(gap);
        }
        navEl.appendChild(makeBtn(String(p), p, false, p === currentPage));
        prev = p;
      });

      navEl.appendChild(makeBtn("Next →", currentPage + 1, currentPage >= totalPages));
    };

    render();
  };

  document.querySelectorAll("[data-client-paginate]").forEach(initFooter);
})();

