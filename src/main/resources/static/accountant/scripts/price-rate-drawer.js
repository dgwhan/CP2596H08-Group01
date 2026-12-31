(function () {
  const drawer = document.getElementById("price-rate-drawer");
  const backdrop = document.getElementById("rate-drawer-backdrop");
  if (!drawer || !backdrop) return;

  const tableId = drawer.dataset.tableId || "";
  const isParentDraft = drawer.dataset.tableStatus === "DRAFT";

  const titleEl = document.getElementById("rate-drawer-title");
  const metaEl = document.getElementById("rate-drawer-meta");
  const metaRouteEl = document.getElementById("rate-drawer-meta-route");
  const metaServiceEl = document.getElementById("rate-drawer-meta-service");

  const detailView = document.getElementById("rate-detail-view");
  const formView = document.getElementById("rate-form-view");
  const footerDetail = document.getElementById("rate-footer-detail");
  const footerForm = document.getElementById("rate-footer-form");

  // Detail elements
  const detailLockAlert = document.getElementById("rate-detail-lock-alert");
  const detailLockStatus = document.getElementById("rate-detail-lock-status");
  const detailFromZone = document.getElementById("rate-detail-from-zone");
  const detailToZone = document.getElementById("rate-detail-to-zone");
  const detailService = document.getElementById("rate-detail-service");
  const detailWeightFrom = document.getElementById("rate-detail-weight-from");
  const detailWeightTo = document.getElementById("rate-detail-weight-to");
  const detailBasePrice = document.getElementById("rate-detail-base-price");
  const detailExtraPrice = document.getElementById("rate-detail-extra-price");
  const detailCreated = document.getElementById("rate-detail-created");
  const detailUpdated = document.getElementById("rate-detail-updated");
  const btnDetailEdit = document.getElementById("btn-rate-detail-edit");

  // Form elements
  const formId = document.getElementById("rate-form-id");
  const formFromZone = document.getElementById("rate-from-zone");
  const formToZone = document.getElementById("rate-to-zone");
  const formServiceType = document.getElementById("rate-service-type");
  const formWeightFrom = document.getElementById("rate-weight-from");
  const formWeightTo = document.getElementById("rate-weight-to");
  const formBasePrice = document.getElementById("rate-base-price");
  const formExtraPrice = document.getElementById("rate-extra-price");
  const formLockAlert = document.getElementById("rate-form-lock-alert");
  const formLockStatus = document.getElementById("rate-form-lock-status");
  const btnFormSubmit = document.getElementById("btn-rate-form-submit");

  const rows = Array.from(document.querySelectorAll("#price-rates-grid tbody tr[data-row]"));
  const defaultAction = formView.getAttribute("action") || ("/price-table-list/" + tableId + "/rates");

  let currentMode = null;
  let currentData = null;
  let originalValues = {};

  function readRowData(tr) {
    return {
      id: tr.dataset.id || "",
      fromZoneId: tr.dataset.fromZoneId || "",
      fromZoneLabel: tr.dataset.fromZoneLabel || "-",
      toZoneId: tr.dataset.toZoneId || "",
      toZoneLabel: tr.dataset.toZoneLabel || "-",
      service: tr.dataset.service || "",
      weightFrom: tr.dataset.weightFrom || "",
      weightTo: tr.dataset.weightTo || "",
      basePrice: tr.dataset.basePrice || "",
      extraPrice: tr.dataset.extraPrice || "",
      basePriceFmt: tr.dataset.basePriceFmt || "-",
      extraPriceFmt: tr.dataset.extraPriceFmt || "-",
      created: tr.dataset.created || "-",
      updated: tr.dataset.updated || "-"
    };
  }

  function clearDirtyState() {
    formView.querySelectorAll(".field").forEach((f) => f.classList.remove("is-dirty"));
  }

  function updateDirtyState() {
    if (currentMode !== "update" || !isParentDraft) return;

    const checks = [
      ["fromZoneId", formFromZone.value !== originalValues.fromZoneId],
      ["toZoneId", formToZone.value !== originalValues.toZoneId],
      ["serviceType", formServiceType.value !== originalValues.service],
      ["weightFromKg", formWeightFrom.value !== originalValues.weightFrom],
      ["weightToKg", formWeightTo.value !== originalValues.weightTo],
      ["basePrice", formBasePrice.value !== originalValues.basePrice],
      ["extraPricePerKg", formExtraPrice.value !== originalValues.extraPrice]
    ];

    let anyDirty = false;
    checks.forEach(([key, dirty]) => {
      const field = formView.querySelector('[data-field="' + key + '"]');
      if (field) field.classList.toggle("is-dirty", dirty);
      if (dirty) anyDirty = true;
    });

    btnFormSubmit.disabled = !anyDirty;
  }

  function setFormDisabled(disabled) {
    [formFromZone, formToZone, formServiceType].forEach((sel) => {
      sel.disabled = disabled;
    });
    [formWeightFrom, formWeightTo, formBasePrice, formExtraPrice].forEach((inp) => {
      inp.readOnly = disabled;
    });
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
    if (!isParentDraft) return;
    currentMode = "create";
    currentData = null;
    clearDirtyState();

    titleEl.textContent = "Add rate";
    metaEl.hidden = true;
    metaRouteEl.textContent = "";
    metaServiceEl.textContent = "";

    detailView.hidden = true;
    footerDetail.hidden = true;
    detailLockAlert.hidden = true;

    formView.hidden = false;
    formView.action = defaultAction;
    footerForm.hidden = false;
    formLockAlert.hidden = true;

    btnFormSubmit.hidden = false;
    btnFormSubmit.disabled = false;
    btnFormSubmit.textContent = "Add rate";

    setFormDisabled(false);
    formId.value = "";
    formFromZone.value = "";
    formToZone.value = "";
    if (formServiceType.options.length > 0) {
      formServiceType.selectedIndex = 0;
    }
    formWeightFrom.value = "";
    formWeightTo.value = "";
    formBasePrice.value = "";
    formExtraPrice.value = "";

    drawer.classList.add("is-modal");
    openDrawerShell();
    setTimeout(() => formFromZone.focus(), 50);
  }

  function openDetail(data, tr) {
    currentMode = "detail";
    currentData = data;
    clearDirtyState();
    rows.forEach((r) => r.classList.toggle("is-selected", r === tr));

    titleEl.textContent = "Rate details";
    metaEl.hidden = false;
    metaRouteEl.textContent = data.fromZoneLabel + " -> " + data.toZoneLabel;
    metaServiceEl.textContent = data.service;

    detailView.hidden = false;
    footerDetail.hidden = false;
    formView.hidden = true;
    footerForm.hidden = true;

    detailLockAlert.hidden = isParentDraft;
    detailLockStatus.textContent = drawer.dataset.tableStatus || "LOCKED";

    detailFromZone.textContent = data.fromZoneLabel;
    detailToZone.textContent = data.toZoneLabel;
    detailService.textContent = data.service;
    detailWeightFrom.textContent = data.weightFrom;
    detailWeightTo.textContent = data.weightTo;
    detailBasePrice.textContent = data.basePriceFmt;
    detailExtraPrice.textContent = data.extraPriceFmt;
    detailCreated.textContent = data.created;
    detailUpdated.textContent = data.updated;

    btnDetailEdit.hidden = !isParentDraft;

    drawer.classList.remove("is-modal");
    openDrawerShell();
  }

  function openUpdate(data, tr) {
    currentMode = "update";
    currentData = data;
    clearDirtyState();
    if (tr) rows.forEach((r) => r.classList.toggle("is-selected", r === tr));

    titleEl.textContent = isParentDraft ? "Edit rate" : "View locked rate";
    metaEl.hidden = false;
    metaRouteEl.textContent = data.fromZoneLabel + " -> " + data.toZoneLabel;
    metaServiceEl.textContent = data.service;

    detailView.hidden = true;
    footerDetail.hidden = true;
    formView.hidden = false;
    formView.action = defaultAction;
    footerForm.hidden = false;

    formId.value = data.id;
    formFromZone.value = data.fromZoneId;
    formToZone.value = data.toZoneId;
    formServiceType.value = data.service;
    formWeightFrom.value = data.weightFrom;
    formWeightTo.value = data.weightTo;
    formBasePrice.value = data.basePrice;
    formExtraPrice.value = data.extraPrice;

    originalValues = {
      fromZoneId: data.fromZoneId,
      toZoneId: data.toZoneId,
      service: data.service,
      weightFrom: data.weightFrom,
      weightTo: data.weightTo,
      basePrice: data.basePrice,
      extraPrice: data.extraPrice
    };

    if (isParentDraft) {
      formLockAlert.hidden = true;
      setFormDisabled(false);
      btnFormSubmit.hidden = false;
      btnFormSubmit.textContent = "Save changes";
      btnFormSubmit.disabled = true;
    } else {
      formLockAlert.hidden = false;
      formLockStatus.textContent = drawer.dataset.tableStatus || "LOCKED";
      setFormDisabled(true);
      btnFormSubmit.hidden = true;
    }

    drawer.classList.add("is-modal");
    openDrawerShell();
    if (isParentDraft) setTimeout(() => formFromZone.focus(), 50);
  }

  window.PriceRateDrawer = {
    openCreate,
    openDetail,
    openUpdate,
    close: closeDrawer,
    readRowData
  };

  document.getElementById("rate-drawer-close")?.addEventListener("click", closeDrawer);
  backdrop.addEventListener("click", closeDrawer);
  document.querySelectorAll("[data-rate-drawer-close]").forEach((btn) => {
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

  [formFromZone, formToZone, formServiceType, formWeightFrom, formWeightTo, formBasePrice, formExtraPrice].forEach((el) => {
    el.addEventListener("input", updateDirtyState);
    el.addEventListener("change", updateDirtyState);
  });
})();
