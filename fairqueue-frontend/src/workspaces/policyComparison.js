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
              <strong>Urgent vs. Overall Wait Time:</strong> Lower <strong>Urgent Wait</strong> (Royal Blue) means emergencies get served fast. Notice how <strong>FCFS</strong> makes urgent requests wait much longer, while <strong>FairQueue AFAS</strong> keeps Urgent Wait fast without starving routine requests.
            </div>
            <div id="pc-wait-chart" class="chart-box"></div>
          </div>
          <div>
            <div class="chart-caption">
              <strong>Utilization &amp; Jain's Fairness:</strong> Higher <strong>Util %</strong> means resources stay productive instead of sitting idle.
            </div>
            <div id="pc-debt-chart" class="chart-box"></div>
          </div>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Policy Metrics Summary ${infoTip('Compares speed, utilization, and bypass fairness across all policies on the exact same arriving requests.')}</h2>
      </div>
      <div class="card-body" style="padding-bottom:10px;">
        <div class="quickstart-banner" style="margin-bottom:12px;">
          <div>
            <strong style="color:var(--bg-sidebar);">Why FairQueue AFAS is Better Than FCFS &amp; Static Priority (Even When Avg Wait Looks Close):</strong>
            <div style="font-size:12.5px;color:var(--text-secondary);margin-top:5px;">
              &bull; <strong>Why Avg Wait looks similar:</strong> In a fixed-capacity queue, reordering requests shifts wait time between urgent and routine cases (conservation law).<br/>
              &bull; <strong>Why FCFS fails in real life:</strong> FCFS gives critical emergencies (<span class="mono">U=0.95</span>) the same priority as routine checkups (<span class="mono">U=0.10</span>)—if routine cases arrive first, emergencies wait behind them.<br/>
              &bull; <strong>Why Static Priority fails:</strong> It serves urgent cases first, <em>but starves routine requests</em> whenever new urgent requests keep arriving.<br/>
              &bull; <strong>Why FairQueue AFAS wins:</strong> It prioritizes high-urgency requests immediately, maximizes resource utilization (up to <span class="mono">97.1%</span>), and uses <strong>Aging + Fairness Debt</strong> to guarantee routine requests never starve. (Run <strong>Experiment Lab</strong> to see Urgent Response Time &amp; Jain's Fairness Index side by side.)
            </div>
          </div>
        </div>
        <div class="chart-caption" style="margin-bottom:0;">
          <strong>What this table signifies:</strong> Each row is one scheduling policy run on the identical workload. Compare <strong>Avg/Max Wait</strong> (speed &amp; tail latency), <strong>Util</strong> (how efficiently resources stay busy), and <strong>Bypasses / Max Debt</strong> (how often waiting requests were skipped).
        </div>
      </div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Policy Target</th>
              <th>Weights</th>
              <th>Urgent Wait ${infoTip('Mean wait time for critical/urgent requests (U >= 0.75). Lower is dramatically better in emergencies.')}</th>
              <th>Avg Wait ${infoTip('Mean wait seconds across all requests')}</th>
              <th>Max Wait ${infoTip('Longest wait observed; high Max Wait signals starvation')}</th>
              <th>Jain's Index ${infoTip('Wait-time fairness from 1/n (unfair) to 1.0 (perfectly even).')}</th>
              <th>Util ${infoTip('Resource busy time ratio')}</th>
              <th>Bypasses ${infoTip('Count of waiting requests skipped per allocation (reflects queue contention, not unfairness alone).')}</th>
            </tr>
          </thead>
          <tbody>
            ${results
              .map(
                (r) => `
              <tr>
                <td><strong>${escapeHtml(r.targetName)}</strong></td>
                <td class="mono" style="font-size:11.5px;">${escapeHtml(r.weightSummary)}</td>
                <td class="mono"><strong>${fmtNum(r.urgentResponseTimeSeconds, 2)}s</strong></td>
                <td class="mono">${fmtNum(r.averageWaitingSeconds, 2)}s</td>
                <td class="mono">${fmtNum(r.maxWaitingSeconds, 2)}s</td>
                <td class="mono">${fmtNum(r.jainsFairnessIndex, 4)}</td>
                <td class="mono"><strong>${fmtPct(r.resourceUtilizationRatio, 1)}</strong></td>
                <td class="mono">${r.totalBypasses}</td>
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
      { name: 'Urgent Wait (s)', type: 'bar', data: results.map((r) => Number((r.urgentResponseTimeSeconds || 0).toFixed(2))), itemStyle: { color: '#1d4ed8' } },
      { name: 'Avg Wait (s)', type: 'bar', data: results.map((r) => Number((r.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#475569' } },
      { name: 'Max Wait (s)', type: 'bar', data: results.map((r) => Number((r.maxWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#9f1239' } }
    ]
  });

  renderChart(root.querySelector('#pc-debt-chart'), {
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    xAxis: { type: 'category', data: results.map((r) => r.targetName.split('(')[0].trim()), axisLabel: { rotate: 12, fontSize: 10.5 } },
    yAxis: [
      { type: 'value', name: 'Util %', min: 0, max: 100 },
      { type: 'value', name: "Jain's Index", min: 0, max: 1 }
    ],
    series: [
      { name: 'Resource Util (%)', type: 'bar', data: results.map((r) => Number(((r.resourceUtilizationRatio || 0) * 100).toFixed(1))), itemStyle: { color: '#1e3a8a' } },
      { name: "Jain's Fairness", type: 'line', yAxisIndex: 1, data: results.map((r) => Number((r.jainsFairnessIndex || 0).toFixed(4))), itemStyle: { color: '#be123c' } }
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
