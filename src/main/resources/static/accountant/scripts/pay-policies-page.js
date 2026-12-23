(() => {
  const dialog = document.getElementById("policy-form-dialog");
  const form = document.getElementById("pay-policy-form");
  const replacementDialog = document.getElementById("policy-replacement-dialog");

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

  const allowanceSelect = document.getElementById("allowanceMode");
  const syncSelectFields = (select, selector) => {
    if (!select) return;
    const sync = () => {
      document.querySelectorAll(selector).forEach((field) => {
        field.disabled = !select.value;
        field.required = Boolean(select.value);
        if (!select.value) field.value = "";
      });
      document.querySelectorAll("[data-allowance-dependent]").forEach((field) => {
        field.hidden = !select.value;
      });
    };
    select.addEventListener("change", sync);
    sync();
  };
  syncSelectFields(allowanceSelect, "[data-requires-allowance]");

  const bonusTargets = [...document.querySelectorAll("[data-bonus-target]")];
  const syncBonusFields = () => {
    const selected = bonusTargets.some((target) => target.checked);
    document.querySelectorAll("[data-bonus-dependent]").forEach((field) => {
      field.hidden = !selected;
    });
    document.querySelectorAll("[data-bonus-empty-hint]").forEach((hint) => {
      hint.hidden = selected;
    });
  };
  bonusTargets.forEach((target) => target.addEventListener("change", syncBonusFields));
  syncBonusFields();

  // Show only the fields that apply to the selected staff type.
  const staffTypeSelect = form?.querySelector('[name="staffType"]');
  const syncStaffType = () => {
    form.querySelectorAll("[data-staff-only]").forEach((block) => {
      const visible = block.dataset.staffOnly === staffTypeSelect.value;
      block.hidden = !visible;
      if (!staffTypeSelect.value) return;
      block.querySelectorAll("input").forEach((input) => {
        if (input.type === "checkbox") {
          if (!visible) input.checked = false;
        } else if (!visible) {
          if (input.dataset.kept === undefined) input.dataset.kept = input.value;
          input.value = input.required ? "0" : "";
        } else if (input.dataset.kept !== undefined) {
          input.value = input.dataset.kept;
          delete input.dataset.kept;
        }
      });
    });
    syncBonusFields();
  };
  staffTypeSelect?.addEventListener("change", syncStaffType);
  if (staffTypeSelect) syncStaffType();
})();