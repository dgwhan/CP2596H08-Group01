(() => {
  const drawer = document.getElementById("ar-statement-drawer");
  const backdrop = document.getElementById("ar-statement-backdrop");
  const meta = document.getElementById("ar-statement-meta");
  const body = document.getElementById("ar-statement-body");
  const closeBtn = document.getElementById("ar-statement-close");
  const openInvoiceLink = document.getElementById("ar-statement-open-invoice");
  if (!drawer || !backdrop || !body || !closeBtn) return;

  let lastTrigger = null;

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

  const createRow = (no, label, amount) => {
    const tr = document.createElement("tr");
    const c1 = document.createElement("td");
    c1.className = "order-doc__no";
    c1.textContent = `${no}.`;
    const c2 = document.createElement("td");
    c2.textContent = label;
    const c3 = document.createElement("td");
    c3.className = "num";
    c3.textContent = amount || "—";
    tr.append(c1, c2, c3);
    return tr;
  };

  const closeDrawer = () => {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    if (lastTrigger?.isConnected) lastTrigger.focus();
  };

  document.addEventListener("click", (event) => {
    const link = event.target.closest("a[data-statement-detail]");
    if (!link || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    lastTrigger = link;

    const row = link.closest("tr");
    const cells = row ? [...row.children] : [];
    const text = (idx) => cells[idx]?.textContent?.trim() || "—";
    const date = text(0);
    const reference = text(1);
    const description = text(2);
    const debit = text(3);
    const credit = text(4);
    const balance = text(5);

    if (meta) meta.textContent = `${date} · ${reference}`;

    const doc = document.createElement("div");
    doc.className = "order-doc";

    const parties = document.createElement("div");
    parties.className = "order-doc__parties";
    parties.append(createParty("Date", date), createParty("Reference", reference));

    const tableWrap = document.createElement("div");
    tableWrap.className = "order-doc__table-wrap";
    const table = document.createElement("table");
    table.className = "order-doc__table";
    table.innerHTML = '<thead><tr><th class="order-doc__no">No.</th><th>Entry</th><th class="num">Amount</th></tr></thead>';
    const tbody = document.createElement("tbody");
    tbody.append(
      createRow(1, "Debit (Issued / +Adj)", debit),
      createRow(2, "Credit (Paid / −Adj)", credit)
    );
    table.appendChild(tbody);
    tableWrap.appendChild(table);

    const summary = document.createElement("div");
    summary.className = "order-doc__summary";
    const due = document.createElement("div");
    due.className = "order-doc__due";
    const dueLbl = document.createElement("span");
    dueLbl.className = "order-doc__label";
    dueLbl.textContent = "Running balance";
    const dueBox = document.createElement("div");
    dueBox.className = "order-doc__due-box";
    dueBox.textContent = balance;
    due.append(dueLbl, dueBox);
    summary.appendChild(due);

    const descBlock = document.createElement("div");
    descBlock.className = "ar-doc-note-block";
    const descLbl = document.createElement("span");
    descLbl.className = "order-doc__label";
    descLbl.textContent = "Description";
    const descText = document.createElement("p");
    descText.className = "ar-doc-note-block__text";
    descText.textContent = description;
    descBlock.append(descLbl, descText);

    doc.append(parties, tableWrap, summary, descBlock);
    body.replaceChildren(doc);

    if (openInvoiceLink) openInvoiceLink.href = link.href;
    drawer.classList.add("is-open");
    backdrop.classList.add("is-open");
    drawer.setAttribute("aria-hidden", "false");
    closeBtn.focus();
  });

  closeBtn.addEventListener("click", closeDrawer);
  backdrop.addEventListener("click", closeDrawer);
  drawer.querySelectorAll("[data-ar-statement-close]").forEach((btn) => btn.addEventListener("click", closeDrawer));
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && drawer.classList.contains("is-open")) {
      event.preventDefault();
      closeDrawer();
    }
  });
})();

