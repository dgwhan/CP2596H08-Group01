(() => {
  const page = document.querySelector(".payroll-line-detail-page");
  if (!page) return;

  const itemsUrl = page.dataset.itemsUrl;
  const formatMoney = (value, signed = false) => {
    if (value === "" || value == null) return "—";
    const num = Number(value) || 0;
    const formatted = `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(num)}\u00a0₫`;
    return signed && num > 0 ? `+${formatted}` : formatted;
  };

  const el = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  };

  const fetchItemsPage = async (category, q, pageIndex, size) => {
    const params = new URLSearchParams({
      category,
      q: q || "",
      page: String(pageIndex),
      size: String(size),
    });
    const res = await fetch(`${itemsUrl}?${params.toString()}`, {
      headers: { Accept: "application/json" },
    });
    if (!res.ok) throw new Error("Failed to load payroll items");
    return res.json();
  };

  const formatRange = (data) => {
    if (!data || data.totalElements === 0) return "0 items";
    const start = data.page * data.size + 1;
    const end = Math.min(data.totalElements, start + data.items.length - 1);
    return `${start}–${end} of ${new Intl.NumberFormat("vi-VN").format(data.totalElements)}`;
  };

  // Safe DOM renderers for tabs
  const renderTabRows = (tbody, category, data) => {
    tbody.replaceChildren();
    const colSpan = category === "OTHER" ? 4 : 8;
    if (!data.items || data.items.length === 0) {
      const tr = el("tr");
      const td = el("td", "empty-state", "No matching records found.");
      td.colSpan = colSpan;
      tr.appendChild(td);
      tbody.appendChild(tr);
      return;
    }

    data.items.forEach((item, idx) => {
      const tr = el("tr");
      const rowNum = data.page * data.size + idx + 1;

      if (category === "ORDER") {
        tr.appendChild(el("td", "payroll-row-number", String(rowNum)));
        const waybillTd = el("td");
        waybillTd.appendChild(el("strong", "", item.code || "—"));
        if (item.subCode) waybillTd.appendChild(el("small", "subtext", `Order ${item.subCode}`));
        tr.appendChild(waybillTd);
        tr.appendChild(el("td", "", item.primaryText || "—"));
        tr.appendChild(el("td", "", item.secondaryText || "—"));
        const statusTd = el("td");
        statusTd.appendChild(el("span", "badge payroll-status", item.status || "—"));
        tr.appendChild(statusTd);
        tr.appendChild(el("td", "num", item.codAmount != null ? formatMoney(item.codAmount) : "—"));
        tr.appendChild(el("td", "", item.policyDate || "—"));
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      } else if (category === "TRIP") {
        tr.appendChild(el("td", "payroll-row-number", String(rowNum)));
        const codeTd = el("td");
        codeTd.appendChild(el("strong", "", item.code || "—"));
        tr.appendChild(codeTd);
        tr.appendChild(el("td", "", item.subCode || "—"));
        tr.appendChild(el("td", "", item.primaryText || "—"));
        tr.appendChild(el("td", "", item.secondaryText || "—"));
        const statusTd = el("td");
        statusTd.appendChild(el("span", "badge payroll-status", item.status || "—"));
        tr.appendChild(statusTd);
        tr.appendChild(el("td", "", item.policyDate || "—"));
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      } else {
        const typeTd = el("td");
        typeTd.appendChild(el("span", "badge payroll-status", item.itemType || "—"));
        tr.appendChild(typeTd);
        tr.appendChild(el("td", "", item.primaryText || "—"));
        tr.appendChild(el("td", "", item.policyDate || "—"));
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      }

      tbody.appendChild(tr);
    });
  };

  // Setup lazy-loaded paginated tabs
  const containerControllers = new Map();
  page.querySelectorAll("[data-paged-container]").forEach((container) => {
    const category = container.dataset.pagedContainer;
    const size = Number(container.dataset.pageSize || 25);
    const tbody = container.querySelector("[data-paged-tbody]");
    const searchInput = container.querySelector("[data-paged-search]");
    const infoEl = container.querySelector("[data-paged-info]");
    const prevBtn = container.querySelector("[data-paged-prev]");
    const nextBtn = container.querySelector("[data-paged-next]");
    const colSpan = category === "OTHER" ? 4 : 8;
    const state = { page: 0, q: "", loaded: false };

    const load = async (targetPage = state.page) => {
      state.page = Math.max(0, targetPage);
      if (tbody) {
        const loadingTr = el("tr");
        const loadingTd = el("td", "empty-state", "Loading…");
        loadingTd.colSpan = colSpan;
        loadingTr.appendChild(loadingTd);
        tbody.replaceChildren(loadingTr);
      }
      try {
        const data = await fetchItemsPage(category, state.q, state.page, size);
        state.loaded = true;
        renderTabRows(tbody, category, data);
        if (infoEl) infoEl.textContent = formatRange(data);
        if (prevBtn) prevBtn.disabled = data.page <= 0;
        if (nextBtn) nextBtn.disabled = data.page + 1 >= data.totalPages;
      } catch {
        const errTr = el("tr");
        const errTd = el("td", "empty-state", "Could not load records. Please try again.");
        errTd.colSpan = colSpan;
        errTr.appendChild(errTd);
        tbody?.replaceChildren(errTr);
      }
    };

    let timer = null;
    searchInput?.addEventListener("input", () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        state.q = searchInput.value.trim();
        load(0);
      }, 220);
    });
    prevBtn?.addEventListener("click", () => load(state.page - 1));
    nextBtn?.addEventListener("click", () => load(state.page + 1));

    containerControllers.set(category, { load, isLoaded: () => state.loaded });
  });

  // Tab switching
  const tabs = [...page.querySelectorAll("[data-payroll-tab]")];
  const panels = [...page.querySelectorAll(".payroll-line-panel")];
  const activateTab = (tabId) => {
    tabs.forEach((tab) => {
      const active = tab.dataset.payrollTab === tabId;
      tab.classList.toggle("is-active", active);
      tab.setAttribute("aria-selected", active ? "true" : "false");
      if (active && tab.dataset.lazyCategory) {
        const ctrl = containerControllers.get(tab.dataset.lazyCategory);
        if (ctrl && !ctrl.isLoaded()) ctrl.load(0);
      }
    });
    panels.forEach((panel) => {
      panel.hidden = panel.id !== tabId;
    });
  };
  tabs.forEach((tab) => {
    tab.addEventListener("click", () => activateTab(tab.dataset.payrollTab));
  });

  // Traceability drawer (paginated & searchable)
  const drawer = page.querySelector("#payroll-trace-drawer");
  const backdrop = page.querySelector(".drawer-backdrop[data-trace-drawer-close]");
  const titleEl = page.querySelector("#payroll-trace-drawer-title");
  const subtitleEl = page.querySelector("#payroll-trace-drawer-subtitle");
  const toolbarEl = page.querySelector("#payroll-trace-toolbar");
  const searchEl = page.querySelector("#payroll-trace-search");
  const bodyEl = page.querySelector("#payroll-trace-drawer-body");
  const footerEl = page.querySelector("#payroll-trace-footer");
  const infoEl = page.querySelector("#payroll-trace-info");
  const prevBtn = page.querySelector("#payroll-trace-prev");
  const nextBtn = page.querySelector("#payroll-trace-next");
  if (!drawer || !backdrop || !bodyEl) return;

  const DRAWER_PAGE_SIZE = 20;
  const drawerState = { category: null, page: 0, q: "", lastTrigger: null, seq: 0 };

  const renderDrawerTable = (category, data) => {
    bodyEl.replaceChildren();
    if (!data.items || data.items.length === 0) {
      bodyEl.appendChild(el("p", "payroll-trace-empty", "No matching records found."));
      return;
    }

    const table = el("table", "payslip-table");
    const thead = el("thead");
    const hrow = el("tr");
    if (category === "ORDER") {
      ["Waybill", "Recipient", "Status", "Amount"].forEach((h, i) => {
        hrow.appendChild(el("th", i === 3 ? "num" : "", h));
      });
    } else if (category === "TRIP") {
      ["Trip", "Date / Shift", "Status", "Amount"].forEach((h, i) => {
        hrow.appendChild(el("th", i === 3 ? "num" : "", h));
      });
    } else {
      ["Type", "Reference", "Policy", "Amount"].forEach((h, i) => {
        hrow.appendChild(el("th", i === 3 ? "num" : "", h));
      });
    }
    thead.appendChild(hrow);
    table.appendChild(thead);

    const tbody = el("tbody");
    data.items.forEach((item) => {
      const tr = el("tr");
      if (category === "ORDER") {
        const td1 = el("td");
        td1.appendChild(el("strong", "", item.code || "—"));
        td1.appendChild(el("small", "subtext", [item.subCode, item.secondaryText].filter(Boolean).join(" · ")));
        tr.appendChild(td1);
        tr.appendChild(el("td", "", item.primaryText || "—"));
        const td3 = el("td");
        td3.appendChild(el("span", "badge payroll-status", item.status || "—"));
        tr.appendChild(td3);
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      } else if (category === "TRIP") {
        const td1 = el("td");
        td1.appendChild(el("strong", "", item.code || "—"));
        if (item.subCode) td1.appendChild(el("small", "subtext", item.subCode));
        tr.appendChild(td1);
        const td2 = el("td");
        td2.appendChild(el("span", "", item.primaryText || "—"));
        if (item.secondaryText && item.secondaryText !== "—") td2.appendChild(el("small", "subtext", item.secondaryText));
        tr.appendChild(td2);
        const td3 = el("td");
        td3.appendChild(el("span", "badge payroll-status", item.status || "—"));
        tr.appendChild(td3);
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      } else {
        const td1 = el("td");
        td1.appendChild(el("span", "badge payroll-status", item.itemType || "—"));
        tr.appendChild(td1);
        tr.appendChild(el("td", "", item.primaryText || "—"));
        tr.appendChild(el("td", "", item.policyDate || "—"));
        tr.appendChild(el("td", "num payroll-item-amount", formatMoney(item.amount)));
      }
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    bodyEl.appendChild(table);
    bodyEl.scrollTop = 0;
  };

  const loadDrawerPage = async (targetPage = drawerState.page) => {
    const reqId = ++drawerState.seq;
    drawerState.page = Math.max(0, targetPage);
    bodyEl.replaceChildren(el("p", "payroll-trace-empty", "Loading…"));
    try {
      const data = await fetchItemsPage(drawerState.category, drawerState.q, drawerState.page, DRAWER_PAGE_SIZE);
      if (reqId !== drawerState.seq) return;
      renderDrawerTable(drawerState.category, data);
      if (infoEl) infoEl.textContent = formatRange(data);
      if (prevBtn) prevBtn.disabled = data.page <= 0;
      if (nextBtn) nextBtn.disabled = data.page + 1 >= data.totalPages;
    } catch {
      if (reqId !== drawerState.seq) return;
      bodyEl.replaceChildren(el("p", "payroll-trace-empty", "Could not load records. Please try again."));
    }
  };

  let drawerTimer = null;
  searchEl?.addEventListener("input", () => {
    clearTimeout(drawerTimer);
    drawerTimer = setTimeout(() => {
      drawerState.q = searchEl.value.trim();
      loadDrawerPage(0);
    }, 220);
  });
  prevBtn?.addEventListener("click", () => loadDrawerPage(drawerState.page - 1));
  nextBtn?.addEventListener("click", () => loadDrawerPage(drawerState.page + 1));

  const closeDrawer = () => {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (drawerState.lastTrigger?.isConnected) drawerState.lastTrigger.focus();
  };

  page.querySelectorAll("[data-trace-drawer-open]").forEach((button) => {
    button.addEventListener("click", () => {
      const category = button.dataset.traceDrawerOpen;
      drawerState.lastTrigger = button;
      drawerState.category = category;
      drawerState.q = "";
      drawerState.page = 0;

      if (titleEl) titleEl.textContent = button.dataset.traceTitle || "Source details";
      if (subtitleEl) {
        const prefix = button.dataset.tracePrefix;
        const amount = button.dataset.traceAmount;
        const signed = button.dataset.traceSigned === "true";
        subtitleEl.textContent = amount === "" || amount == null
          ? "Not calculated"
          : (prefix ? `${prefix}: ${formatMoney(amount, signed)}` : formatMoney(amount, signed));
      }

      if (category === "ADJUSTMENTS") {
        const tpl = page.querySelector("#trace-adjustments");
        bodyEl.replaceChildren(tpl ? tpl.content.cloneNode(true) : el("p", "payroll-trace-empty", "No adjustments."));
        if (toolbarEl) toolbarEl.hidden = true;
        if (footerEl) footerEl.hidden = true;
      } else {
        if (toolbarEl) toolbarEl.hidden = false;
        if (footerEl) footerEl.hidden = false;
        if (searchEl) searchEl.value = "";
        loadDrawerPage(0);
      }

      drawer.classList.add("is-open");
      backdrop.classList.add("is-open");
      drawer.setAttribute("aria-hidden", "false");
      drawer.querySelector("[data-trace-drawer-close]")?.focus();
    });
  });

  page.querySelectorAll("[data-trace-drawer-close]").forEach((node) => {
    node.addEventListener("click", closeDrawer);
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && drawer.classList.contains("is-open")) {
      closeDrawer();
    }
  });
})();
