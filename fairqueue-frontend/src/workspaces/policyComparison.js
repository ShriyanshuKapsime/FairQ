import { api } from '../api/client.js';
import { escapeHtml, fmtNum, fmtPct, infoTip, showToast } from '../components/ui.js';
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
        <div>
          <h2 class="card-title">Identical-Workload Policy Comparison ${infoTip('Runs all 5 scheduling policies on the exact same arriving requests and resources.')}</h2>
          <div class="muted" style="font-size:12px;">${escapeHtml(lastComparison?.workload?.description || '')}</div>
        </div>
        <div class="toolbar">
          <select id="pc-workload-select" class="select" style="width:240px;">
            ${workloads
              .map(
                (w) =>
                  `<option value="${escapeHtml(w.workloadId)}" ${w.workloadId === selectedWorkloadId ? 'selected' : ''}>${escapeHtml(w.title)} (${w.requestCount} req)</option>`
              )
              .join('')}
          </select>
          <select id="pc-extra-weight" class="select" style="width:200px;">
            <option value="">+ Extra Weight Profile</option>
            ${profiles.map((p) => `<option value="${escapeHtml(p.profileId)}">${escapeHtml(p.label)}</option>`).join('')}
          </select>
          <button id="pc-run-btn" class="btn btn-primary">Run Comparison</button>
        </div>
      </div>

      <div class="card-body">
        <div class="grid-2">
          <div>
            <div class="chart-caption">
              <strong>Wait Time Comparison:</strong> Lower bars mean faster service. Notice how Static Priority lowers average wait but causes high Max Wait spikes for low-urgency requests.
            </div>
            <div id="pc-wait-chart" class="chart-box"></div>
          </div>
          <div>
            <div class="chart-caption">
              <strong>Fairness &amp; Starvation Risk:</strong> Fewer bypasses and lower Max Debt mean requests are not repeatedly skipped under contention.
            </div>
            <div id="pc-debt-chart" class="chart-box"></div>
          </div>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-header"><h2 class="card-title">Policy Metrics Summary</h2></div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Policy Target</th>
              <th>Weights</th>
              <th>Completed</th>
              <th>Avg Wait ${infoTip('Mean wait seconds across all requests')}</th>
              <th>Max Wait ${infoTip('Longest wait observed; high Max Wait signals starvation')}</th>
              <th>Util ${infoTip('Resource busy time ratio')}</th>
              <th>Bypasses ${infoTip('Total times an eligible request was skipped')}</th>
              <th>Max Debt ${infoTip('Highest postponement count reached by any single request')}</th>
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
                <td class="mono"><strong>${fmtNum(r.maxWaitingSeconds, 2)}s</strong></td>
                <td class="mono">${fmtPct(r.resourceUtilizationRatio, 1)}</td>
                <td class="mono">${r.totalBypasses}</td>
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
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    xAxis: { type: 'category', data: results.map((r) => r.targetName.split('(')[0].trim()), axisLabel: { rotate: 12, fontSize: 10.5 } },
    yAxis: { type: 'value', name: 'Seconds' },
    series: [
      { name: 'Avg Wait (s)', type: 'bar', data: results.map((r) => Number((r.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#1d4ed8' } },
      { name: 'Max Wait (s)', type: 'bar', data: results.map((r) => Number((r.maxWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#9f1239' } }
    ]
  });

  renderChart(root.querySelector('#pc-debt-chart'), {
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    xAxis: { type: 'category', data: results.map((r) => r.targetName.split('(')[0].trim()), axisLabel: { rotate: 12, fontSize: 10.5 } },
    yAxis: { type: 'value' },
    series: [
      { name: 'Total Bypasses', type: 'bar', data: results.map((r) => r.totalBypasses), itemStyle: { color: '#1e3a8a' } },
      { name: 'Max Debt', type: 'bar', data: results.map((r) => r.maxFairnessDebtObserved), itemStyle: { color: '#be123c' } }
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
