(() => {
  const PAGE_SIZE = 10;

  const drawer = document.getElementById("ar-item-drawer");
  const backdrop = document.getElementById("ar-item-backdrop");
  const drawerTitle = document.getElementById("ar-item-title");
  const drawerMeta = document.getElementById("ar-item-meta");
  const drawerBody = document.getElementById("ar-item-body");
  const drawerClose = document.getElementById("ar-item-close");

  const dialog = document.getElementById("ar-history-dialog");
  const dialogTitle = document.getElementById("ar-history-dialog-title");
  const modalSearch = document.getElementById("ar-modal-search");
  const modalFilter1Wrap = document.getElementById("ar-modal-filter-1-wrap");
  const modalFilter1Label = document.getElementById("ar-modal-filter-1-label");
  const modalFilter1 = document.getElementById("ar-modal-filter-1");
  const modalFilter2Wrap = document.getElementById("ar-modal-filter-2-wrap");
  const modalFilter2Label = document.getElementById("ar-modal-filter-2-label");
  const modalFilter2 = document.getElementById("ar-modal-filter-2");
  const modalDateWrap = document.getElementById("ar-modal-date-wrap");
  const modalDate = document.getElementById("ar-modal-date");
  const modalReset = document.getElementById("ar-modal-reset");
  const modalTable = document.getElementById("ar-modal-table");
  const modalThead = document.getElementById("ar-modal-thead");
  const modalTbody = document.getElementById("ar-modal-tbody");
  const modalCount = document.getElementById("ar-modal-count");
  const modalPage = document.getElementById("ar-modal-page");
  const modalPrev = document.getElementById("ar-modal-prev");
  const modalNext = document.getElementById("ar-modal-next");

  let lastDrawerTrigger = null;

  const formatMoney = (value) => {
    if (value == null || value === "") return "0\u00a0₫";
    const num = Number(value);
    if (Number.isNaN(num)) return String(value);
    return `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(Math.round(num))}\u00a0₫`;
  };

  const readItems = (templateId, kind) => {
    const tpl = document.getElementById(templateId);
    if (!tpl) return [];
    const items = [...tpl.content.querySelectorAll(`[data-ar-item="${kind}"]`)].map((el) => ({
      ...el.dataset,
      amountFormatted: formatMoney(el.dataset.amount)
    }));
    return items.reverse(); // newest first
  };

  const payments = readItems("ar-all-payments-tpl", "payment");
  const adjustments = readItems("ar-all-adjustments-tpl", "adjustment");

  const createParty = (label, value) => {
    const div = document.createElement("div");
    div.className = "order-doc__party";
    const lbl = document.createElement("span");
    lbl.className = "order-doc__label";
    lbl.textContent = label;
    const val = document.createElement("strong");
    val.className = "order-doc__name";
    val.textContent = value || "—";
    div.append(lbl, val);
    return div;
  };

  const closeDrawer = () => {
    if (!drawer) return;
    drawer.classList.remove("is-open");
    backdrop?.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (lastDrawerTrigger?.isConnected) lastDrawerTrigger.focus();
  };

  const openDetailDrawer = (kind, data, trigger) => {
    if (!drawer || !drawerBody || !drawerTitle || !drawerMeta) return;
    lastDrawerTrigger = trigger || null;

    const amountText = data.amountFormatted || formatMoney(data.amount);
    const doc = document.createElement("div");
    doc.className = "order-doc";

    const parties = document.createElement("div");
    parties.className = "order-doc__parties";

    const noteBlock = document.createElement("div");
    noteBlock.className = "ar-doc-note-block";
    const noteLbl = document.createElement("span");
    noteLbl.className = "order-doc__label";
    const noteText = document.createElement("p");
    noteText.className = "ar-doc-note-block__text";

    if (kind === "payment") {
      drawerTitle.textContent = "Payment details";
      drawerMeta.textContent = `${data.date || "—"} · ${(data.method || "").replace(/_/g, " ")}`;
      parties.append(
        createParty("Payment date", data.date),
        createParty("Method", (data.method || "").replace(/_/g, " "))
      );
      noteLbl.textContent = "Reference";
      noteText.textContent = data.reference || "—";
    } else {
      drawerTitle.textContent = "Adjustment details";
      drawerMeta.textContent = `${data.direction || "—"} · ${data.status || "—"}`;
      parties.append(
        createParty("Direction", data.direction),
        createParty("Status", data.status),
        createParty("Reference", data.reference)
      );
      noteLbl.textContent = "Reason";
      noteText.textContent = data.reason || "—";
    }
    noteBlock.append(noteLbl, noteText);

    const summary = document.createElement("div");
    summary.className = "order-doc__summary";
    const due = document.createElement("div");
    due.className = "order-doc__due";
    const dueLbl = document.createElement("span");
    dueLbl.className = "order-doc__label";
    dueLbl.textContent = "Amount";
    const dueBox = document.createElement("div");
    dueBox.className = "order-doc__due-box";
    dueBox.textContent = amountText;
    due.append(dueLbl, dueBox);
    summary.appendChild(due);

    doc.append(parties, summary, noteBlock);

    if (data.docUrl) {
      const docBlock = document.createElement("div");
      docBlock.className = "ar-doc-note-block";
      const docLbl = document.createElement("span");
      docLbl.className = "order-doc__label";
      docLbl.textContent = "Supporting document";
      const docActions = document.createElement("div");
      docActions.className = "ar-detail-dl__doc-actions";

      const viewLink = document.createElement("a");
      viewLink.className = "btn btn--secondary btn--sm";
      viewLink.href = `${data.docUrl}?inline=true`;
      viewLink.target = "_blank";
      viewLink.rel = "noopener";
      viewLink.innerHTML = '<i class="bi bi-eye" aria-hidden="true"></i><span>View document</span>';

      const dlLink = document.createElement("a");
      dlLink.className = "btn btn--secondary btn--sm";
      dlLink.href = data.docUrl;
      dlLink.innerHTML = '<i class="bi bi-download" aria-hidden="true"></i><span>Download</span>';

      docActions.append(viewLink, dlLink);
      docBlock.append(docLbl, docActions);
      doc.appendChild(docBlock);
    }

    drawerBody.replaceChildren(doc);

    drawer.classList.add("is-open");
    backdrop?.classList.add("is-open");
    drawer.setAttribute("aria-hidden", "false");
    drawerClose?.focus();
  };

  drawerClose?.addEventListener("click", closeDrawer);
  backdrop?.addEventListener("click", closeDrawer);
  drawer?.querySelectorAll("[data-ar-drawer-close]").forEach((btn) => btn.addEventListener("click", closeDrawer));
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && drawer?.classList.contains("is-open")) {
      event.preventDefault();
      closeDrawer();
    }
  });

  document.addEventListener("click", (event) => {
    const viewBtn = event.target.closest("[data-ar-open-detail]");
    const row = event.target.closest("tr[data-ar-detail-kind]");
    if (!row) return;
    if (!viewBtn && event.target.closest("a, button")) return;
    event.preventDefault();
    openDetailDrawer(row.dataset.arDetailKind, row.dataset, viewBtn || row);
  });

  if (!dialog) return;

  let activeMode = "payments";
  let currentPage = 1;
  let lastModalTrigger = null;

  const populateSelect = (select, placeholder, values) => {
    select.replaceChildren();
    const allOpt = document.createElement("option");
    allOpt.value = "";
    allOpt.textContent = placeholder;
    select.appendChild(allOpt);
    values.forEach((val) => {
      const opt = document.createElement("option");
      opt.value = val;
      opt.textContent = val.replace(/_/g, " ");
      select.appendChild(opt);
    });
  };

  const buildViewAction = () => {
    const btn = document.createElement("button");
    btn.className = "table-action__link text-action";
    btn.type = "button";
    btn.dataset.arOpenDetail = "";
    btn.textContent = "View";
    return btn;
  };

  const renderModal = () => {
    const isPayments = activeMode === "payments";
    const source = isPayments ? payments : adjustments;
    const query = (modalSearch?.value || "").trim().toLowerCase();
    const f1 = modalFilter1?.value || "";
    const f2 = modalFilter2?.value || "";
    const dateVal = modalDate?.value || "";

    const filtered = source.filter((item) => {
      if (isPayments) {
        if (query && !(item.reference || "").toLowerCase().includes(query)) return false;
        if (f1 && item.method !== f1) return false;
        if (dateVal && item.isoDate !== dateVal) return false;
        return true;
      }
      if (query && !(item.reason || "").toLowerCase().includes(query)
          && !(item.reference || "").toLowerCase().includes(query)) return false;
      if (f1 && item.direction !== f1) return false;
      if (f2 && item.status !== f2) return false;
      return true;
    });

    const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
    currentPage = Math.min(Math.max(1, currentPage), totalPages);
    const start = (currentPage - 1) * PAGE_SIZE;
    const pageItems = filtered.slice(start, start + PAGE_SIZE);

    if (modalTbody) {
      modalTbody.replaceChildren();
      if (pageItems.length === 0) {
        const tr = document.createElement("tr");
        const td = document.createElement("td");
        td.colSpan = 5;
        td.textContent = "No matching records.";
        tr.appendChild(td);
        modalTbody.appendChild(tr);
      } else {
        pageItems.forEach((item) => {
          const tr = document.createElement("tr");
          tr.className = "ar-clickable-row";
          tr.dataset.arDetailKind = isPayments ? "payment" : "adjustment";
          Object.entries(item).forEach(([k, v]) => { tr.dataset[k] = v; });

          if (isPayments) {
            const c1 = document.createElement("td");
            c1.className = "ar-col-date";
            c1.textContent = item.date || "—";
            const c2 = document.createElement("td");
            c2.className = "ar-col-method";
            c2.textContent = (item.method || "").replace(/_/g, " ");
            const c3 = document.createElement("td");
            c3.className = "ar-col-text";
            const span = document.createElement("span");
            span.className = "ar-clamp-2";
            span.textContent = item.reference || "—";
            c3.appendChild(span);
            const c4 = document.createElement("td");
            c4.className = "num ar-col-amount";
            c4.textContent = item.amountFormatted || "0 ₫";
            const c5 = document.createElement("td");
            c5.className = "table-action-col ar-col-action";
            c5.appendChild(buildViewAction());
            tr.append(c1, c2, c3, c4, c5);
          } else {
            const c1 = document.createElement("td");
            c1.className = "ar-col-direction";
            c1.textContent = item.direction || "—";
            const c2 = document.createElement("td");
            c2.className = "ar-col-text";
            const span = document.createElement("span");
            span.className = "ar-clamp-2";
            span.textContent = item.reason || "—";
            const reference = document.createElement("span");
            reference.className = "subtext";
            reference.textContent = item.reference ? `Ref. ${item.reference}` : "";
            c2.appendChild(reference);
            c2.appendChild(span);
            const c3 = document.createElement("td");
            c3.className = "ar-col-status";
            c3.textContent = item.status || "—";
            const c4 = document.createElement("td");
            c4.className = "num ar-col-amount";
            c4.textContent = item.amountFormatted || "0 ₫";
            const c5 = document.createElement("td");
            c5.className = "table-action-col ar-col-action";
            c5.appendChild(buildViewAction());
            tr.append(c1, c2, c3, c4, c5);
          }
          modalTbody.appendChild(tr);
        });
      }
    }

    if (modalCount) {
      modalCount.textContent = filtered.length === 0
        ? "0 items"
        : `Showing ${start + 1}–${start + pageItems.length} of ${filtered.length}`;
    }
    if (modalPage) modalPage.textContent = `Page ${currentPage} of ${totalPages}`;
    if (modalPrev) modalPrev.disabled = currentPage <= 1;
    if (modalNext) modalNext.disabled = currentPage >= totalPages;
  };

  const openModal = (mode, trigger) => {
    activeMode = mode;
    currentPage = 1;
    lastModalTrigger = trigger || null;
    const isPayments = mode === "payments";

    if (dialogTitle) {
      dialogTitle.textContent = isPayments
        ? `Payment history (${payments.length})`
        : `Adjustments (${adjustments.length})`;
    }
    if (modalSearch) {
      modalSearch.value = "";
      modalSearch.placeholder = isPayments ? "Search reference..." : "Search reference or reason...";
    }
    if (modalDate) modalDate.value = "";

    if (modalTable) {
      modalTable.classList.toggle("ar-history-table--payments", isPayments);
      modalTable.classList.toggle("ar-history-table--adjustments", !isPayments);
    }

    if (modalThead) {
      modalThead.innerHTML = isPayments
        ? '<tr><th class="ar-col-date">Date</th><th class="ar-col-method">Method</th><th class="ar-col-text">Reference</th><th class="num ar-col-amount">Amount</th><th class="table-action-col ar-col-action">Action</th></tr>'
        : '<tr><th class="ar-col-direction">Direction</th><th class="ar-col-text">Reason</th><th class="ar-col-status">Status</th><th class="num ar-col-amount">Amount</th><th class="table-action-col ar-col-action">Action</th></tr>';
    }

    if (isPayments) {
      const methods = [...new Set(payments.map((p) => p.method).filter(Boolean))];
      if (modalFilter1Label) modalFilter1Label.textContent = "Method";
      if (modalFilter1) populateSelect(modalFilter1, "All methods", methods);
      if (modalFilter1Wrap) modalFilter1Wrap.hidden = false;
      if (modalFilter2Wrap) modalFilter2Wrap.hidden = true;
      if (modalDateWrap) modalDateWrap.hidden = false;
    } else {
      const directions = [...new Set(adjustments.map((a) => a.direction).filter(Boolean))];
      const statuses = [...new Set(adjustments.map((a) => a.status).filter(Boolean))];
      if (modalFilter1Label) modalFilter1Label.textContent = "Direction";
      if (modalFilter1) populateSelect(modalFilter1, "All directions", directions);
      if (modalFilter2Label) modalFilter2Label.textContent = "Status";
      if (modalFilter2) populateSelect(modalFilter2, "All statuses", statuses);
      if (modalFilter1Wrap) modalFilter1Wrap.hidden = false;
      if (modalFilter2Wrap) modalFilter2Wrap.hidden = false;
      if (modalDateWrap) modalDateWrap.hidden = true;
    }

    renderModal();
    if (typeof dialog.showModal === "function") {
      dialog.showModal();
    } else {
      dialog.setAttribute("open", "open");
    }
    modalSearch?.focus();
  };

  const closeModal = () => {
    if (typeof dialog.close === "function" && dialog.open) {
      dialog.close();
    } else {
      dialog.removeAttribute("open");
    }
    if (lastModalTrigger?.isConnected) lastModalTrigger.focus();
  };

  document.querySelectorAll("[data-ar-view-all]").forEach((btn) => {
    btn.addEventListener("click", () => openModal(btn.dataset.arViewAll, btn));
  });
  dialog.querySelectorAll("[data-ar-modal-close]").forEach((btn) => btn.addEventListener("click", closeModal));
  dialog.addEventListener("click", (event) => {
    if (event.target === dialog) closeModal();
  });

  modalSearch?.addEventListener("input", () => { currentPage = 1; renderModal(); });
  modalFilter1?.addEventListener("change", () => { currentPage = 1; renderModal(); });
  modalFilter2?.addEventListener("change", () => { currentPage = 1; renderModal(); });
  modalDate?.addEventListener("change", () => { currentPage = 1; renderModal(); });
  modalReset?.addEventListener("click", () => {
    if (modalSearch) modalSearch.value = "";
    if (modalFilter1) modalFilter1.value = "";
    if (modalFilter2) modalFilter2.value = "";
    if (modalDate) modalDate.value = "";
    currentPage = 1;
    renderModal();
  });
  modalPrev?.addEventListener("click", () => { currentPage -= 1; renderModal(); });
  modalNext?.addEventListener("click", () => { currentPage += 1; renderModal(); });
})();

