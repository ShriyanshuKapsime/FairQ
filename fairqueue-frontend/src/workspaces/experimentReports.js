import { api } from '../api/client.js';
import { store } from '../state/store.js';
import { escapeHtml, fmtNum, fmtTime, infoTip, showToast } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let selectedExpId = null;

export async function renderExperimentReports(root) {
  const { experiments = [] } = await api.listExperiments();

  let activeReport = store.transientDrillDownReport;
  const isTransient = Boolean(activeReport);

  if (!isTransient) {
    if (experiments.length > 0 && !experiments.some((e) => e.experimentId === selectedExpId)) {
      selectedExpId = experiments[0].experimentId;
    }
    activeReport = experiments.find((e) => e.experimentId === selectedExpId) || null;
  }

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/experiment-reports')}

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Experiment Reports (${experiments.length})</h2>
        <div class="toolbar">
          ${
            experiments.length > 0 && !isTransient
              ? `<select id="er-select" class="select" style="width:260px;">
                  ${experiments
                    .map(
                      (e) =>
                        `<option value="${escapeHtml(e.experimentId)}" ${e.experimentId === selectedExpId ? 'selected' : ''}>${escapeHtml(e.experimentName)} (${fmtTime(e.executedAt)})</option>`
                    )
                    .join('')}
                </select>
                <button id="er-del-btn" class="btn btn-danger btn-sm">Delete</button>`
              : ''
          }
          ${isTransient ? `<button id="er-clear-transient" class="btn btn-secondary btn-sm">Exit Drill-Down</button>` : ''}
        </div>
      </div>

      ${
        !activeReport
          ? `<div class="card-body muted">No saved reports yet. Run and save an experiment in <a href="#/experiment-lab" style="color:var(--accent);font-weight:600;">Experiment Lab</a>.</div>`
          : `
        <div class="card-body">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;margin-bottom:12px;">
            <div>
              <strong style="font-size:15px;">${escapeHtml(activeReport.experimentName)}</strong>
              ${isTransient ? '<span class="badge badge-maroon">Transient Drill-Down</span>' : ''}
              <div class="muted" style="font-size:12px;">${escapeHtml(activeReport.workloadSummary)}</div>
            </div>
            <div class="toolbar">
              <button id="er-csv-btn" class="btn btn-secondary btn-sm">Download CSV</button>
              <button id="er-pdf-btn" class="btn btn-primary btn-sm">Download PDF</button>
            </div>
          </div>

          <div class="chart-caption">
            <strong>Latency Distribution by Policy:</strong> Compares Avg, P95, and worst-case Max Wait times across policies.
          </div>
          <div id="er-chart" class="chart-box"></div>

          <div class="chart-caption" style="margin-top:14px;">
            <strong>What this table signifies:</strong> Saved benchmark breakdown across scheduling policies. Higher <strong>Jain's Index</strong> (closer to 1.0) and lower <strong>Starvation</strong> indicate fairer scheduling without sacrificing throughput.
          </div>
          <div class="table-wrap" style="margin-top:8px;">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Policy</th>
                  <th>Urgent Wait ${infoTip('Mean wait time for urgent requests (U >= 0.75).')}</th>
                  <th>Avg Wait</th>
                  <th>P95 Wait ${infoTip('95th percentile wait duration')}</th>
                  <th>Max Wait</th>
                  <th>Jain's Index ${infoTip('Wait-time fairness (1.0 = perfectly fair)')}</th>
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
                    <td class="mono"><strong>${fmtNum(p.urgentResponseTimeSeconds, 2)}s</strong></td>
                    <td class="mono">${fmtNum(p.averageWaitingSeconds, 2)}s</td>
                    <td class="mono">${fmtNum(p.p95WaitingSeconds, 2)}s</td>
                    <td class="mono">${fmtNum(p.maxWaitingSeconds, 2)}s</td>
                    <td class="mono"><strong>${fmtNum(p.jainsFairnessIndex, 4)}</strong></td>
                    <td class="mono">${p.starvationCount}</td>
                    <td class="mono">${p.totalBypasses}</td>
                  </tr>`
                  )
                  .join('')}
              </tbody>
            </table>
          </div>

          ${(activeReport.observations || []).length > 0 ? `
            <h3 style="font-size:13px;margin:14px 0 6px;color:var(--bg-sidebar);">Key Observations</h3>
            <ul style="margin:0;padding-left:18px;font-size:12.5px;">
              ${activeReport.observations.map((o) => `<li>${escapeHtml(o)}</li>`).join('')}
            </ul>` : ''}
        </div>`
      }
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
        { name: 'Urgent Wait', type: 'bar', data: prs.map((p) => Number((p.urgentResponseTimeSeconds || 0).toFixed(2))), itemStyle: { color: '#1d4ed8' } },
        { name: 'Avg Wait', type: 'bar', data: prs.map((p) => Number((p.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#475569' } },
        { name: 'Max Wait', type: 'bar', data: prs.map((p) => Number((p.maxWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#9f1239' } }
      ]
    });
  }

  root.querySelector('#er-select')?.addEventListener('change', (e) => {
    selectedExpId = e.target.value;
    renderExperimentReports(root);
  });

  root.querySelector('#er-del-btn')?.addEventListener('click', async () => {
    if (!selectedExpId) return;
    try {
      await api.deleteExperiment(selectedExpId);
      selectedExpId = null;
      showToast('Report deleted');
      renderExperimentReports(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#er-clear-transient')?.addEventListener('click', () => {
    store.transientDrillDownReport = null;
    store.transientDrillDownJobRef = null;
    renderExperimentReports(root);
  });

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
