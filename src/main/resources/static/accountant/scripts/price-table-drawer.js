(function () {
  const drawer = document.getElementById("price-table-drawer");
  const backdrop = document.getElementById("drawer-backdrop");
  if (!drawer || !backdrop) return;

  const titleEl = document.getElementById("drawer-title");
  const metaEl = document.getElementById("drawer-meta");
  const metaCodeEl = document.getElementById("drawer-meta-code");
  const metaStatusEl = document.getElementById("drawer-meta-status");

  const detailView = document.getElementById("drawer-detail-view");
  const formView = document.getElementById("drawer-form-view");
  const footerDetail = document.getElementById("footer-detail");
  const footerForm = document.getElementById("footer-form");

  // Detail elements
  const detailLockAlert = document.getElementById("detail-lock-alert");
  const detailLockStatus = document.getElementById("detail-lock-status");
  const detailCode = document.getElementById("detail-code");
  const detailName = document.getElementById("detail-name");
  const detailFrom = document.getElementById("detail-from");
  const detailTo = document.getElementById("detail-to");
  const detailDivisor = document.getElementById("detail-divisor");
  const detailStatus = document.getElementById("detail-status");
  const detailCreated = document.getElementById("detail-created");
  const detailUpdated = document.getElementById("detail-updated");
  const detailRatesLink = document.getElementById("detail-rates-link");
  const btnDetailEdit = document.getElementById("btn-detail-edit");
  const detailDuplicateForm = document.getElementById("detail-duplicate-form");
  const btnCopyCode = document.getElementById("btn-copy-code");

  // Form elements
  const formId = document.getElementById("form-id");
  const formCode = document.getElementById("form-code");
  const formName = document.getElementById("form-name");
  const formFrom = document.getElementById("form-from");
  const formTo = document.getElementById("form-to");
  const formDivisor = document.getElementById("form-divisor");
  const lockAlert = document.getElementById("drawer-lock-alert");
  const lockStatusText = document.getElementById("lock-status-text");
  const btnFormSubmit = document.getElementById("btn-form-submit");
  const formDuplicateForm = document.getElementById("form-duplicate-form");

  const rows = Array.from(document.querySelectorAll("#price-tables-grid tbody tr[data-row]"));
  const defaultDivisor = formDivisor?.getAttribute("value") || "6000";

  let currentMode = null;
  let currentData = null;
  let originalValues = {};

  function statusBadgeClass(status) {
    if (status === "ACTIVE") return "badge badge--delivered";
    if (status === "DRAFT") return "badge badge--draft";
    return "badge badge--cancelled";
  }

  function showToast(message, type) {
    const region = document.getElementById("toast-region");
    if (!region) return;
    const el = document.createElement("div");
    el.className = "toast " + (type === "danger" ? "toast--danger" : "toast--success");
    el.textContent = message;
    region.appendChild(el);
    setTimeout(() => el.remove(), 3500);
  }

  document.querySelectorAll("#toast-region .toast").forEach((t) => {
    setTimeout(() => t.remove(), 4500);
  });

  function readRowData(tr) {
    return {
      id: tr.dataset.id || "",
      code: tr.dataset.code || "",
      name: tr.dataset.name || "",
      from: tr.dataset.from || "",
      to: tr.dataset.to || "",
      divisor: tr.dataset.divisor || defaultDivisor,
      status: tr.dataset.status || "DRAFT",
      created: tr.dataset.created || "-",
      updated: tr.dataset.updated || "-"
    };
  }

  function clearDirtyState() {
    formView.querySelectorAll(".field").forEach((f) => f.classList.remove("is-dirty"));
  }

  function updateDirtyState() {
    if (currentMode !== "update") return;
    const isDraft = currentData && currentData.status === "DRAFT";
    if (!isDraft) {
      btnFormSubmit.hidden = true;
      return;
    }

    const checks = [
      ["name", formName.value.trim() !== originalValues.name],
      ["effectiveFrom", formFrom.value !== originalValues.from],
      ["effectiveTo", formTo.value !== originalValues.to],
      ["volumetricDivisor", formDivisor.value !== originalValues.divisor]
    ];

    let anyDirty = false;
    checks.forEach(([key, dirty]) => {
      const field = formView.querySelector('[data-field="' + key + '"]');
      if (field) field.classList.toggle("is-dirty", dirty);
      if (dirty) anyDirty = true;
    });

    btnFormSubmit.disabled = !anyDirty;
  }

  function openDrawerShell() {
    drawer.classList.add("is-open");
    backdrop.classList.add("is-open");
    drawer.setAttribute("aria-hidden", "false");
    backdrop.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
  }

  function closeDrawer() {
    drawer.classList.remove("is-open");
    backdrop.classList.remove("is-open");
    drawer.setAttribute("aria-hidden", "true");
    backdrop.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
    rows.forEach((r) => r.classList.remove("is-selected"));
    clearDirtyState();
    currentMode = null;
  }

  function openCreate() {
    currentMode = "create";
    currentData = null;
    clearDirtyState();

    titleEl.textContent = "Create price table";
    metaEl.hidden = true;
    metaCodeEl.textContent = "";
    metaStatusEl.textContent = "";

    detailView.hidden = true;
    footerDetail.hidden = true;
    detailLockAlert.hidden = true;

    formView.hidden = false;
    footerForm.hidden = false;
    lockAlert.hidden = true;
    formDuplicateForm.hidden = true;

    btnFormSubmit.hidden = false;
    btnFormSubmit.disabled = false;
    btnFormSubmit.textContent = "Save as draft";

    formId.value = "";
    formCode.value = "";
    formCode.readOnly = false;
    formName.value = "";
    formName.readOnly = false;
    formFrom.value = "";
    formFrom.readOnly = false;
    formTo.value = "";
    formTo.readOnly = false;
    formDivisor.value = defaultDivisor;
    formDivisor.readOnly = false;

    drawer.classList.add("is-modal");
    openDrawerShell();
    setTimeout(() => formCode.focus(), 50);
  }

  function openDetail(data, tr) {
    currentMode = "detail";
    currentData = data;
    clearDirtyState();
    rows.forEach((r) => r.classList.toggle("is-selected", r === tr));

    titleEl.textContent = data.name;
    metaEl.hidden = false;
    metaCodeEl.textContent = data.code;
    metaStatusEl.className = statusBadgeClass(data.status);
    metaStatusEl.textContent = data.status;

    detailView.hidden = false;
    footerDetail.hidden = false;
    formView.hidden = true;
    footerForm.hidden = true;

    const isDraft = data.status === "DRAFT";
    detailLockAlert.hidden = isDraft;
    detailLockStatus.textContent = data.status;

    detailCode.textContent = data.code;
    detailName.textContent = data.name;
    detailFrom.textContent = data.from || "-";
    detailTo.textContent = data.to || "Open-ended";
    detailDivisor.textContent = data.divisor;
    detailStatus.textContent = data.status;
    detailCreated.textContent = data.created;
    detailUpdated.textContent = data.updated;
    detailRatesLink.href = "/price-table-list/" + data.id;

    btnDetailEdit.hidden = !isDraft;
    detailDuplicateForm.hidden = isDraft;
    detailDuplicateForm.action = "/price-table-list/" + data.id + "/duplicate";

    drawer.classList.remove("is-modal");
    openDrawerShell();
  }

  function openUpdate(data, tr) {
    currentMode = "update";
    currentData = data;
    clearDirtyState();
    if (tr) rows.forEach((r) => r.classList.toggle("is-selected", r === tr));

    const isDraft = data.status === "DRAFT";
    titleEl.textContent = isDraft ? "Edit price table" : "View locked price table";
    metaEl.hidden = false;
    metaCodeEl.textContent = data.code;
    metaStatusEl.className = statusBadgeClass(data.status);
    metaStatusEl.textContent = data.status;

    detailView.hidden = true;
    footerDetail.hidden = true;
    formView.hidden = false;
    footerForm.hidden = false;

    formId.value = data.id;
    formCode.value = data.code;
    formCode.readOnly = true;

    formName.value = data.name;
    formFrom.value = data.from;
    formTo.value = data.to;
    formDivisor.value = data.divisor;

    formName.readOnly = !isDraft;
    formFrom.readOnly = !isDraft;
    formTo.readOnly = !isDraft;
    formDivisor.readOnly = !isDraft;

    originalValues = {
      name: data.name,
      from: data.from,
      to: data.to,
      divisor: data.divisor
    };

    if (isDraft) {
      lockAlert.hidden = true;
      formDuplicateForm.hidden = true;
      btnFormSubmit.hidden = false;
      btnFormSubmit.textContent = "Save changes";
      btnFormSubmit.disabled = true;
    } else {
      lockAlert.hidden = false;
      lockStatusText.textContent = data.status;
      btnFormSubmit.hidden = true;
      formDuplicateForm.hidden = false;
      formDuplicateForm.action = "/price-table-list/" + data.id + "/duplicate";
    }

    drawer.classList.add("is-modal");
    openDrawerShell();
    if (isDraft) setTimeout(() => formName.focus(), 50);
  }

  window.PriceTableDrawer = {
    openCreate,
    openDetail,
    openUpdate,
    close: closeDrawer,
    readRowData
  };

  document.getElementById("drawer-close")?.addEventListener("click", closeDrawer);
  backdrop.addEventListener("click", closeDrawer);
  document.querySelectorAll("[data-drawer-close]").forEach((btn) => {
    btn.addEventListener("click", closeDrawer);
  });

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && drawer.classList.contains("is-open")) {
      closeDrawer();
    }
  });

  btnDetailEdit?.addEventListener("click", () => {
    if (currentData) openUpdate(currentData, null);
  });

  btnCopyCode?.addEventListener("click", () => {
    const code = detailCode.textContent;
    if (!code) return;
    navigator.clipboard?.writeText(code).then(() => {
      showToast("Copied code " + code, "success");
    });
  });

  [formName, formFrom, formTo, formDivisor].forEach((input) => {
    input.addEventListener("input", updateDirtyState);
    input.addEventListener("change", updateDirtyState);
  });
})();
