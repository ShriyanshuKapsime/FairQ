import { api } from '../api/client.js';
import { store } from '../state/store.js';
import { escapeHtml, fmtNum, fmtTime, showToast } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let selectedExpId = null;

export async function renderExperimentReports(root) {
  const { experiments = [] } = await api.listExperiments();

  let activeReport = store.transientDrillDownReport;
  let isTransient = Boolean(activeReport);

  if (!isTransient) {
    if (experiments.length > 0 && !experiments.some((e) => e.experimentId === selectedExpId)) {
      selectedExpId = experiments[0].experimentId;
    }
    activeReport = experiments.find((e) => e.experimentId === selectedExpId) || null;
  }

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/experiment-reports')}
    <div class="grid-sidebar-main">
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Saved Reports (${experiments.length})</h2>
          ${isTransient ? `<button id="er-clear-transient" class="btn btn-sm btn-secondary">Exit Drill-Down</button>` : ''}
        </div>
        <div class="card-body" style="padding:8px;max-height:70vh;overflow-y:auto;">
          ${
            experiments.length === 0
              ? `<p class="muted" style="padding:10px;">No saved experiment reports. Run and save an experiment in Experiment Lab.</p>`
              : experiments
                  .map(
                    (e) => `
                  <div class="companion-item-btn" style="margin-bottom:6px;display:flex;justify-content:space-between;align-items:center;gap:6px;${!isTransient && e.experimentId === selectedExpId ? 'border-color:var(--accent);background:#f0fdfa;' : ''}">
                    <div class="er-sel" data-id="${escapeHtml(e.experimentId)}" style="cursor:pointer;flex:1;">
                      <strong>${escapeHtml(e.experimentName)}</strong>
                      <div class="muted mono" style="font-size:11px;">${fmtTime(e.executedAt)} &bull; ${escapeHtml(e.config?.domainName || '')}</div>
                    </div>
                    <button class="btn btn-sm btn-danger er-del" data-id="${escapeHtml(e.experimentId)}">&times;</button>
                  </div>`
                  )
                  .join('')
          }
        </div>
      </div>

      <div>
        ${
          !activeReport
            ? `<div class="card"><div class="card-body muted">Select an experiment report to inspect metrics and export CSV/PDF.</div></div>`
            : `
          <div class="card">
            <div class="card-header">
              <div>
                <h2 class="card-title">${escapeHtml(activeReport.experimentName)} ${isTransient ? '<span class="badge badge-info">Transient Drill-Down</span>' : ''}</h2>
                <div class="muted" style="font-size:12px;">${escapeHtml(activeReport.workloadSummary)}</div>
              </div>
              <div class="toolbar">
                <button id="er-csv-btn" class="btn btn-secondary btn-sm">Download CSV</button>
                <button id="er-pdf-btn" class="btn btn-primary btn-sm">Download PDF</button>
              </div>
            </div>
            <div class="card-body">
              <div id="er-chart" class="chart-box"></div>
              <div class="table-wrap" style="margin-top:12px;">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Policy</th>
                      <th>Avg Wait</th>
                      <th>Median Wait</th>
                      <th>P95 Wait</th>
                      <th>Max Wait</th>
                      <th>Jain's Index</th>
                      <th>Starvation</th>
                      <th>Bypasses</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${(activeReport.policyResults || [])
                      .map(
                        (p) => `
                      <tr>
                        <td><strong>${escapeHtml(p.policyName)}</strong></td>
                        <td class="mono">${fmtNum(p.averageWaitingSeconds, 2)}s</td>
                        <td class="mono">${fmtNum(p.medianWaitingSeconds, 2)}s</td>
                        <td class="mono">${fmtNum(p.p95WaitingSeconds, 2)}s</td>
                        <td class="mono">${fmtNum(p.maxWaitingSeconds, 2)}s</td>
                        <td class="mono">${fmtNum(p.jainsFairnessIndex, 4)}</td>
                        <td class="mono">${p.starvationCount}</td>
                        <td class="mono">${p.totalBypasses}</td>
                      </tr>`
                      )
                      .join('')}
                  </tbody>
                </table>
              </div>

              ${(activeReport.observations || []).length > 0 ? `
                <h3 style="font-size:13px;margin:14px 0 6px;">Analytical Observations</h3>
                <ul style="margin:0;padding-left:18px;font-size:12.5px;">
                  ${activeReport.observations.map((o) => `<li>${escapeHtml(o)}</li>`).join('')}
                </ul>` : ''}
            </div>
          </div>`
        }
      </div>
    </div>
  `;

  if (activeReport) {
    const prs = activeReport.policyResults || [];
    renderChart(root.querySelector('#er-chart'), {
      tooltip: { trigger: 'axis' },
      legend: { bottom: 0 },
      xAxis: { type: 'category', data: prs.map((p) => p.policyName) },
      yAxis: { type: 'value', name: 'Seconds' },
      series: [
        { name: 'Avg Wait', type: 'bar', data: prs.map((p) => Number((p.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#0f766e' } },
        { name: 'P95 Wait', type: 'bar', data: prs.map((p) => Number((p.p95WaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#0284c7' } },
        { name: 'Max Wait', type: 'bar', data: prs.map((p) => Number((p.maxWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#d97706' } }
      ]
    });
  }

  root.querySelector('#er-clear-transient')?.addEventListener('click', () => {
    store.transientDrillDownReport = null;
    store.transientDrillDownJobRef = null;
    renderExperimentReports(root);
  });

  root.querySelectorAll('.er-sel').forEach((el) =>
    el.addEventListener('click', () => {
      store.transientDrillDownReport = null;
      store.transientDrillDownJobRef = null;
      selectedExpId = el.dataset.id;
      renderExperimentReports(root);
    })
  );

  root.querySelectorAll('.er-del').forEach((el) =>
    el.addEventListener('click', async () => {
      try {
        await api.deleteExperiment(el.dataset.id);
        showToast('Report deleted');
        renderExperimentReports(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );

  root.querySelector('#er-csv-btn')?.addEventListener('click', () => {
    if (isTransient && store.transientDrillDownJobRef) {
      const { jobId, combinationIndex } = store.transientDrillDownJobRef;
      api.exportTransientExperimentCsv(jobId, combinationIndex).catch((e) => showToast(e.message, true));
    } else if (activeReport) {
      api.exportExperimentCsv(activeReport.experimentId).catch((e) => showToast(e.message, true));
    }
  });

  root.querySelector('#er-pdf-btn')?.addEventListener('click', () => {
    if (isTransient && store.transientDrillDownJobRef) {
      const { jobId, combinationIndex } = store.transientDrillDownJobRef;
      api.exportTransientExperimentPdf(jobId, combinationIndex).catch((e) => showToast(e.message, true));
    } else if (activeReport) {
      api.exportExperimentPdf(activeReport.experimentId).catch((e) => showToast(e.message, true));
    }
  });
}
