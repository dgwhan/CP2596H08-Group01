(function () {
  // Main section tabs: Rates / Surcharges
  const tabs = Array.from(document.querySelectorAll("[data-pricing-tab]"));
  const panels = tabs
    .map((tab) => document.getElementById(tab.dataset.pricingTab))
    .filter(Boolean);

  function activateTab(panelId) {
    tabs.forEach((tab) => {
      const isSelected = tab.dataset.pricingTab === panelId;
      tab.classList.toggle("is-active", isSelected);
      tab.setAttribute("aria-selected", String(isSelected));
    });
    panels.forEach((panel) => {
      panel.hidden = panel.id !== panelId;
    });
  }

  tabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      const targetId = tab.dataset.pricingTab;
      activateTab(targetId);
      if (targetId === "panel-surcharges") {
        history.replaceState(null, "", "#surcharges");
      } else if (window.location.hash === "#surcharges") {
        history.replaceState(null, "", window.location.pathname + window.location.search);
      }
    });
  });

  if (window.location.hash === "#surcharges" || window.location.search.includes("editSurcharge=")) {
    activateTab("panel-surcharges");
  }

  // Shipping rate search + service type dropdown filter + pagination
  const PAGE_SIZE = 20;
  const queryInput = document.getElementById("rate-filter-query");
  const serviceSelect = document.getElementById("rate-service-filter");
  const visibleCountEl = document.getElementById("rate-visible-count");
  const rows = Array.from(document.querySelectorAll("#price-rates-grid tbody tr[data-row]"));
  const emptyFilterRow = document.getElementById("empty-rate-filter-row");
  const paginationBar = document.getElementById("rate-pagination");
  const paginationInfo = document.getElementById("rate-pagination-info");
  const pageNumbersEl = document.getElementById("rate-page-numbers");
  const prevBtn = document.getElementById("rate-page-prev");
  const nextBtn = document.getElementById("rate-page-next");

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
    if (visibleCountEl) {
      visibleCountEl.textContent = total === rows.length
        ? `${rows.length} ${rows.length === 1 ? "rate" : "rates"}`
        : `${total} of ${rows.length} rates`;
    }
    if (paginationBar) {
      paginationBar.hidden = total === 0;
    }
    if (paginationInfo) {
      paginationInfo.textContent = total === 0
        ? "0 rates"
        : `Showing ${startIdx + 1}–${endIdx} of ${total} rates`;
    }
    if (prevBtn) prevBtn.disabled = currentPage <= 1;
    if (nextBtn) nextBtn.disabled = currentPage >= totalPages;
    renderPageNumbers(totalPages);
  }

  function applyFilters() {
    const q = (queryInput?.value || "").trim().toLowerCase();
    const activeServiceFilter = serviceSelect?.value || "ALL";

    filteredRows = rows.filter((tr) => {
      const fromLabel = (tr.dataset.fromZoneLabel || "").toLowerCase();
      const toLabel = (tr.dataset.toZoneLabel || "").toLowerCase();
      const service = tr.dataset.service || "";
      const matchQuery = !q || fromLabel.includes(q) || toLabel.includes(q);
      const matchService = activeServiceFilter === "ALL" || service === activeServiceFilter;
      return matchQuery && matchService;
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
  serviceSelect?.addEventListener("change", applyFilters);

  renderPage();

  // Surcharge search & filters
  const surchargeQuery = document.getElementById("surcharge-filter-query");
  const surchargeType = document.getElementById("surcharge-type-filter");
  const surchargeStatus = document.getElementById("surcharge-status-filter");
  const surchargeCountEl = document.getElementById("surcharge-visible-count");
  const surchargeRows = Array.from(document.querySelectorAll(".surcharge-row"));
  const emptySurchargeFilterRow = document.getElementById("empty-surcharge-filter-row");

  function applySurchargeFilters() {
    const q = (surchargeQuery?.value || "").trim().toLowerCase();
    const typeVal = surchargeType?.value || "ALL";
    const statusVal = surchargeStatus?.value || "ALL";
    let count = 0;

    surchargeRows.forEach((tr) => {
      const code = (tr.dataset.surchargeCode || "").toLowerCase();
      const name = (tr.dataset.surchargeName || "").toLowerCase();
      const calcCode = tr.dataset.surchargeCalcCode || "";
      const status = tr.dataset.surchargeStatus || "";
      const match = (!q || code.includes(q) || name.includes(q))
        && (typeVal === "ALL" || calcCode === typeVal)
        && (statusVal === "ALL" || status === statusVal);
      tr.hidden = !match;
      if (match) count++;
    });

    if (emptySurchargeFilterRow) {
      emptySurchargeFilterRow.hidden = surchargeRows.length === 0 || count > 0;
    }
    if (surchargeCountEl) {
      surchargeCountEl.textContent = count === surchargeRows.length
        ? `${surchargeRows.length} ${surchargeRows.length === 1 ? "surcharge" : "surcharges"}`
        : `${count} of ${surchargeRows.length} surcharges`;
    }
  }

  surchargeQuery?.addEventListener("input", applySurchargeFilters);
  surchargeType?.addEventListener("change", applySurchargeFilters);
  surchargeStatus?.addEventListener("change", applySurchargeFilters);

  // Add / Edit Surcharge modal dialog
  const surchargeDialog = document.getElementById("surcharge-form-dialog");
  const openSurchargeModalBtn = document.getElementById("btn-open-surcharge-modal");
  if (surchargeDialog) {
    const openModal = () => {
      if (typeof surchargeDialog.showModal === "function") {
        surchargeDialog.showModal();
      } else {
        surchargeDialog.setAttribute("open", "open");
      }
      surchargeDialog.querySelector("input:not([type=hidden]):not([readonly])")?.focus();
    };
    const closeModal = () => {
      if (typeof surchargeDialog.close === "function" && surchargeDialog.open) {
        surchargeDialog.close();
      } else {
        surchargeDialog.removeAttribute("open");
      }
    };

    openSurchargeModalBtn?.addEventListener("click", openModal);
    surchargeDialog.querySelectorAll("[data-surcharge-modal-close]").forEach((btn) => {
      btn.addEventListener("click", closeModal);
    });
    surchargeDialog.addEventListener("click", (event) => {
      if (event.target === surchargeDialog) closeModal();
    });
    if (surchargeDialog.dataset.autoOpen === "true") {
      activateTab("panel-surcharges");
      openModal();
    }
  }

  // Surcharge detail drawer
  const surchargeDrawer = document.getElementById("surcharge-detail-drawer");
  const surchargeBackdrop = document.querySelector(".drawer-backdrop[data-surcharge-detail-close]");
  if (surchargeDrawer && surchargeBackdrop) {
    let lastTrigger = null;
    const setText = (id, val) => {
      const node = document.getElementById(id);
      if (node) node.textContent = val || "—";
    };
    const closeSurchargeDrawer = () => {
      surchargeDrawer.classList.remove("is-open");
      surchargeBackdrop.classList.remove("is-open");
      surchargeDrawer.setAttribute("aria-hidden", "true");
      if (lastTrigger?.isConnected) lastTrigger.focus();
    };

    document.querySelectorAll("[data-surcharge-detail-open]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const row = btn.closest(".surcharge-row");
        if (!row) return;
        const d = row.dataset;
        lastTrigger = btn;

        setText("surcharge-drawer-title", d.surchargeName);
        setText("surcharge-drawer-code", d.surchargeCode);
        setText("surcharge-drawer-type", d.surchargeType);
        setText("surcharge-drawer-value", d.surchargeValue);
        setText("surcharge-drawer-kv-code", d.surchargeCode);
        setText("surcharge-drawer-kv-name", d.surchargeName);
        setText("surcharge-drawer-kv-condition", d.surchargeCondition);
        setText("surcharge-drawer-kv-created", d.surchargeCreated);
        setText("surcharge-drawer-kv-updated", d.surchargeUpdated);

        const statusBadge = document.getElementById("surcharge-drawer-status");
        if (statusBadge) {
          statusBadge.textContent = d.surchargeStatus || "—";
          statusBadge.className = `badge ${d.surchargeStatus === "Active" ? "badge--delivered" : "badge--cancelled"}`;
        }

        surchargeDrawer.classList.add("is-open");
        surchargeBackdrop.classList.add("is-open");
        surchargeDrawer.setAttribute("aria-hidden", "false");
        surchargeDrawer.querySelector("[data-surcharge-detail-close]")?.focus();
      });
    });

    document.querySelectorAll("[data-surcharge-detail-close]").forEach((node) => {
      node.addEventListener("click", closeSurchargeDrawer);
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && surchargeDrawer.classList.contains("is-open")) {
        closeSurchargeDrawer();
      }
    });
  }
})();
