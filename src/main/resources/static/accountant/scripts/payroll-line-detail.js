(() => {
  const root = document.querySelector(".payslip-page");
  if (!root) return;

  const PAGE_SIZE = 20;
  const FETCH_SIZE = 200;
  const itemsUrl = root.dataset.itemsUrl;

  const tbody = document.getElementById("ps-screen-tbody");
  const printLinesBody = document.getElementById("ps-print-lines-tbody");
  const searchInput = document.getElementById("ps-search");
  const typeSelect = document.getElementById("ps-type-filter");
  const clearBtn = document.getElementById("ps-clear-filter");
  const paginationBar = document.getElementById("ps-pagination");
  const paginationInfo = document.getElementById("ps-pagination-info");
  const pageNumbers = document.getElementById("ps-page-numbers");
  const prevBtn = document.getElementById("ps-page-prev");
  const nextBtn = document.getElementById("ps-page-next");

  const formatMoney = (value) => {
    const num = Number(value) || 0;
    return `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(Math.abs(Math.round(num)))} đ`;
  };

  const makeEl = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  };

  const typeLabel = (t) => {
    const map = {
      ORDER: "Order",
      TRIP: "Trip",
      BONUS: "Bonus",
      ALLOWANCE: "Allowance",
      ADJUSTMENT: "Adjustment",
      PENALTY: "Penalty"
    };
    return map[t] || t || "—";
  };

  const readAdjustments = () => {
    return Array.from(document.querySelectorAll("#ps-adjustments-data [data-ps-adj]")).map((el) => {
      const amount = Number(el.dataset.amount) || 0;
      const parts = [el.dataset.reason || "Manual adjustment"];
      if (el.dataset.source) parts.push(`From ${el.dataset.source}`);
      if (el.dataset.by) parts.push(`by ${el.dataset.by}`);
      return {
        date: el.dataset.source || "—",
        type: "ADJUSTMENT",
        reference: "ADJ",
        description: parts.join(" · "),
        earnings: amount > 0 ? amount : 0,
        deductions: amount < 0 ? Math.abs(amount) : 0
      };
    });
  };

  const normalizeItem = (category, item) => {
    const rawType = (item.itemType || category || "").toUpperCase();
    let type = "OTHER";
    if (rawType.includes("ORDER") || category === "ORDER") type = "ORDER";
    else if (rawType.includes("TRIP") || category === "TRIP") type = "TRIP";
    else if (rawType.includes("BONUS")) type = "BONUS";
    else if (rawType.includes("ALLOWANCE")) type = "ALLOWANCE";
    else if (rawType.includes("PENALTY")) type = "PENALTY";
    else type = rawType || "OTHER";

    const amount = Number(item.amount) || 0;
    const isDeduction = type === "PENALTY" || amount < 0;

    let date = item.policyDate || "—";
    let reference = item.code || "—";
    let description = "";

    if (type === "ORDER") {
      reference = item.code || (item.subCode ? `Order ${item.subCode}` : "—");
      description = [item.primaryText, item.secondaryText, item.status].filter(Boolean).join(" · ");
    } else if (type === "TRIP") {
      date = item.primaryText || item.policyDate || "—";
      reference = item.code || "—";
      description = [item.subCode, item.secondaryText, item.status].filter(Boolean).join(" · ");
    } else {
      reference = item.code || rawType || "—";
      description = [item.primaryText, item.secondaryText].filter(Boolean).join(" · ");
    }

    return {
      date: date || "—",
      type,
      reference: reference || "—",
      description: description || "—",
      earnings: isDeduction ? 0 : Math.abs(amount),
      deductions: isDeduction ? Math.abs(amount) : 0
    };
  };

  const fetchAllCategory = async (category) => {
    if (!itemsUrl) return [];
    const results = [];
    let page = 0;
    let totalPages = 1;
    while (page < totalPages && page < 50) {
      const params = new URLSearchParams({
        category,
        q: "",
        page: String(page),
        size: String(FETCH_SIZE)
      });
      const res = await fetch(`${itemsUrl}?${params.toString()}`, {
        headers: { Accept: "application/json" }
      });
      if (!res.ok) break;
      const data = await res.json();
      if (Array.isArray(data.items)) {
        data.items.forEach((item) => results.push(normalizeItem(category, item)));
      }
      totalPages = Number(data.totalPages || 1);
      page += 1;
    }
    return results;
  };

  const createLineRow = (line, forPrint = false) => {
    const tr = makeEl("tr");
    tr.appendChild(makeEl("td", forPrint ? "ps-pcol-date" : "ps-col-date", line.date));
    const typeTd = makeEl("td", forPrint ? "ps-pcol-type" : "ps-col-type");
    if (forPrint) {
      typeTd.textContent = typeLabel(line.type);
    } else {
      typeTd.appendChild(makeEl("span", "ps-type-badge", typeLabel(line.type)));
    }
    tr.appendChild(typeTd);
    tr.appendChild(makeEl("td", forPrint ? "ps-pcol-ref tabular" : "ps-col-ref tabular", line.reference));
    tr.appendChild(makeEl("td", "", line.description));

    const earnTd = makeEl("td", forPrint ? "num ps-pcol-amt" : "num ps-col-amt");
    if (line.earnings > 0) {
      earnTd.textContent = formatMoney(line.earnings);
    } else {
      if (!forPrint) earnTd.classList.add("ps-amt-zero");
      earnTd.textContent = "—";
    }
    tr.appendChild(earnTd);

    const dedTd = makeEl("td", forPrint ? "num ps-pcol-amt" : "num ps-col-amt");
    if (line.deductions > 0) {
      if (!forPrint) dedTd.classList.add("ps-amt-deduct");
      dedTd.textContent = `− ${formatMoney(line.deductions)}`;
    } else {
      if (!forPrint) dedTd.classList.add("ps-amt-zero");
      dedTd.textContent = "—";
    }
    tr.appendChild(dedTd);

    return tr;
  };

  let allLines = [];
  let filteredLines = [];
  let currentPage = 1;

  const updatePrintCounts = () => {
    const counts = { ORDER: 0, TRIP: 0, BONUS: 0, ALLOWANCE: 0, ADJUSTMENT: 0, PENALTY: 0 };
    allLines.forEach((line) => {
      if (counts[line.type] != null) counts[line.type] += 1;
    });
    Object.entries(counts).forEach(([key, count]) => {
      const cell = document.querySelector(`[data-ps-qty="${key}"]`);
      if (cell) cell.textContent = String(count);
    });
  };

  const renderPrintLines = () => {
    if (!printLinesBody) return;
    printLinesBody.replaceChildren();
    if (!allLines.length) {
      const tr = makeEl("tr");
      const td = makeEl("td", "ps-print-empty", "No payslip lines in this period.");
      td.colSpan = 6;
      tr.appendChild(td);
      printLinesBody.appendChild(tr);
      return;
    }
    const frag = document.createDocumentFragment();
    allLines.forEach((line) => frag.appendChild(createLineRow(line, true)));
    printLinesBody.appendChild(frag);
  };

  const renderPagination = (total, totalPages, start, end) => {
    if (!paginationBar) return;
    if (total === 0) {
      paginationBar.hidden = true;
      return;
    }
    paginationBar.hidden = false;
    if (paginationInfo) {
      paginationInfo.textContent = `Showing ${start + 1}–${end} of ${total} items`;
    }
    if (prevBtn) {
      prevBtn.disabled = currentPage <= 1;
      prevBtn.classList.toggle("is-disabled", currentPage <= 1);
    }
    if (nextBtn) {
      nextBtn.disabled = currentPage >= totalPages;
      nextBtn.classList.toggle("is-disabled", currentPage >= totalPages);
    }
    if (pageNumbers) {
      pageNumbers.replaceChildren();
      const pages = [];
      for (let p = 1; p <= totalPages; p += 1) {
        if (p === 1 || p === totalPages || (p >= currentPage - 1 && p <= currentPage + 1)) {
          pages.push(p);
        }
      }
      let last = 0;
      pages.forEach((p) => {
        if (last && p - last > 1) {
          pageNumbers.appendChild(makeEl("span", "pagination-gap", "…"));
        }
        if (p === currentPage) {
          const cur = makeEl("span", "pagination-current", String(p));
          cur.setAttribute("aria-current", "page");
          pageNumbers.appendChild(cur);
        } else {
          const btn = makeEl("button", "pagination-link", String(p));
          btn.type = "button";
          btn.addEventListener("click", () => {
            currentPage = p;
            renderScreen();
          });
          pageNumbers.appendChild(btn);
        }
        last = p;
      });
    }
  };

  const renderScreen = () => {
    if (!tbody) return;
    tbody.replaceChildren();
    const total = filteredLines.length;
    if (total === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "table-empty-state", "No payslip lines match this filter.");
      td.colSpan = 6;
      tr.appendChild(td);
      tbody.appendChild(tr);
      renderPagination(0, 1, 0, 0);
      return;
    }

    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    currentPage = Math.min(Math.max(1, currentPage), totalPages);
    const start = (currentPage - 1) * PAGE_SIZE;
    const end = Math.min(total, start + PAGE_SIZE);

    const frag = document.createDocumentFragment();
    filteredLines.slice(start, end).forEach((line) => frag.appendChild(createLineRow(line, false)));
    tbody.appendChild(frag);
    renderPagination(total, totalPages, start, end);
  };

  const applyFilters = () => {
    const q = (searchInput?.value || "").trim().toLowerCase();
    const type = typeSelect?.value || "ALL";
    filteredLines = allLines.filter((line) => {
      if (type !== "ALL" && line.type !== type) return false;
      if (!q) return true;
      return `${line.reference} ${line.description} ${line.date} ${typeLabel(line.type)}`.toLowerCase().includes(q);
    });
    currentPage = 1;
    renderScreen();
  };

  searchInput?.addEventListener("input", applyFilters);
  typeSelect?.addEventListener("change", applyFilters);
  clearBtn?.addEventListener("click", () => {
    if (searchInput) searchInput.value = "";
    if (typeSelect) typeSelect.value = "ALL";
    applyFilters();
  });
  prevBtn?.addEventListener("click", () => {
    if (currentPage > 1) {
      currentPage -= 1;
      renderScreen();
    }
  });
  nextBtn?.addEventListener("click", () => {
    const totalPages = Math.max(1, Math.ceil(filteredLines.length / PAGE_SIZE));
    if (currentPage < totalPages) {
      currentPage += 1;
      renderScreen();
    }
  });

  const init = async () => {
    const adjustments = readAdjustments();
    try {
      const [orders, trips, others] = await Promise.all([
        fetchAllCategory("ORDER"),
        fetchAllCategory("TRIP"),
        fetchAllCategory("OTHER")
      ]);
      allLines = [...orders, ...trips, ...others, ...adjustments];
    } catch {
      allLines = [...adjustments];
    }
    updatePrintCounts();
    renderPrintLines();
    filteredLines = allLines.slice();
    renderScreen();
  };

  init();
})();
