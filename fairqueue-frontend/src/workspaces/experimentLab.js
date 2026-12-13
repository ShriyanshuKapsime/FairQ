import { api } from '../api/client.js';
import { escapeHtml, fmtNum, infoTip, showToast } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let activeJobId = null;
let activeJobState = null;
let pollTimer = null;

export async function renderExperimentLab(root) {
  const [{ domains = [] }, { scenarios = [] }, { profiles = [] }, { experiments = [] }] = await Promise.all([
    api.listDomains(),
    api.listScenarios(),
    api.listWeightProfiles(),
    api.listExperiments()
  ]);

  const result = activeJobState?.experimentResult || null;

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/experiment-lab')}

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Controlled Experiment Runner ${infoTip('Executes reproducible deterministic or seeded stochastic multi-repetition simulations on a background Java thread.')}</h2>
        <div class="toolbar">
          ${activeJobState && (activeJobState.status === 'RUNNING' || activeJobState.status === 'SUBMITTED')
            ? `<button id="el-cancel-btn" class="btn btn-danger btn-sm">Cancel Running Job</button>`
            : `<button id="el-run-btn" class="btn btn-primary">Run Experiment</button>`}
        </div>
      </div>
      <div class="card-body">
        <div class="form-row">
          <div class="field">
            <label>Experiment Name</label>
            <input id="el-name" class="input" value="FairQueue Controlled Study" />
          </div>
          <div class="field">
            <label>Domain</label>
            <select id="el-domain" class="select">
              ${domains.map((d) => `<option value="${escapeHtml(d.domainId)}">${escapeHtml(d.domainName.split('/')[0].trim())}</option>`).join('')}
            </select>
          </div>
          <div class="field">
            <label>Workload Source ${infoTip('Contention Stress Benchmark creates high competition so policies diverge clearly. Domain Samples have low contention.')}</label>
            <select id="el-src" class="select">
              <option value="CONTENTION_STRESS" selected>Contention Stress Benchmark (High Contention &bull; 10 req)</option>
              <option value="DOMAIN_SAMPLE">Domain Sample (Low Contention &bull; 6 req)</option>
              ${scenarios.map((s) => `<option value="CUSTOM:${escapeHtml(s.scenarioId)}">Custom: ${escapeHtml(s.name)}</option>`).join('')}
            </select>
          </div>
          <div class="field">
            <label>Weight Profile (for AFAS)</label>
            <select id="el-weight" class="select">
              ${profiles.map((p) => `<option value="${escapeHtml(p.profileId)}">${escapeHtml(p.label)}</option>`).join('')}
            </select>
          </div>
        </div>

        <div class="form-row">
          <div class="field">
            <label>Mode ${infoTip('DETERMINISTIC = exact fixed arrivals; SEEDED_STOCHASTIC = SplitMix64 jitter across repetitions.')}</label>
            <select id="el-mode" class="select">
              <option value="DETERMINISTIC">DETERMINISTIC</option>
              <option value="SEEDED_STOCHASTIC">SEEDED_STOCHASTIC</option>
            </select>
          </div>
          <div class="field">
            <label>Repetitions (1&ndash;200) ${infoTip('Number of repeated simulation runs averaged together.')}</label>
            <input id="el-reps" class="input mono" type="number" min="1" max="200" value="5" />
          </div>
          <div class="field">
            <label>Random Seed ${infoTip('Base PRNG seed ensuring reproducible stochastic runs.')}</label>
            <input id="el-seed" class="input mono" type="number" value="42" />
          </div>
          <div class="field">
            <label>Aging Sat (s) / Max Debt</label>
            <div style="display:flex;gap:6px;">
              <input id="el-aging" class="input mono" type="number" min="1" value="180" />
              <input id="el-debt" class="input mono" type="number" min="1" value="4" />
            </div>
          </div>
        </div>

        <div class="toolbar" style="margin-top:6px;">
          <span style="font-size:12px;font-weight:600;color:var(--text-secondary);">Policies:</span>
          ${['FCFS', 'STATIC_PRIORITY', 'AGING_ONLY', 'AGING_DEBT', 'FAIRQUEUE_AFAS']
            .map(
              (pid) => `<label style="display:inline-flex;align-items:center;gap:4px;font-size:12.5px;">
                <input type="checkbox" class="el-pol-cb" value="${pid}" checked /> ${pid}
              </label>`
            )
            .join('')}
        </div>

        ${
          activeJobState
            ? `<div style="margin-top:14px;">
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
      result
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Results: ${escapeHtml(result.experimentName)}</h2>
          <div class="toolbar">
            <button id="el-save-res-btn" class="btn btn-primary btn-sm">Save to Reports</button>
            <button id="el-csv-btn" class="btn btn-secondary btn-sm">Export CSV</button>
            <button id="el-pdf-btn" class="btn btn-secondary btn-sm">Export PDF</button>
          </div>
        </div>
        <div class="card-body">
          <div class="chart-caption">
            <strong>Urgent Wait vs. Overall Wait &amp; Fairness:</strong> Royal Blue bars show <strong>Urgent Wait</strong> (emergencies, lower is faster); Maroon bars show P95 tail wait; the line tracks Jain's Fairness Index.
          </div>
          <div id="el-wait-chart" class="chart-box"></div>
          <div class="chart-caption" style="margin-top:14px;">
            <strong>What this table signifies:</strong> Multi-repetition summary proving both responsiveness (<strong>Urgent / Avg / P95 Wait</strong>) and fairness (<strong>Jain's Fairness Index</strong> &amp; <strong>Starvation</strong>). FairQueue AFAS keeps Urgent Wait low while bounding tail wait.
          </div>
          <div class="table-wrap" style="margin-top:8px;">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Policy</th>
                  <th>Urgent Wait ${infoTip('Mean wait time for urgent requests (U >= 0.75).')}</th>
                  <th>Avg Wait</th>
                  <th>P95 Wait ${infoTip('95% of requests waited this long or less.')}</th>
                  <th>Max Wait</th>
                  <th>Jain's Index ${infoTip('Wait-time fairness from 1/n (unfair) to 1.0 (perfectly even).')}</th>
                  <th>Starvation ${infoTip('Requests exceeding the starvation threshold (default 300s).')}</th>
                  <th>Bypasses</th>
                </tr>
              </thead>
              <tbody>
                ${(result.policyResults || [])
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
        </div>
      </div>`
        : ''
    }

    <div class="card">
      <div class="card-header"><h2 class="card-title">Saved Reports (${experiments.length})</h2></div>
      <div class="card-body">
        ${
          experiments.length === 0
            ? `<p class="muted" style="margin:0;">No saved experiments yet. Run an experiment above and click <strong>Save to Reports</strong>.</p>`
            : `<div class="toolbar">${experiments
                .map((e) => `<a class="btn btn-sm btn-secondary" href="#/experiment-reports">${escapeHtml(e.experimentName)}</a>`)
                .join('')}</div>`
        }
      </div>
    </div>
  `;

  if (result) {
    const prs = result.policyResults || [];
    renderChart(root.querySelector('#el-wait-chart'), {
      tooltip: { trigger: 'axis' },
      legend: { bottom: 0 },
      xAxis: { type: 'category', data: prs.map((p) => p.policyName) },
      yAxis: [
        { type: 'value', name: 'Wait (s)' },
        { type: 'value', name: "Jain's Index", min: 0, max: 1 }
      ],
      series: [
        { name: 'Urgent Wait (s)', type: 'bar', data: prs.map((p) => Number((p.urgentResponseTimeSeconds || 0).toFixed(2))), itemStyle: { color: '#1d4ed8' } },
        { name: 'Avg Wait (s)', type: 'bar', data: prs.map((p) => Number((p.averageWaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#475569' } },
        { name: 'P95 Wait (s)', type: 'bar', data: prs.map((p) => Number((p.p95WaitingSeconds || 0).toFixed(2))), itemStyle: { color: '#9f1239' } },
        { name: "Jain's Index", type: 'line', yAxisIndex: 1, data: prs.map((p) => Number((p.jainsFairnessIndex || 0).toFixed(4))), itemStyle: { color: '#0f172a' } }
      ]
    });
  }

  root.querySelector('#el-run-btn')?.addEventListener('click', async () => {
    const srcVal = root.querySelector('#el-src').value;
    const isCustom = srcVal.startsWith('CUSTOM:');
    const policyIds = Array.from(root.querySelectorAll('.el-pol-cb:checked')).map((c) => c.value);
    if (policyIds.length === 0) {
      showToast('Select at least one scheduling policy', true);
      return;
    }
    try {
      const sub = await api.submitExperimentJob({
        experimentName: root.querySelector('#el-name').value.trim(),
        domainId: root.querySelector('#el-domain').value,
        scenarioSource: isCustom ? 'CUSTOM' : srcVal,
        scenarioId: isCustom ? srcVal.slice(7) : null,
        policyIds,
        resourceSelectionPolicyId: 'CAPABILITY_SPECIFICITY',
        weightProfileId: root.querySelector('#el-weight').value,
        agingSaturationSeconds: Number(root.querySelector('#el-aging').value),
        maxDebt: Number(root.querySelector('#el-debt').value),
        mode: root.querySelector('#el-mode').value,
        repetitions: Number(root.querySelector('#el-reps').value),
        randomSeed: Number(root.querySelector('#el-seed').value),
        urgentThreshold: 0.75,
        starvationThresholdSeconds: 300,
        arrivalVariationRatio: 0.25,
        durationVariationRatio: 0.25
      });
      activeJobId = sub.jobId;
      activeJobState = sub;
      startPolling(root);
      renderExperimentLab(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#el-cancel-btn')?.addEventListener('click', async () => {
    if (!activeJobId) return;
    await api.cancelJob(activeJobId);
    showToast('Cancellation requested');
  });

  root.querySelector('#el-save-res-btn')?.addEventListener('click', async () => {
    try {
      await api.saveExperimentFromJob(activeJobId);
      showToast('Saved to Experiment Reports');
      renderExperimentLab(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#el-csv-btn')?.addEventListener('click', () =>
    api.exportTransientExperimentCsv(activeJobId).catch((e) => showToast(e.message, true))
  );
  root.querySelector('#el-pdf-btn')?.addEventListener('click', () =>
    api.exportTransientExperimentPdf(activeJobId).catch((e) => showToast(e.message, true))
  );
}

function startPolling(root) {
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
        if (state.status === 'FAILED') showToast(state.errorMessage || 'Experiment failed', true);
        else showToast(`Experiment ${state.status.toLowerCase()}`);
      }
      if (window.location.hash === '#/experiment-lab') {
        renderExperimentLab(root);
      }
    } catch {
      clearInterval(pollTimer);
    }
  }, 450);
}
