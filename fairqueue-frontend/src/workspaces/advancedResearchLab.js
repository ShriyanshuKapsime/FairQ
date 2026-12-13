import { api } from '../api/client.js';
import { store } from '../state/store.js';
import { escapeHtml, fmtNum, infoTip, showToast } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let activeJobId = null;
let activeJobState = null;
let activeSweepReport = null;
let heatmapData = null;
let selectedMetric = 'AVG_WAIT';
let pollTimer = null;

export async function renderAdvancedResearchLab(root) {
  const [{ domains = [] }, { profiles = [] }, { sweeps = [] }] = await Promise.all([
    api.listDomains(),
    api.listWeightProfiles(),
    api.listSweeps()
  ]);

  const report = activeSweepReport || activeJobState?.sweepResult || null;

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/advanced-research-lab')}

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Multi-Dimensional Parameter Sweep ${infoTip('Systematically varies weights, arrival loads, capacities, or durations to map sensitivity and Pareto trade-offs.')}</h2>
        <div class="toolbar">
          <button id="arl-validate-btn" class="btn btn-secondary btn-sm">Preview Combinations</button>
          ${
            activeJobState && (activeJobState.status === 'RUNNING' || activeJobState.status === 'SUBMITTED')
              ? `<button id="arl-cancel-btn" class="btn btn-danger btn-sm">Cancel Sweep</button>`
              : `<button id="arl-run-btn" class="btn btn-primary">Run Async Sweep</button>`
          }
        </div>
      </div>
      <div class="card-body">
        <div class="form-row">
          <div class="field">
            <label>Sweep Name</label>
            <input id="arl-name" class="input" value="FairQueue Sensitivity Sweep" />
          </div>
          <div class="field">
            <label>Domain</label>
            <select id="arl-domain" class="select">
              ${domains.map((d) => `<option value="${escapeHtml(d.domainId)}">${escapeHtml(d.domainName.split('/')[0].trim())}</option>`).join('')}
            </select>
          </div>
          <div class="field">
            <label>Sweep Type ${infoTip('Select which parameter(s) to vary across combinations.')}</label>
            <select id="arl-type" class="select">
              <option value="WEIGHT_SINGLE_VARIABLE">WEIGHT_SINGLE_VARIABLE</option>
              <option value="WEIGHT_GRID">WEIGHT_GRID</option>
              <option value="ARRIVAL_LOAD">ARRIVAL_LOAD</option>
              <option value="RESOURCE_CAPACITY">RESOURCE_CAPACITY</option>
              <option value="SERVICE_DURATION">SERVICE_DURATION</option>
              <option value="COMBINED">COMBINED</option>
            </select>
          </div>
          <div class="field">
            <label>Base Weight Profile</label>
            <select id="arl-weight" class="select">
              ${profiles.map((p) => `<option value="${escapeHtml(p.profileId)}">${escapeHtml(p.label)}</option>`).join('')}
            </select>
          </div>
        </div>

        <div class="form-row">
          <div class="field">
            <label>Single Weight Values</label>
            <input id="arl-wvals" class="input mono" value="0.2, 0.4, 0.6, 0.8" />
          </div>
          <div class="field">
            <label>Arrival Load Multipliers</label>
            <input id="arl-loads" class="input mono" value="0.8, 1.0, 1.5, 2.0" />
          </div>
          <div class="field">
            <label>Resource Capacities</label>
            <input id="arl-caps" class="input mono" value="1, 2, 3" />
          </div>
          <div class="field">
            <label>Duration Multipliers</label>
            <input id="arl-durs" class="input mono" value="0.8, 1.0, 1.5" />
          </div>
        </div>

        <div id="arl-validation-box" class="muted" style="font-size:12.5px;"></div>

        ${
          activeJobState
            ? `<div style="margin-top:12px;">
                <div style="display:flex;justify-content:space-between;font-size:12px;margin-bottom:4px;">
                  <span><strong>Job ${escapeHtml(activeJobState.jobId)}</strong> (${escapeHtml(activeJobState.status)})</span>
                  <span class="mono">${Math.round((activeJobState.fractionComplete || 0) * 100)}%</span>
                </div>
                <div class="progress-track"><div class="progress-fill" style="width:${Math.round((activeJobState.fractionComplete || 0) * 100)}%;"></div></div>
                <div class="muted" style="font-size:12px;margin-top:4px;">${escapeHtml(activeJobState.statusMessage || '')}</div>
              </div>`
            : ''
        }
      </div>
    </div>

    ${
      report
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">${escapeHtml(report.sweepName)} (${(report.combinationResults || []).length} combinations)</h2>
          <div class="toolbar">
            <select id="arl-metric-select" class="select" style="width:180px;">
              ${['AVG_WAIT', 'P95_WAIT', 'MAX_WAIT', 'JAINS_INDEX', 'STARVATION', 'THROUGHPUT', 'UTILIZATION']
                .map((m) => `<option value="${m}" ${m === selectedMetric ? 'selected' : ''}>${m}</option>`)
                .join('')}
            </select>
            ${activeJobId && !activeSweepReport ? `<button id="arl-save-btn" class="btn btn-primary btn-sm">Save Sweep</button>` : ''}
            <button id="arl-csv-btn" class="btn btn-secondary btn-sm">Export CSV</button>
            <button id="arl-pdf-btn" class="btn btn-secondary btn-sm">Export PDF</button>
          </div>
        </div>
        <div class="card-body">
          <div class="grid-2">
            <div>
              <div class="chart-caption">
                <strong>2D Sensitivity Heatmap:</strong> Shows how the selected metric shifts across parameter combinations and policies.
              </div>
              <div id="arl-heatmap-chart" class="chart-box-tall"></div>
            </div>
            <div>
              <div class="chart-caption">
                <strong>Pareto Frontier ${infoTip('Points in Royal Blue are non-dominated: no other config beats them on both Wait and Fairness simultaneously.')}:</strong> Top-left is ideal (low Avg Wait, high Jain's Fairness Index).
              </div>
              <div id="arl-pareto-chart" class="chart-box-tall"></div>
            </div>
          </div>

          <h3 style="font-size:13px;margin:14px 0 8px;color:var(--bg-sidebar);">Pareto Frontier Candidates</h3>
          <div class="chart-caption">
            <strong>What this table signifies:</strong> Each row is a tested <code>(Parameter Combo, Policy)</code> pair. <strong>PARETO EFFICIENT</strong> configurations represent optimal trade-offs where you cannot improve Avg Wait without sacrificing Fairness (or vice versa).
          </div>
          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Combo</th>
                  <th>Policy</th>
                  <th>Avg Wait</th>
                  <th>Jain's Index</th>
                  <th>Starvation</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                ${(report.paretoCandidates || [])
                  .slice(0, 30)
                  .map(
                    (c) => `
                  <tr class="${c.paretoEfficient ? 'selected-row' : ''}">
                    <td class="mono">${escapeHtml(c.combinationLabel)}</td>
                    <td>${escapeHtml(c.policyName)}</td>
                    <td class="mono">${fmtNum(c.averageWaitingSeconds, 2)}s</td>
                    <td class="mono">${fmtNum(c.jainsFairnessIndex, 4)}</td>
                    <td class="mono">${c.starvationCount}</td>
                    <td>${c.paretoEfficient ? '<span class="badge badge-info">PARETO EFFICIENT</span>' : '<span class="muted">Dominated</span>'}</td>
                    <td><button class="btn btn-sm btn-secondary arl-drill" data-idx="${c.combinationIndex}">Open in Reports</button></td>
                  </tr>`
                  )
                  .join('')}
              </tbody>
            </table>
          </div>
        </div>
      </div>`
        : ''
    }

    <div class="card">
      <div class="card-header"><h2 class="card-title">Saved Sweeps (${sweeps.length})</h2></div>
      <div class="card-body">
        <div class="toolbar">
          ${
            sweeps.length === 0
              ? `<span class="muted">No saved sweeps yet.</span>`
              : sweeps
                  .map(
                    (s) => `
                  <button class="btn btn-sm btn-secondary arl-load-sweep" data-id="${escapeHtml(s.sweepId)}">${escapeHtml(s.sweepName)}</button>
                  <button class="btn btn-sm btn-danger arl-del-sweep" data-id="${escapeHtml(s.sweepId)}">&times;</button>`
                  )
                  .join('')
          }
        </div>
      </div>
    </div>
  `;

  if (report) {
    if (heatmapData) {
      const hmPoints = [];
      (heatmapData.values || []).forEach((row, yi) => {
        row.forEach((val, xi) => {
          if (val !== null && val !== undefined) {
            hmPoints.push([xi, yi, Number(val.toFixed(3))]);
          }
        });
      });
      renderChart(root.querySelector('#arl-heatmap-chart'), {
        tooltip: { position: 'top' },
        grid: { height: '62%', top: '12%' },
        xAxis: { type: 'category', data: heatmapData.xLabels || [], axisLabel: { rotate: 18, fontSize: 10 } },
        yAxis: { type: 'category', data: heatmapData.yLabels || [], axisLabel: { fontSize: 10 } },
        visualMap: {
          min: heatmapData.minVal ?? 0,
          max: heatmapData.maxVal ?? 1,
          calculable: true,
          orient: 'horizontal',
          left: 'center',
          bottom: 0,
          inRange: { color: ['#eff6ff', '#1d4ed8', '#9f1239'] }
        },
        series: [{ type: 'heatmap', data: hmPoints, label: { show: hmPoints.length <= 36 } }]
      });
    }

    const pareto = report.paretoCandidates || [];
    renderChart(root.querySelector('#arl-pareto-chart'), {
      tooltip: {
        trigger: 'item',
        formatter: (p) => `${p.data[2]}<br/>Wait: ${p.data[0].toFixed(2)}s<br/>Jain's: ${p.data[1].toFixed(4)}`
      },
      xAxis: { type: 'value', name: 'Avg Wait (s)' },
      yAxis: { type: 'value', name: "Jain's Index" },
      series: [
        {
          name: 'Pareto Efficient',
          type: 'scatter',
          symbolSize: 12,
          itemStyle: { color: '#1d4ed8' },
          data: pareto.filter((c) => c.paretoEfficient).map((c) => [c.averageWaitingSeconds || 0, c.jainsFairnessIndex || 0, `${c.policyName} (${c.combinationLabel})`])
        },
        {
          name: 'Dominated',
          type: 'scatter',
          symbolSize: 8,
          itemStyle: { color: '#9f1239', opacity: 0.45 },
          data: pareto.filter((c) => !c.paretoEfficient).map((c) => [c.averageWaitingSeconds || 0, c.jainsFairnessIndex || 0, `${c.policyName} (${c.combinationLabel})`])
        }
      ]
    });
  }

  const readSweepPayload = () => ({
    sweepName: root.querySelector('#arl-name').value.trim(),
    domainId: root.querySelector('#arl-domain').value,
    scenarioSource: 'CONTENTION_STRESS',
    sweepType: root.querySelector('#arl-type').value,
    primaryWeightCriterion: 'URGENCY',
    singleWeightValues: root.querySelector('#arl-wvals').value.split(',').map((s) => Number(s.trim())).filter((n) => !Number.isNaN(n)),
    weightGridStep: 0.2,
    arrivalLoadMultipliers: root.querySelector('#arl-loads').value.split(',').map((s) => Number(s.trim())).filter((n) => !Number.isNaN(n)),
    resourceCapacities: root.querySelector('#arl-caps').value.split(',').map((s) => Number(s.trim())).filter((n) => !Number.isNaN(n)),
    durationMultipliers: root.querySelector('#arl-durs').value.split(',').map((s) => Number(s.trim())).filter((n) => !Number.isNaN(n)),
    offlineResourceCount: 0,
    policyIds: ['FCFS', 'STATIC_PRIORITY', 'FAIRQUEUE_AFAS'],
    resourceSelectionPolicyId: 'CAPABILITY_SPECIFICITY',
    baseWeightProfileId: root.querySelector('#arl-weight').value,
    agingSaturationSeconds: 300,
    maxDebt: 5,
    mode: 'DETERMINISTIC',
    repetitions: 1,
    randomSeed: 42,
    urgentThreshold: 0.75,
    starvationThresholdSeconds: 300,
    arrivalVariationRatio: 0.0,
    durationVariationRatio: 0.0,
    maxCombinations: 120,
    includeThroughputInPareto: false
  });

  root.querySelector('#arl-validate-btn')?.addEventListener('click', async () => {
    try {
      const res = await api.validateSweep(readSweepPayload());
      const box = root.querySelector('#arl-validation-box');
      box.innerHTML = res.valid
        ? `<span style="color:#166534;font-weight:600;">Valid:</span> ${res.combinations.length} combinations (${res.totalPolicyExecutions} policy executions).`
        : `<span style="color:var(--maroon);font-weight:600;">Invalid:</span> ${escapeHtml(res.errors.join(' | '))}`;
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#arl-run-btn')?.addEventListener('click', async () => {
    try {
      activeSweepReport = null;
      heatmapData = null;
      const sub = await api.submitSweepJob(readSweepPayload());
      activeJobId = sub.jobId;
      activeJobState = sub;
      startSweepPolling(root);
      renderAdvancedResearchLab(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#arl-cancel-btn')?.addEventListener('click', () => {
    if (activeJobId) api.cancelJob(activeJobId);
  });

  root.querySelector('#arl-metric-select')?.addEventListener('change', async (e) => {
    selectedMetric = e.target.value;
    await refreshHeatmap(report);
    renderAdvancedResearchLab(root);
  });

  root.querySelector('#arl-save-btn')?.addEventListener('click', async () => {
    try {
      const saved = await api.saveSweepFromJob(activeJobId);
      activeSweepReport = saved;
      showToast('Research sweep saved');
      renderAdvancedResearchLab(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#arl-csv-btn')?.addEventListener('click', () => {
    if (activeSweepReport) api.exportSweepCsv(activeSweepReport.sweepId).catch((e) => showToast(e.message, true));
    else if (activeJobId) api.exportTransientSweepCsv(activeJobId).catch((e) => showToast(e.message, true));
  });

  root.querySelector('#arl-pdf-btn')?.addEventListener('click', () => {
    if (activeSweepReport) api.exportSweepPdf(activeSweepReport.sweepId).catch((e) => showToast(e.message, true));
    else if (activeJobId) api.exportTransientSweepPdf(activeJobId).catch((e) => showToast(e.message, true));
  });

  root.querySelectorAll('.arl-drill').forEach((btn) =>
    btn.addEventListener('click', () => {
      const idx = Number(btn.dataset.idx);
      const combo = (report.combinationResults || []).find((c) => c.combination.combinationIndex === idx);
      if (combo) {
        store.transientDrillDownReport = combo.experimentReport;
        store.transientDrillDownJobRef = activeJobId ? { jobId: activeJobId, combinationIndex: idx } : null;
        window.location.hash = '#/experiment-reports';
      }
    })
  );

  root.querySelectorAll('.arl-load-sweep').forEach((btn) =>
    btn.addEventListener('click', async () => {
      activeSweepReport = await api.getSweep(btn.dataset.id);
      activeJobId = null;
      activeJobState = null;
      await refreshHeatmap(activeSweepReport);
      renderAdvancedResearchLab(root);
    })
  );

  root.querySelectorAll('.arl-del-sweep').forEach((btn) =>
    btn.addEventListener('click', async () => {
      await api.deleteSweep(btn.dataset.id);
      if (activeSweepReport?.sweepId === btn.dataset.id) activeSweepReport = null;
      showToast('Sweep deleted');
      renderAdvancedResearchLab(root);
    })
  );
}

async function refreshHeatmap(report) {
  if (!report) return;
  try {
    heatmapData = await api.buildSweepHeatmap({
      sweepId: activeSweepReport ? report.sweepId : null,
      jobId: activeSweepReport ? null : activeJobId,
      policyId: report.config?.policyIds?.[0] || 'FAIRQUEUE_AFAS',
      metric: selectedMetric
    });
  } catch {
    heatmapData = null;
  }
}

function startSweepPolling(root) {
  if (pollTimer) clearInterval(pollTimer);
  pollTimer = setInterval(async () => {
    if (!activeJobId) {
      clearInterval(pollTimer);
      return;
    }
    try {
      const state = await api.getJobStatus(activeJobId);
      activeJobState = state;
      if (['COMPLETED', 'CANCELLED', 'FAILED'].includes(state.status)) {
        clearInterval(pollTimer);
        pollTimer = null;
        if (state.sweepResult) await refreshHeatmap(state.sweepResult);
        showToast(`Sweep ${state.status.toLowerCase()}`, state.status === 'FAILED');
      }
      if (window.location.hash === '#/advanced-research-lab') {
        renderAdvancedResearchLab(root);
      }
    } catch {
      clearInterval(pollTimer);
    }
  }, 450);
}
