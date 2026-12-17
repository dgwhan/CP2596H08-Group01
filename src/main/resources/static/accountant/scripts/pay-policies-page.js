(() => {
  const dialog = document.getElementById("policy-form-dialog");
  const drawer = document.getElementById("policy-drawer");
  const backdrop = document.getElementById("policy-drawer-backdrop");

  document.getElementById("open-policy-create")?.addEventListener("click", () => dialog?.showModal());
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
    if (edit) { edit.href = data.editUrl || "#"; edit.hidden = data.inUse === "true"; }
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

  document.querySelectorAll("[data-penalty-toggle]").forEach((checkbox) => {
    const amount = document.getElementById(checkbox.dataset.penaltyToggle);
    if (!amount) return;
    const sync = () => {
      amount.disabled = !checkbox.checked;
      amount.required = checkbox.checked;
      if (!checkbox.checked) amount.value = "";
      document.querySelector(`[data-penalty-dependent="${checkbox.id}"]`)?.toggleAttribute("hidden", !checkbox.checked);
    };
    checkbox.addEventListener("change", sync);
    sync();
  });

  const preview = document.getElementById("policy-formula-preview");
  if (preview) {
    const value = (id) => Number(document.getElementById(id)?.value) || 0;
    const money = (amount) => `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(amount)} ₫`;
    const updatePreview = () => {
      const staff = document.querySelector('[name="staffType"]');
      const staffLabel = staff?.selectedOptions[0]?.textContent?.trim();
      const parts = [];
      if (document.getElementById("perOrderAmount")?.value) parts.push(`${money(value("perOrderAmount"))} per eligible order`);
      if (document.getElementById("perTripAmount")?.value) parts.push(`${money(value("perTripAmount"))} per completed trip`);
      if (bonusTargets.some((target) => target.checked)) {
        const threshold = value("bonusThreshold");
        if (threshold > 0) {
          parts.push(`one-time bonus ${money(value("bonusAmount"))} when ${threshold}+ ${bonusTargets.filter((target) => target.checked).map((target) => target.closest("label")?.innerText.trim()).join(" / ")}`);
        }
      }
      const allowance = document.getElementById("allowanceMode");
      if (allowance?.value) parts.push(`${allowance.selectedOptions[0].textContent.trim()} allowance ${money(value("allowanceAmount"))}`);
      document.querySelectorAll("[data-penalty-toggle]:checked").forEach((toggle) => {
        const label = toggle.closest("label")?.innerText.replace(/^\s*Enable\s*/i, "").trim() || "event";
        parts.push(`${label}: ${money(value(toggle.dataset.penaltyToggle))}`);
      });
      preview.textContent = staffLabel && parts.length
        ? `${staffLabel}: ${parts.join(" · ")}.`
        : "Select a staff type and enter the compensation amounts to preview this policy.";
    };
    document.querySelectorAll("#policy-form-dialog input, #policy-form-dialog select").forEach((field) => {
      field.addEventListener("input", updatePreview);
      field.addEventListener("change", updatePreview);
    });
    updatePreview();
  }
})();
