import { api } from '../api/client.js';
import { setGlobalStatus } from '../state/store.js';
import { escapeHtml, fmtNum, infoTip, showToast, openModal } from '../components/ui.js';
import { renderChart } from '../components/charts.js';
import { renderHubNav, CONFIG_TABS } from '../components/subnav.js';

let ahpState = {
  urgencyVsAging: 3.0,
  urgencyVsFairnessDebt: 5.0,
  agingVsFairnessDebt: 2.0,
  method: 'PRINCIPAL_EIGENVECTOR',
  acknowledgeInconsistency: false
};

const SAATY_OPTIONS = [
  { val: 9, label: '9 (Extreme pref)' },
  { val: 7, label: '7 (Very strong)' },
  { val: 5, label: '5 (Strong)' },
  { val: 3, label: '3 (Moderate)' },
  { val: 2, label: '2 (Slight)' },
  { val: 1, label: '1 (Equal)' },
  { val: 0.5, label: '1/2' },
  { val: 1 / 3, label: '1/3' },
  { val: 0.2, label: '1/5' },
  { val: 1 / 7, label: '1/7' },
  { val: 1 / 9, label: '1/9' }
];

function saatySelect(id, current) {
  return `<select id="${id}" class="select mono">
    ${SAATY_OPTIONS.map((o) => `<option value="${o.val}" ${Math.abs(o.val - current) < 0.01 ? 'selected' : ''}>${escapeHtml(o.label)}</option>`).join('')}
  </select>`;
}

export async function renderAhpPolicyStudio(root) {
  const [{ profiles = [] }, calcResult] = await Promise.all([
    api.listWeightProfiles(),
    api.calculateAhp({
      urgencyVsAging: ahpState.urgencyVsAging,
      urgencyVsFairnessDebt: ahpState.urgencyVsFairnessDebt,
      agingVsFairnessDebt: ahpState.agingVsFairnessDebt,
      method: ahpState.method
    })
  ]);
  const cr = calcResult.consistencyReport;

  root.innerHTML = `
    ${renderHubNav(CONFIG_TABS, '#/ahp-policy-studio')}

    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Step 1: Pairwise Judgments (Saaty 1&ndash;9) ${infoTip('Compare criteria two at a time on Saaty 1-9 scale. Java builds the reciprocal 3x3 matrix.')}</h2>
          <select id="ahp-method" class="select" style="width:210px;">
            <option value="PRINCIPAL_EIGENVECTOR" ${ahpState.method === 'PRINCIPAL_EIGENVECTOR' ? 'selected' : ''}>Principal Eigenvector</option>
            <option value="NORMALIZED_COLUMN_AVERAGE" ${ahpState.method === 'NORMALIZED_COLUMN_AVERAGE' ? 'selected' : ''}>Normalized Column Avg</option>
          </select>
        </div>
        <div class="card-body">
          <div class="form-row">
            <div class="field">
              <label>Urgency vs. Aging ${infoTip('How much more important is Urgency U than Aging A?')}</label>
              ${saatySelect('ahp-ua', ahpState.urgencyVsAging)}
            </div>
            <div class="field">
              <label>Urgency vs. Fairness ${infoTip('How much more important is Urgency U than Fairness Debt F?')}</label>
              ${saatySelect('ahp-uf', ahpState.urgencyVsFairnessDebt)}
            </div>
            <div class="field">
              <label>Aging vs. Fairness ${infoTip('How much more important is Aging A than Fairness Debt F?')}</label>
              ${saatySelect('ahp-af', ahpState.agingVsFairnessDebt)}
            </div>
          </div>

          <h3 style="font-size:13px;margin:12px 0 8px;color:var(--bg-sidebar);">3&times;3 Reciprocal Matrix</h3>
          <table class="data-table mono">
            <thead>
              <tr><th>Criterion</th><th>Urgency</th><th>Aging</th><th>Fairness</th></tr>
            </thead>
            <tbody>
              ${(calcResult.matrix || [])
                .map(
                  (row, i) => `
                <tr>
                  <td><strong>${escapeHtml((calcResult.criteriaNames || ['Urgency', 'Aging', 'Fairness Debt'])[i])}</strong></td>
                  ${row.map((v) => `<td>${fmtNum(v, 3)}</td>`).join('')}
                </tr>`
                )
                .join('')}
            </tbody>
          </table>

          <div style="margin-top:14px;padding:12px;border-radius:8px;border:1px solid ${cr.warningTriggered ? 'var(--maroon-border)' : '#bfdbfe'};background:${cr.warningTriggered ? 'var(--maroon-soft)' : '#eff6ff'};">
            <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:6px;">
              <strong>
                Consistency Ratio (CR) ${infoTip('CR = CI / RI (RI=0.58 for n=3). CR < 0.10 indicates logically consistent judgments.')}:
                <span class="mono">${fmtNum(cr.consistencyRatio, 4)}</span>
              </strong>
              <span class="mono" style="font-size:12px;">
                &lambda;max ${infoTip('Principal eigenvalue of the 3x3 matrix.')}=${fmtNum(cr.lambdaMax, 3)} &bull;
                CI ${infoTip('Consistency Index = (lambdaMax - 3) / 2.')}=${fmtNum(cr.consistencyIndex, 4)}
              </span>
            </div>
            <div style="font-size:12.5px;margin-top:4px;">${escapeHtml(cr.message)}</div>
            ${
              cr.warningTriggered
                ? `<label style="display:flex;align-items:center;gap:6px;margin-top:8px;font-size:12px;font-weight:600;color:var(--maroon);">
                    <input type="checkbox" id="ahp-ack-cb" ${ahpState.acknowledgeInconsistency ? 'checked' : ''} />
                    Acknowledge CR &ge; 0.10 to save or apply
                  </label>`
                : ''
            }
          </div>

          <div class="toolbar" style="margin-top:14px;">
            <input id="ahp-save-label" class="input" style="width:190px;" placeholder="New profile name..." />
            <button id="ahp-save-btn" class="btn btn-secondary">Save Profile</button>
            <button id="ahp-apply-btn" class="btn btn-primary">Apply to Live Engine</button>
          </div>
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Step 2: Derived Weights (wU + wA + wF = 1.0)</h2>
        </div>
        <div class="card-body">
          <div class="kpi-grid" style="grid-template-columns:repeat(3,1fr);">
            <div class="kpi-card kpi-royal"><div class="kpi-label">wU ${infoTip('Urgency weight')}</div><div class="kpi-value">${fmtNum(calcResult.urgencyWeight, 3)}</div></div>
            <div class="kpi-card"><div class="kpi-label">wA ${infoTip('Aging weight')}</div><div class="kpi-value">${fmtNum(calcResult.agingWeight, 3)}</div></div>
            <div class="kpi-card kpi-maroon"><div class="kpi-label">wF ${infoTip('Fairness Debt weight')}</div><div class="kpi-value">${fmtNum(calcResult.fairnessDebtWeight, 3)}</div></div>
          </div>
          <div class="chart-caption">Share of influence each criterion holds in the AFAS priority score S(i).</div>
          <div id="ahp-weights-chart" class="chart-box" style="height:210px;"></div>

          <hr style="border:none;border-top:1px solid var(--border);margin:14px 0;" />
          <h3 style="font-size:13px;margin:0 0 8px;color:var(--bg-sidebar);">Or Enter Direct Custom Weights</h3>
          <form id="ahp-custom-form" class="form-row">
            <input id="cust-label" class="input" placeholder="Profile label" required />
            <input id="cust-wu" class="input mono" type="number" step="0.05" min="0" max="1" value="0.50" required />
            <input id="cust-wa" class="input mono" type="number" step="0.05" min="0" max="1" value="0.30" required />
            <input id="cust-wf" class="input mono" type="number" step="0.05" min="0" max="1" value="0.20" required />
            <button type="submit" class="btn btn-secondary">Save Custom</button>
          </form>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-header"><h2 class="card-title">Saved Weight Profiles (${profiles.length})</h2></div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Label</th>
              <th>Origin</th>
              <th>wU / wA / wF</th>
              <th>CR</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            ${profiles
              .map(
                (p) => `
              <tr>
                <td><strong>${escapeHtml(p.label)}</strong></td>
                <td><span class="badge ${p.origin === 'BUILTIN_PRESET' ? 'badge-info' : 'badge-maroon'}">${escapeHtml(p.origin)}</span></td>
                <td class="mono">${fmtNum(p.urgencyWeight, 3)} / ${fmtNum(p.agingWeight, 3)} / ${fmtNum(p.fairnessDebtWeight, 3)}</td>
                <td class="mono">${p.consistencyReport ? fmtNum(p.consistencyReport.consistencyRatio, 4) : '—'}</td>
                <td>
                  <div class="toolbar">
                    <button class="btn btn-sm btn-primary wp-apply" data-id="${escapeHtml(p.profileId)}">Apply</button>
                    <button class="btn btn-sm btn-secondary wp-dup" data-id="${escapeHtml(p.profileId)}">Duplicate</button>
                    ${
                      p.origin !== 'BUILTIN_PRESET'
                        ? `<button class="btn btn-sm btn-secondary wp-ren" data-id="${escapeHtml(p.profileId)}" data-label="${escapeHtml(p.label)}">Rename</button>
                           <button class="btn btn-sm btn-danger wp-del" data-id="${escapeHtml(p.profileId)}">Delete</button>`
                        : ''
                    }
                  </div>
                </td>
              </tr>`
              )
              .join('')}
          </tbody>
        </table>
      </div>
    </div>
  `;

  renderChart(root.querySelector('#ahp-weights-chart'), {
    tooltip: { trigger: 'item' },
    series: [
      {
        type: 'pie',
        radius: ['46%', '74%'],
        data: [
          { name: 'Urgency (wU)', value: Number(calcResult.urgencyWeight.toFixed(4)) },
          { name: 'Aging (wA)', value: Number(calcResult.agingWeight.toFixed(4)) },
          { name: 'Fairness Debt (wF)', value: Number(calcResult.fairnessDebtWeight.toFixed(4)) }
        ],
        color: ['#1d4ed8', '#475569', '#9f1239']
      }
    ]
  });

  const recalc = () => {
    ahpState.urgencyVsAging = Number(root.querySelector('#ahp-ua').value);
    ahpState.urgencyVsFairnessDebt = Number(root.querySelector('#ahp-uf').value);
    ahpState.agingVsFairnessDebt = Number(root.querySelector('#ahp-af').value);
    ahpState.method = root.querySelector('#ahp-method').value;
    renderAhpPolicyStudio(root);
  };

  ['#ahp-ua', '#ahp-uf', '#ahp-af', '#ahp-method'].forEach((sel) => {
    root.querySelector(sel)?.addEventListener('change', recalc);
  });

  root.querySelector('#ahp-ack-cb')?.addEventListener('change', (e) => {
    ahpState.acknowledgeInconsistency = e.target.checked;
  });

  root.querySelector('#ahp-save-btn')?.addEventListener('click', async () => {
    try {
      await api.saveAhpProfile({
        label: root.querySelector('#ahp-save-label').value.trim(),
        urgencyVsAging: ahpState.urgencyVsAging,
        urgencyVsFairnessDebt: ahpState.urgencyVsFairnessDebt,
        agingVsFairnessDebt: ahpState.agingVsFairnessDebt,
        method: ahpState.method,
        acknowledgeInconsistency: ahpState.acknowledgeInconsistency
      });
      showToast('AHP weight profile saved');
      renderAhpPolicyStudio(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#ahp-apply-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.applyAhpDirectly({
        urgencyVsAging: ahpState.urgencyVsAging,
        urgencyVsFairnessDebt: ahpState.urgencyVsFairnessDebt,
        agingVsFairnessDebt: ahpState.agingVsFairnessDebt,
        method: ahpState.method,
        acknowledgeInconsistency: ahpState.acknowledgeInconsistency,
        activateAfasPolicy: true
      });
      setGlobalStatus(updated);
      showToast('Applied AHP weights to live engine');
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#ahp-custom-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await api.saveCustomProfile({
        label: root.querySelector('#cust-label').value.trim(),
        urgencyWeight: Number(root.querySelector('#cust-wu').value),
        agingWeight: Number(root.querySelector('#cust-wa').value),
        fairnessDebtWeight: Number(root.querySelector('#cust-wf').value)
      });
      showToast('Custom weight profile saved');
      renderAhpPolicyStudio(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelectorAll('.wp-apply').forEach((btn) =>
    btn.addEventListener('click', async () => {
      try {
        const updated = await api.applyWeightProfile(btn.dataset.id, true);
        setGlobalStatus(updated);
        showToast('Applied weight profile');
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );

  root.querySelectorAll('.wp-dup').forEach((btn) =>
    btn.addEventListener('click', async () => {
      try {
        await api.duplicateWeightProfile(btn.dataset.id, '');
        showToast('Profile duplicated');
        renderAhpPolicyStudio(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );

  root.querySelectorAll('.wp-ren').forEach((btn) =>
    btn.addEventListener('click', () => {
      openModal({
        title: 'Rename Weight Profile',
        bodyHtml: `<div class="field"><label>New Label</label><input id="mod-ren-input" class="input" value="${escapeHtml(btn.dataset.label)}" /></div>`,
        footerHtml: `<button class="btn btn-primary" id="mod-ren-save">Save</button>`,
        onMount: (body, footer, close) => {
          footer.querySelector('#mod-ren-save').addEventListener('click', async () => {
            try {
              await api.renameWeightProfile(btn.dataset.id, body.querySelector('#mod-ren-input').value.trim());
              close();
              showToast('Profile renamed');
              renderAhpPolicyStudio(root);
            } catch (err) {
              showToast(err.message, true);
            }
          });
        }
      });
    })
  );

  root.querySelectorAll('.wp-del').forEach((btn) =>
    btn.addEventListener('click', async () => {
      try {
        await api.deleteWeightProfile(btn.dataset.id);
        showToast('Profile deleted');
        renderAhpPolicyStudio(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );
}
