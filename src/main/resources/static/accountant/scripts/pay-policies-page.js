(() => {
  const dialog = document.getElementById("policy-form-dialog");
  const form = document.getElementById("pay-policy-form");
  const replacementDialog = document.getElementById("policy-replacement-dialog");
  const drawer = document.getElementById("policy-drawer");
  const backdrop = document.getElementById("policy-drawer-backdrop");

  document.getElementById("open-policy-create")?.addEventListener("click", () => dialog?.showModal());
  const replacementConfirm = {
    policyId: null,
    effectiveFrom: null
  };
  const replacementDateLabel = (isoDate) => {
    const [year, month, day] = isoDate.split("-").map(Number);
    return new Intl.DateTimeFormat("en-GB").format(new Date(year, month - 1, day));
  };
  const previousDay = (isoDate) => {
    const [year, month, day] = isoDate.split("-").map(Number);
    const date = new Date(year, month - 1, day);
    date.setDate(date.getDate() - 1);
    return new Intl.DateTimeFormat("en-GB").format(date);
  };
  form?.addEventListener("submit", (event) => {
    if (form.dataset.editing === "true") return;
    const confirmedId = form.querySelector("[data-confirm-end-policy-id]");
    if (confirmedId?.value) return;
    const staffType = form.querySelector('[name="staffType"]')?.value;
    const effectiveFrom = form.querySelector('[name="effectiveFrom"]')?.value;
    const effectiveTo = form.querySelector('[name="effectiveTo"]')?.value;
    if (!staffType || !effectiveFrom || (effectiveTo && effectiveTo < effectiveFrom)) return;
    const existing = [...document.querySelectorAll("[data-open-ended-policy]")].find((policy) =>
      policy.dataset.staffType === staffType && effectiveFrom > policy.dataset.effectiveFrom);
    if (!existing) return;

    event.preventDefault();
    replacementConfirm.policyId = existing.dataset.policyId;
    replacementConfirm.effectiveFrom = effectiveFrom;
    document.querySelector("[data-old-policy-name]").textContent = `${staffType} · policy #${existing.dataset.policyId}`;
    document.querySelector("[data-old-policy-start]").textContent = replacementDateLabel(existing.dataset.effectiveFrom);
    document.querySelector("[data-old-policy-end]").textContent = previousDay(effectiveFrom);
    document.querySelector("[data-new-policy-start]").textContent = replacementDateLabel(effectiveFrom);
    document.querySelector("[data-new-policy-lock-date]").textContent = replacementDateLabel(effectiveFrom);
    replacementDialog?.showModal();
  });
  document.querySelector("[data-cancel-policy-replacement]")?.addEventListener("click", () => replacementDialog?.close());
  document.querySelector("[data-confirm-policy-replacement]")?.addEventListener("click", () => {
    if (!form || !replacementConfirm.policyId || !replacementConfirm.effectiveFrom) return;
    const confirmedId = form.querySelector("[data-confirm-end-policy-id]");
    if (confirmedId) confirmedId.value = replacementConfirm.policyId;
    replacementDialog?.close();
    form.requestSubmit();
  });
  document.querySelectorAll("[data-policy-dialog-close]").forEach((button) => {
    button.addEventListener("click", () => dialog?.close());
  });
  if (dialog?.dataset.open === "true") dialog.showModal();

  const closeDrawer = () => {
    drawer?.classList.remove("is-open");
    backdrop?.classList.remove("is-open");
    drawer?.setAttribute("aria-hidden", "true");
  };
  const openDrawer = (data) => {
    const set = (id, value) => { const el = document.getElementById(id); if (el) el.textContent = value || "—"; };
    const formatVnd = (value) => `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(Number(value) || 0)} ₫`;
    set("policy-drawer-title", `${data.staff || ""} pay policy`);
    set("policy-drawer-meta", data.effectivity);
    set("policy-detail-period", data.period);
    set("policy-detail-effectivity", data.effectivity);
    set("policy-detail-order", formatVnd(data.order));
    set("policy-detail-trip", formatVnd(data.trip));
    set("policy-detail-bonus", data.bonus);
    set("policy-detail-allowance", data.allowance);
    set("policy-detail-penalty", data.penalty);
    const edit = document.getElementById("policy-detail-edit");
    const end = document.getElementById("policy-detail-end");
    if (edit) { edit.href = data.editUrl || "#"; edit.hidden = data.editable !== "true"; }
    if (end) { end.href = data.endUrl || "#"; end.hidden = !(data.inUse === "true" && data.period?.startsWith("From ")); }
    drawer?.classList.add("is-open");
    backdrop?.classList.add("is-open");
    drawer?.setAttribute("aria-hidden", "false");
  };
  document.querySelectorAll("[data-policy-detail]").forEach((button) => {
    button.addEventListener("click", () => {
      const trigger = button.closest("tr")?.querySelector("[data-policy-detail][data-staff]");
      if (trigger) openDrawer(trigger.dataset);
    });
  });
  document.querySelectorAll("[data-policy-drawer-close]").forEach((button) => button.addEventListener("click", closeDrawer));
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape") closeDrawer();
  });

  const allowanceSelect = document.getElementById("allowanceMode");
  const syncSelectFields = (select, selector) => {
    if (!select) return;
    const sync = () => {
      document.querySelectorAll(selector).forEach((field) => {
        field.disabled = !select.value;
        field.required = Boolean(select.value);
        if (!select.value) field.value = "";
      });
      document.querySelectorAll("[data-allowance-dependent]").forEach((field) => { field.hidden = !select.value; });
    };
    select.addEventListener("change", sync);
    sync();
  };
  syncSelectFields(allowanceSelect, "[data-requires-allowance]");

  const bonusTargets = [...document.querySelectorAll("[data-bonus-target]")];
  const syncBonusFields = () => {
    const selected = bonusTargets.some((target) => target.checked);
    document.querySelectorAll("[data-requires-bonus]").forEach((field) => {
      field.disabled = !selected;
      field.required = selected;
      if (!selected) field.value = "";
    });
    document.querySelectorAll("[data-bonus-dependent]").forEach((field) => { field.hidden = !selected; });
  };
  bonusTargets.forEach((target) => target.addEventListener("change", syncBonusFields));
  syncBonusFields();

  const adjustmentList = document.querySelector("[data-event-adjustment-list]");
  const adjustmentTemplate = document.getElementById("event-adjustment-template");
  const reindexAdjustments = () => {
    if (!adjustmentList) return;
    [...adjustmentList.querySelectorAll("[data-event-adjustment-row]")].forEach((row, index) => {
      const name = row.querySelector('input[type="text"]');
      const amount = row.querySelector('input[type="number"]');
      if (name) name.name = `eventAdjustments[${index}].name`;
      if (amount) amount.name = `eventAdjustments[${index}].amount`;
    });
  };
  document.querySelector("[data-add-event-adjustment]")?.addEventListener("click", () => {
    if (!adjustmentList || !adjustmentTemplate || adjustmentList.children.length >= 20) return;
    const row = adjustmentTemplate.content.firstElementChild.cloneNode(true);
    adjustmentList.append(row);
    reindexAdjustments();
    row.querySelector("input")?.focus();
  });
  adjustmentList?.addEventListener("click", (event) => {
    const remove = event.target.closest("[data-remove-event-adjustment]");
    if (!remove) return;
    remove.closest("[data-event-adjustment-row]")?.remove();
    reindexAdjustments();
  });
  reindexAdjustments();

})();
