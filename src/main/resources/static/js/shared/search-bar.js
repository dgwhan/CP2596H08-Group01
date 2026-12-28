// Shared client-side table filtering for pages that opt in with data attributes.
(() => {
  document.querySelectorAll("[data-shared-search-target]").forEach((input) => {
    const table = document.querySelector(input.dataset.sharedSearchTarget);
    if (!table) return;

    const rows = [...table.querySelectorAll("[data-shared-search-item]")];
    const emptyRow = table.querySelector("[data-shared-search-empty]");
    input.addEventListener("input", () => {
      const query = input.value.trim().toLocaleLowerCase();
      let visibleCount = 0;
      rows.forEach((row) => {
        const matches = row.textContent.toLocaleLowerCase().includes(query);
        row.hidden = !matches;
        if (matches) visibleCount += 1;
      });
      if (emptyRow) emptyRow.hidden = !query || visibleCount > 0;
    });
  });
})();
