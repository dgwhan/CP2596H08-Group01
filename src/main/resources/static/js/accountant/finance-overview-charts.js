(() => {
  const dataRoot = document.getElementById("finance-chart-data");
  if (!dataRoot || typeof window.Chart === "undefined") return;

  const readSeries = (name) => Array.from(
    dataRoot.querySelectorAll(`[data-series="${name}"] > span`)
  ).map((el) => ({ ...el.dataset }));

  const fmtMillion = (val) => `${new Intl.NumberFormat("vi-VN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number(val) || 0)}M ₫`;

  Chart.defaults.font.family = "'Inter', 'Be Vietnam Pro', system-ui, -apple-system, sans-serif";
  Chart.defaults.color = "#64748b";
  Chart.defaults.plugins.tooltip.backgroundColor = "#0f172a";
  Chart.defaults.plugins.tooltip.padding = 10;
  Chart.defaults.plugins.tooltip.cornerRadius = 6;
  Chart.defaults.plugins.tooltip.displayColors = true;

  const COLORS = {
    blue: "#1d4ed8",
    blueLight: "#60a5fa",
    amber: "#d97706",
    orange: "#ea580c",
    red: "#dc2626",
    slate: "#94a3b8",
  };

  // 1. Monthly Revenue & Expenses (Line Chart)
  const months = readSeries("months");
  const trendCanvas = document.getElementById("chart-monthly-trend");
  if (trendCanvas && months.length > 0) {
    new Chart(trendCanvas, {
      type: "line",
      data: {
        labels: months.map((m) => m.label),
        datasets: [
          {
            label: "Delivered order fees",
            data: months.map((m) => Number(m.revenue) || 0),
            borderColor: COLORS.blue,
            backgroundColor: "rgba(29, 78, 216, 0.10)",
            fill: true,
            tension: 0.32,
            borderWidth: 2.5,
            pointRadius: 4,
            pointHoverRadius: 6,
          },
          {
            label: "Finalized payroll",
            data: months.map((m) => Number(m.labor) || 0),
            borderColor: COLORS.amber,
            backgroundColor: "transparent",
            tension: 0.32,
            borderWidth: 2,
            pointRadius: 3.5,
            pointHoverRadius: 5,
          },
          {
            label: "Approved compensation",
            data: months.map((m) => Number(m.compensation) || 0),
            borderColor: COLORS.red,
            backgroundColor: "transparent",
            borderDash: [5, 4],
            tension: 0.32,
            borderWidth: 2,
            pointRadius: 3,
            pointHoverRadius: 5,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        interaction: { mode: "index", intersect: false },
        plugins: {
          legend: { position: "top", align: "end", labels: { boxWidth: 10, usePointStyle: true } },
          tooltip: {
            callbacks: { label: (ctx) => `${ctx.dataset.label}: ${fmtMillion(ctx.parsed.y)}` },
          },
        },
        scales: {
          y: {
            beginAtZero: true,
            grid: { color: "#e2e8f0" },
            ticks: { callback: (v) => `${v}M` },
          },
          x: { grid: { display: false } },
        },
      },
    });
  }

  // 2. Delivered Fees by Service (Doughnut Chart)
  const services = readSeries("services");
  const servicesCanvas = document.getElementById("chart-services-pie");
  if (servicesCanvas && services.length > 0) {
    new Chart(servicesCanvas, {
      type: "doughnut",
      data: {
        labels: services.map((s) => s.label),
        datasets: [{
          data: services.map((s) => Number(s.amount) || 0),
          backgroundColor: [COLORS.blue, COLORS.blueLight, COLORS.amber, COLORS.slate],
          borderWidth: 2,
          borderColor: "#ffffff",
        }],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: "62%",
        plugins: {
          legend: { position: "bottom", labels: { boxWidth: 10, usePointStyle: true, padding: 14 } },
          tooltip: {
            callbacks: { label: (ctx) => `${ctx.label}: ${fmtMillion(ctx.parsed)}` },
          },
        },
      },
    });
  }

  // 3. Delivered Fees by Region (Horizontal Bar Chart)
  const regions = readSeries("regions");
  const regionsCanvas = document.getElementById("chart-regions-bar");
  if (regionsCanvas && regions.length > 0) {
    new Chart(regionsCanvas, {
      type: "bar",
      data: {
        labels: regions.map((r) => r.label),
        datasets: [{
          label: "Delivered fees",
          data: regions.map((r) => Number(r.amount) || 0),
          backgroundColor: COLORS.blue,
          borderRadius: 6,
          barThickness: 22,
        }],
      },
      options: {
        indexAxis: "y",
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { display: false },
          tooltip: {
            callbacks: { label: (ctx) => fmtMillion(ctx.parsed.x) },
          },
        },
        scales: {
          x: {
            beginAtZero: true,
            grid: { color: "#e2e8f0" },
            ticks: { callback: (v) => `${v}M` },
          },
          y: { grid: { display: false } },
        },
      },
    });
  }

  // 4. Receivables Aging (Doughnut Chart)
  const aging = readSeries("aging");
  const agingCanvas = document.getElementById("chart-aging-pie");
  if (agingCanvas && aging.length > 0) {
    new Chart(agingCanvas, {
      type: "doughnut",
      data: {
        labels: aging.map((a) => a.label),
        datasets: [{
          data: aging.map((a) => Number(a.amount) || 0),
          backgroundColor: [COLORS.blue, COLORS.amber, COLORS.orange, COLORS.red],
          borderWidth: 2,
          borderColor: "#ffffff",
        }],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: "62%",
        plugins: {
          legend: { position: "bottom", labels: { boxWidth: 10, usePointStyle: true, padding: 14 } },
          tooltip: {
            callbacks: { label: (ctx) => `${ctx.label}: ${fmtMillion(ctx.parsed)}` },
          },
        },
      },
    });
  }

  // 5. Top Finalized Payroll Lines (Horizontal Bar Chart)
  const payroll = readSeries("payroll");
  const payrollCanvas = document.getElementById("chart-payroll-bar");
  if (payrollCanvas && payroll.length > 0) {
    new Chart(payrollCanvas, {
      type: "bar",
      data: {
        labels: payroll.map((p) => p.label),
        datasets: [{
          label: "Net pay",
          data: payroll.map((p) => Number(p.amount) || 0),
          backgroundColor: COLORS.amber,
          borderRadius: 6,
          barThickness: 22,
        }],
      },
      options: {
        indexAxis: "y",
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { display: false },
          tooltip: {
            callbacks: {
              label: (ctx) => {
                const orders = payroll[ctx.dataIndex]?.orders || "0";
                return `${fmtMillion(ctx.parsed.x)} · ${orders} orders`;
              },
            },
          },
        },
        scales: {
          x: {
            beginAtZero: true,
            grid: { color: "#e2e8f0" },
            ticks: { callback: (v) => `${v}M` },
          },
          y: { grid: { display: false } },
        },
      },
    });
  }
})();

