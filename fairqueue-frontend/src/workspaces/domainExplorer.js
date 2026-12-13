import { api } from '../api/client.js';
import { store, setGlobalStatus } from '../state/store.js';
import { escapeHtml, fmtNum, showToast } from '../components/ui.js';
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
    <div class="grid-sidebar-main">
      <div class="card">
        <div class="card-header"><h2 class="card-title">Domains (${domains.length})</h2></div>
        <div class="card-body" style="padding:8px;">
          ${domains
            .map(
              (d) => `
            <button class="companion-item-btn de-dom-btn" data-id="${escapeHtml(d.domainId)}"
              style="width:100%;margin-bottom:6px;${d.domainId === selectedDomainId ? 'border-color:var(--accent);background:#f0fdfa;' : ''}">
              <div style="display:flex;justify-content:space-between;align-items:center;">
                <strong>${escapeHtml(d.domainName)}</strong>
                ${d.hasOverride ? '<span class="badge badge-info">Override</span>' : ''}
              </div>
              <div class="muted" style="font-size:11.5px;margin-top:2px;">${escapeHtml(d.description)}</div>
            </button>`
            )
            .join('')}
        </div>
      </div>

      <div>
        <div class="card">
          <div class="card-header">
            <div>
              <h2 class="card-title">${escapeHtml(detail.domainName)}</h2>
              <div class="muted" style="font-size:12px;">${escapeHtml(detail.disclaimerNote)}</div>
            </div>
            <div class="toolbar">
              <button id="de-activate-btn" class="btn btn-secondary btn-sm">Activate Domain</button>
              <button id="de-activate-sample-btn" class="btn btn-primary btn-sm">Activate &amp; Load Sample</button>
            </div>
          </div>
          <div class="card-body">
            <p style="margin-top:0;">${escapeHtml(detail.description)}</p>
            <div class="grid-2">
              <div>
                <h3 style="font-size:13px;margin:0 0 8px;">Urgency Category Mappings</h3>
                <table class="data-table">
                  <thead><tr><th>Category / Tier</th><th>Normalized U(i)</th></tr></thead>
                  <tbody>
                    ${Object.entries(detail.urgencyCategoryScores || {})
                      .map(([k, v]) => `<tr><td class="mono">${escapeHtml(k)}</td><td class="mono">${fmtNum(v, 2)}</td></tr>`)
                      .join('')}
                  </tbody>
                </table>
              </div>
              <div>
                <h3 style="font-size:13px;margin:0 0 8px;">Default Resources (${(detail.defaultResources || []).length})</h3>
                <table class="data-table">
                  <thead><tr><th>ID</th><th>Name</th><th>Capabilities</th></tr></thead>
                  <tbody>
                    ${(detail.defaultResources || [])
                      .map(
                        (r) =>
                          `<tr><td class="mono">${escapeHtml(r.resourceId)}</td><td>${escapeHtml(r.displayName)}</td><td class="mono" style="font-size:11px;">${escapeHtml((r.capabilities || []).join(', '))}</td></tr>`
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
            <h2 class="card-title">Persistent Domain Configuration Override</h2>
            ${detail.overrideRecord ? `<button id="de-reset-cfg-btn" class="btn btn-danger btn-sm">Reset to Defaults</button>` : ''}
          </div>
          <div class="card-body">
            <form id="de-cfg-form">
              <div class="form-row">
                <div class="field">
                  <label>Aging Saturation (s)</label>
                  <input id="de-aging" class="input mono" type="number" min="1" value="${eff.agingSaturationSeconds}" required />
                </div>
                <div class="field">
                  <label>Max Fairness Debt</label>
                  <input id="de-max-debt" class="input mono" type="number" min="1" value="${eff.maxDebt}" required />
                </div>
                <div class="field">
                  <label>Debt Increment Step</label>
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
      showToast(`Activated domain: ${updated.activeDomain?.domainName}`);
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#de-activate-sample-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.activateDomain(selectedDomainId, true);
      setGlobalStatus(updated);
      showToast(`Activated ${updated.activeDomain?.domainName} with sample scenario`);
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
      showToast('Domain configuration saved in Java');
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#de-reset-cfg-btn')?.addEventListener('click', async () => {
    try {
      await api.resetDomainConfig(selectedDomainId);
      showToast('Domain configuration reset to defaults');
      renderDomainExplorer(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });
}
