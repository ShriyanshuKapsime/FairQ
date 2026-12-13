import { api } from '../api/client.js';
import { store, setGlobalStatus } from '../state/store.js';
import { escapeHtml, fmtNum, infoTip, showToast } from '../components/ui.js';
import { renderHubNav, CONFIG_TABS } from '../components/subnav.js';

let selectedDomainId = null;

export async function renderDomainExplorer(root) {
  const { domains = [] } = await api.listDomains();
  if (!selectedDomainId || !domains.some((d) => d.domainId === selectedDomainId)) {
    selectedDomainId = store.status?.activeDomain?.domainId || domains[0]?.domainId || 'healthcare';
  }

  const [detail, weightsRes] = await Promise.all([
    api.getDomainProfile(selectedDomainId),
    api.listWeightProfiles()
  ]);
  const weightProfiles = weightsRes.profiles || [];
  const config = store.config || { schedulingPolicies: [], resourceStrategies: [] };
  const eff = detail.effectiveQueueProfile;

  root.innerHTML = `
    ${renderHubNav(CONFIG_TABS, '#/domain-explorer')}

    <div class="kpi-grid" style="grid-template-columns:repeat(auto-fit,minmax(200px,1fr));">
      ${domains
        .map(
          (d) => `
        <button class="companion-item-btn de-dom-btn ${d.domainId === selectedDomainId ? 'selected' : ''}" data-id="${escapeHtml(d.domainId)}">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:6px;">
            <strong style="color:var(--bg-sidebar);">${escapeHtml(d.domainName.split('/')[0].trim())}</strong>
            ${d.hasOverride ? '<span class="badge badge-maroon">Custom</span>' : ''}
          </div>
          <div class="muted" style="font-size:11.5px;margin-top:4px;">${escapeHtml(d.requestCategories?.slice(0, 3).join(', ') || '')}</div>
        </button>`
        )
        .join('')}
    </div>

    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">${escapeHtml(detail.domainName)}</h2>
          <div class="muted" style="font-size:12px;">${escapeHtml(detail.description)}</div>
        </div>
        <div class="toolbar">
          <button id="de-activate-btn" class="btn btn-secondary btn-sm">Activate Domain</button>
          <button id="de-activate-sample-btn" class="btn btn-primary btn-sm">Activate &amp; Load Sample</button>
        </div>
      </div>
      <div class="card-body">
        <div class="grid-2">
          <div>
            <h3 style="font-size:13px;margin:0 0 8px;color:var(--bg-sidebar);">
              Urgency Tiers ${infoTip('DomainAdapter maps each category/tier into a normalized urgency U(i) in [0.0, 1.0].')}
            </h3>
            <table class="data-table">
              <thead><tr><th>Category / Tier</th><th>U(i)</th></tr></thead>
              <tbody>
                ${Object.entries(detail.urgencyCategoryScores || {})
                  .map(([k, v]) => `<tr><td class="mono">${escapeHtml(k)}</td><td class="mono"><strong>${fmtNum(v, 2)}</strong></td></tr>`)
                  .join('')}
              </tbody>
            </table>
          </div>
          <div>
            <h3 style="font-size:13px;margin:0 0 8px;color:var(--bg-sidebar);">
              Default Resources (${(detail.defaultResources || []).length}) ${infoTip('Resources automatically created when loading this domain sample.')}
            </h3>
            <table class="data-table">
              <thead><tr><th>ID</th><th>Display Name</th><th>Capabilities</th></tr></thead>
              <tbody>
                ${(detail.defaultResources || [])
                  .map(
                    (r) =>
                      `<tr><td class="mono">${escapeHtml(r.resourceId)}</td><td>${escapeHtml(r.displayName)}</td><td class="mono" style="font-size:11.5px;">${escapeHtml((r.capabilities || []).join(', '))}</td></tr>`
                  )
                  .join('')}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Domain Tuning &amp; Persistence ${infoTip('Overrides are saved in Java under /data/profiles/ and survive restarts.')}</h2>
        ${detail.overrideRecord ? `<button id="de-reset-cfg-btn" class="btn btn-danger btn-sm">Reset to Defaults</button>` : ''}
      </div>
      <div class="card-body">
        <form id="de-cfg-form">
          <div class="form-row">
            <div class="field">
              <label>Aging Saturation (s) ${infoTip('Seconds waited before aging A(i) reaches 1.0.')}</label>
              <input id="de-aging" class="input mono" type="number" min="1" value="${eff.agingSaturationSeconds}" required />
            </div>
            <div class="field">
              <label>Max Fairness Debt ${infoTip('Upper cap on how much postponement debt a request can accrue.')}</label>
              <input id="de-max-debt" class="input mono" type="number" min="1" value="${eff.maxDebt}" required />
            </div>
            <div class="field">
              <label>Debt Step ${infoTip('Debt added to a bypassed eligible candidate per allocation opportunity.')}</label>
              <input id="de-step" class="input mono" type="number" min="1" value="${eff.debtIncrementStep}" required />
            </div>
          </div>
          <div class="form-row">
            <div class="field">
              <label>Default Scheduling Policy</label>
              <select id="de-sched" class="select">
                ${(config.schedulingPolicies || [])
                  .map((p) => `<option value="${escapeHtml(p.id)}" ${p.name === detail.defaultSchedulingPolicyName ? 'selected' : ''}>${escapeHtml(p.displayName)}</option>`)
                  .join('')}
              </select>
            </div>
            <div class="field">
              <label>Default Resource Strategy</label>
              <select id="de-res" class="select">
                ${(config.resourceStrategies || [])
                  .map((p) => `<option value="${escapeHtml(p.id)}" ${p.name === eff.resourceSelectionPolicyName ? 'selected' : ''}>${escapeHtml(p.displayName)}</option>`)
                  .join('')}
              </select>
            </div>
            <div class="field">
              <label>Weight Profile</label>
              <select id="de-weight" class="select">
                ${weightProfiles
                  .map((w) => `<option value="${escapeHtml(w.profileId)}" ${w.profileId === eff.weightProfile?.profileId ? 'selected' : ''}>${escapeHtml(w.label)}</option>`)
                  .join('')}
              </select>
            </div>
          </div>
          <button type="submit" class="btn btn-primary">Save Domain Configuration</button>
        </form>
      </div>
    </div>
  `;

  root.querySelectorAll('.de-dom-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      selectedDomainId = btn.dataset.id;
      renderDomainExplorer(root);
    });
  });

  root.querySelector('#de-activate-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.activateDomain(selectedDomainId, false);
      setGlobalStatus(updated);
      showToast(`Activated ${updated.activeDomain?.domainName}`);
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#de-activate-sample-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.activateDomain(selectedDomainId, true);
      setGlobalStatus(updated);
      showToast(`Activated ${updated.activeDomain?.domainName} with sample`);
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#de-cfg-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await api.saveDomainConfig(selectedDomainId, {
        agingSaturationSeconds: Number(root.querySelector('#de-aging').value),
        maxDebt: Number(root.querySelector('#de-max-debt').value),
        debtIncrementStep: Number(root.querySelector('#de-step').value),
        defaultSchedulingPolicyId: root.querySelector('#de-sched').value,
        defaultResourcePolicyId: root.querySelector('#de-res').value,
        weightProfileId: root.querySelector('#de-weight').value
      });
      showToast('Domain configuration saved');
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#de-reset-cfg-btn')?.addEventListener('click', async () => {
    try {
      await api.resetDomainConfig(selectedDomainId);
      showToast('Reset to domain defaults');
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });
}
