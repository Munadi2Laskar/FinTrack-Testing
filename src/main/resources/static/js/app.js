(function () {
    'use strict';

    var root = document.documentElement;
    var data = window.FINTRACK || {};

    // ---------- Modal ----------
    var modal = document.getElementById('tx-modal');
    function openModal() { modal.classList.add('open'); }
    function closeModal() { modal.classList.remove('open'); }
    document.getElementById('open-form-button').addEventListener('click', openModal);
    document.getElementById('close-form-button').addEventListener('click', closeModal);
    modal.addEventListener('click', function (e) { if (e.target === modal) closeModal(); });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape') closeModal(); });

    // ---------- Search (filters the visible table rows) ----------
    var search = document.getElementById('search-input');
    search.addEventListener('input', function () {
        var q = search.value.trim().toLowerCase();
        document.querySelectorAll('#transactions-table tbody tr').forEach(function (row) {
            row.style.display = row.textContent.toLowerCase().indexOf(q) === -1 ? 'none' : '';
        });
    });

    // ---------- Theme ----------
    var charts = [];
    function cssVar(name) { return getComputedStyle(root).getPropertyValue(name).trim(); }

    function applyChartTheme() {
        if (typeof Chart === 'undefined') return;
        Chart.defaults.color = cssVar('--muted');
        charts.forEach(function (c) {
            if (c.options.scales) {
                Object.values(c.options.scales).forEach(function (s) { s.grid.color = cssVar('--grid'); });
            }
            if (c.config.type === 'doughnut') {
                c.data.datasets[0].borderColor = cssVar('--panel');
            }
            c.update();
        });
    }

    function setTheme(theme) {
        root.dataset.theme = theme;
        try { localStorage.setItem('fintrack-theme', theme); } catch (e) {}
        applyChartTheme();
    }
    document.getElementById('theme-light').addEventListener('click', function () { setTheme('light'); });
    document.getElementById('theme-dark').addEventListener('click', function () { setTheme('dark'); });

    // ---------- Charts ----------
    if (typeof Chart === 'undefined') return; // CDN unreachable: the rest of the page still works

    Chart.defaults.font.family = 'Inter, system-ui, sans-serif';
    Chart.defaults.color = cssVar('--muted');

    var lineCanvas = document.getElementById('line-chart');
    if (lineCanvas) {
        charts.push(new Chart(lineCanvas, {
            type: 'line',
            data: {
                labels: data.labels,
                datasets: [
                    { label: 'Income', data: data.income, borderColor: '#2f80ff', backgroundColor: '#2f80ff',
                      tension: 0.4, borderWidth: 3, pointRadius: 0, pointHoverRadius: 5 },
                    { label: 'Expenses', data: data.expenses, borderColor: '#ff6b3d', backgroundColor: '#ff6b3d',
                      tension: 0.4, borderWidth: 3, pointRadius: 0, pointHoverRadius: 5 }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                interaction: { mode: 'index', intersect: false },
                plugins: {
                    legend: { display: false },
                    tooltip: { callbacks: { label: function (ctx) {
                        return ctx.dataset.label + ': $' + Number(ctx.parsed.y).toLocaleString(undefined, { minimumFractionDigits: 2 });
                    } } }
                },
                scales: {
                    x: { grid: { display: false }, border: { display: false } },
                    y: { beginAtZero: true, border: { display: false },
                         grid: { color: cssVar('--grid'), borderDash: [4, 4] } }
                }
            }
        }));
    }

    var donutCanvas = document.getElementById('donut-chart');
    if (donutCanvas) {
        var palette = ['#2f80ff', '#ffb800', '#ff6b3d', '#22b573', '#9b6bff', '#ff5fa2', '#00b8d9', '#8d99ae', '#c0a060'];
        var colors = data.categoryLabels.map(function (_, i) { return palette[i % palette.length]; });

        charts.push(new Chart(donutCanvas, {
            type: 'doughnut',
            data: {
                labels: data.categoryLabels,
                datasets: [{ data: data.categoryValues, backgroundColor: colors,
                             borderColor: cssVar('--panel'), borderWidth: 4, borderRadius: 8 }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '62%',
                plugins: {
                    legend: { display: false },
                    tooltip: { callbacks: { label: function (ctx) {
                        return ctx.label + ': $' + Number(ctx.parsed).toLocaleString(undefined, { minimumFractionDigits: 2 });
                    } } }
                }
            }
        }));

        var legend = document.getElementById('donut-legend');
        data.categoryLabels.forEach(function (label, i) {
            var item = document.createElement('span');
            var dot = document.createElement('i');
            dot.className = 'dot';
            dot.style.background = colors[i];
            item.appendChild(dot);
            item.appendChild(document.createTextNode(label));
            legend.appendChild(item);
        });
    }
})();
