import { api } from '../api/client.js';
import { escapeHtml, fmtNum, fmtPct, showToast } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let selectedWorkloadId = 'contention-stress';
let lastComparison = null;

export async function renderPolicyComparison(root) {
  const [{ workloads = [] }, { profiles = [] }] = await Promise.all([
    api.listWorkloads(),
    api.listWeightProfiles()
  ]);

  if (!lastComparison) {
    lastComparison = await api.comparePolicies({
      workloadId: selectedWorkloadId,
      policyIds: ['FCFS', 'STATIC_PRIORITY', 'AGING_ONLY', 'AGING_DEBT', 'FAIRQUEUE_AFAS'],
      includeActiveAfas: true
    });
  }

  const results = lastComparison?.results || [];

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/policy-comparison')}
    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Identical-Workload Policy Comparison (Java Simulation)</h2>
        <div class="toolbar">
          <select id="pc-workload-select" class="select" style="width:260px;">
            ${workloads
              .map(
                (w) =>
                  `<option value="${escapeHtml(w.workloadId)}" ${w.workloadId === selectedWorkloadId ? 'selected' : ''}>${escapeHtml(w.title)} (${w.requestCount} req / ${w.resourceCount} res)</option>`
              )
              .join('')}
          </select>
          <select id="pc-extra-weight" class="select" style="width:210px;">
            <option value="">+ Optional Extra Weight Profile</option>
            ${profiles.map((p) => `<option value="${escapeHtml(p.profileId)}">${escapeHtml(p.label)}</option>`).join('')}
          </select>
          <button id="pc-run-btn" class="btn btn-primary">Run Comparison</button>
        </div>
      </div>
      <div class="card-body">
        <p class="muted" style="margin-top:0;">${escapeHtml(lastComparison?.workload?.description || '')}</p>
        <div class="grid-2">
          <div id="pc-wait-chart" class="chart-box"></div>
          <div id="pc-debt-chart" class="chart-box"></div>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-header"><h2 class="card-title">Policy Metrics Table</h2></div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Policy Target</th>
              <th>Weights</th>
              <th>Completed</th>
              <th>Avg Wait</th>
              <th>Max Wait</th>
              <th>Util</th>
              <th>Bypasses</th>
              <th>Total Debt</th>
              <th>Max Debt</th>
            </tr>
          </thead>
          <tbody>
            ${results
              .map(
                (r) => `
              <tr>
                <td><strong>${escapeHtml(r.targetName)}</strong></td>
                <td class="mono" style="font-size:11.5px;">${escapeHtml(r.weightSummary)}</td>
                <td class="mono">${r.requestsCompleted} / ${r.totalRequests}</td>
                <td class="mono">${fmtNum(r.averageWaitingSeconds, 2)}s</td>
                <td class="mono">${fmtNum(r.maxWaitingSeconds, 2)}s</td>
                <td class="mono">${fmtPct(r.resourceUtilizationRatio, 1)}</td>
                <td class="mono">${r.totalBypasses}</td>
                <td class="mono">${r.totalDebtAccrued}</td>
                <td class="mono">${r.maxFairnessDebtObserved}</td>
              </tr>`
              )
              .join('')}
          </tbody>
        </table>
      </div>
    </div>
  `;

  renderChart(root.querySelector('#pc-wait-chart'), {
    title: { text: 'Waiting Time (seconds)', left: 'center', textStyle: { fontSize: 13 } },
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    xAxis: { type: 'category', data: results.map((r) => r.targetName), axisLabel: { rotate: 14, fontSize: 10 } },
    yAxis: { type: 'value' },
    series: [
      { name: 'Avg Wait (s)', type: 'bar', data: results.map((r) => Number((r.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#0f766e' } },
      { name: 'Max Wait (s)', type: 'bar', data: results.map((r) => Number((r.maxWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#0284c7' } }
    ]
  });

  renderChart(root.querySelector('#pc-debt-chart'), {
    title: { text: 'Bypasses & Max Fairness Debt', left: 'center', textStyle: { fontSize: 13 } },
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    xAxis: { type: 'category', data: results.map((r) => r.targetName), axisLabel: { rotate: 14, fontSize: 10 } },
    yAxis: { type: 'value' },
    series: [
      { name: 'Total Bypasses', type: 'bar', data: results.map((r) => r.totalBypasses), itemStyle: { color: '#d97706' } },
      { name: 'Max Debt', type: 'bar', data: results.map((r) => r.maxFairnessDebtObserved), itemStyle: { color: '#dc2626' } }
    ]
  });

  root.querySelector('#pc-run-btn')?.addEventListener('click', async () => {
    selectedWorkloadId = root.querySelector('#pc-workload-select').value;
    const extraId = root.querySelector('#pc-extra-weight').value;
    try {
      lastComparison = await api.comparePolicies({
        workloadId: selectedWorkloadId,
        policyIds: ['FCFS', 'STATIC_PRIORITY', 'AGING_ONLY', 'AGING_DEBT', 'FAIRQUEUE_AFAS'],
        includeActiveAfas: true,
        extraWeightProfileId: extraId || null
      });
      showToast('Comparison completed');
      renderPolicyComparison(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });
}
