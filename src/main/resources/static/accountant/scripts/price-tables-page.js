(function () {
  const api = window.PriceTableDrawer;
  if (!api) return;

  const rows = Array.from(document.querySelectorAll("#price-tables-grid tbody tr[data-row]"));

  document.getElementById("btn-open-create")?.addEventListener("click", () => {
    api.openCreate();
  });

  rows.forEach((tr) => {
    const actionMenu = tr.querySelector(".row-actions-menu");
    const actionMenuPanel = actionMenu?.querySelector(".row-actions-menu__items");

    actionMenu?.addEventListener("toggle", () => {
      if (!actionMenu.open || !actionMenuPanel) return;

      const trigger = actionMenu.querySelector("summary");
      const triggerRect = trigger.getBoundingClientRect();
      const panelWidth = actionMenuPanel.offsetWidth;
      const panelHeight = actionMenuPanel.offsetHeight;
      const gap = 4;
      const margin = 8;
      const left = Math.max(margin, Math.min(
        triggerRect.right - panelWidth,
        window.innerWidth - panelWidth - margin
      ));
      let top = triggerRect.bottom + gap;
      if (top + panelHeight > window.innerHeight - margin) {
        top = triggerRect.top - panelHeight - gap;
      }

      actionMenuPanel.style.left = `${left}px`;
      actionMenuPanel.style.top = `${Math.max(margin, top)}px`;
    });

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
      e.currentTarget.closest("details")?.removeAttribute("open");
      api.openUpdate(api.readRowData(tr), tr);
    });
  });

  const closeOpenMenus = () => {
    document.querySelectorAll(".row-actions-menu[open]").forEach((menu) => {
      menu.open = false;
    });
  };
  window.addEventListener("scroll", closeOpenMenus, true);
  window.addEventListener("resize", closeOpenMenus);
})();
