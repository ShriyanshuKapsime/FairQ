import { api } from '../api/client.js';
import { escapeHtml, showToast } from '../components/ui.js';
import { renderHubNav, LAB_TABS } from '../components/subnav.js';

let draft = null;
let validationState = null;

export async function renderScenarioBuilder(root) {
  const [{ scenarios = [] }, { domains = [] }] = await Promise.all([
    api.listScenarios(),
    api.listDomains()
  ]);

  if (!draft) {
    draft = await api.getSampleScenario(domains[0]?.domainId || 'healthcare');
  }

  root.innerHTML = `
    ${renderHubNav(LAB_TABS, '#/scenario-builder')}
    <div class="grid-sidebar-main">
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Saved Scenarios (${scenarios.length})</h2>
          <button id="sb-new-blank-btn" class="btn btn-sm btn-secondary">+ Blank</button>
        </div>
        <div class="card-body" style="padding:8px;">
          ${
            scenarios.length === 0
              ? `<p class="muted" style="padding:10px;">No custom scenarios saved yet.</p>`
              : scenarios
                  .map(
                    (s) => `
                  <div class="companion-item-btn" style="margin-bottom:6px;display:flex;justify-content:space-between;align-items:center;gap:6px;">
                    <div class="sb-load-btn" data-id="${escapeHtml(s.scenarioId)}" style="cursor:pointer;flex:1;">
                      <strong>${escapeHtml(s.name)}</strong>
                      <div class="muted" style="font-size:11px;">${escapeHtml(s.domainId)} &bull; ${s.requests?.length || 0} req</div>
                    </div>
                    <div class="toolbar">
                      <button class="btn btn-sm btn-secondary sb-dup-btn" data-id="${escapeHtml(s.scenarioId)}">Dup</button>
                      <button class="btn btn-sm btn-danger sb-del-btn" data-id="${escapeHtml(s.scenarioId)}">&times;</button>
                    </div>
                  </div>`
                  )
                  .join('')
          }
        </div>
      </div>

      <div>
        <div class="card">
          <div class="card-header">
            <h2 class="card-title">Scenario Editor</h2>
            <div class="toolbar">
              <button id="sb-reset-sample-btn" class="btn btn-sm btn-secondary">Load Domain Sample</button>
              <button id="sb-validate-btn" class="btn btn-sm btn-secondary">Validate in Java</button>
              <button id="sb-save-btn" class="btn btn-sm btn-primary">Save Scenario</button>
            </div>
          </div>
          <div class="card-body">
            <div class="form-row">
              <div class="field">
                <label>Scenario Name</label>
                <input id="sb-name" class="input" value="${escapeHtml(draft.name)}" />
              </div>
              <div class="field">
                <label>Domain</label>
                <select id="sb-domain" class="select">
                  ${domains.map((d) => `<option value="${escapeHtml(d.domainId)}" ${d.domainId === draft.domainId ? 'selected' : ''}>${escapeHtml(d.domainName)}</option>`).join('')}
                </select>
              </div>
            </div>
            <div class="field" style="margin-bottom:12px;">
              <label>Description</label>
              <input id="sb-desc" class="input" value="${escapeHtml(draft.description || '')}" />
            </div>

            ${
              validationState
                ? `<div style="margin-bottom:12px;padding:10px;border-radius:6px;background:${validationState.valid ? '#d1fae5' : '#fee2e2'};color:${validationState.valid ? '#047857' : '#b91c1c'};font-size:12.5px;">
                    <strong>${validationState.valid ? 'Valid Scenario' : 'Validation Errors'}:</strong>
                    ${validationState.valid ? 'All domain rules and capability constraints satisfied.' : escapeHtml((validationState.errors || []).join(' | '))}
                  </div>`
                : ''
            }

            <div style="display:flex;justify-content:space-between;align-items:center;margin:10px 0 6px;">
              <h3 style="font-size:13px;margin:0;">Resources (${(draft.resources || []).length})</h3>
              <button id="sb-add-res-btn" class="btn btn-sm btn-secondary">+ Add Resource</button>
            </div>
            <div class="table-wrap">
              <table class="data-table">
                <thead><tr><th>ID</th><th>Name</th><th>Capabilities</th><th></th></tr></thead>
                <tbody>
                  ${(draft.resources || [])
                    .map(
                      (r, i) => `
                    <tr>
                      <td><input class="input mono sb-res-id" data-i="${i}" value="${escapeHtml(r.resourceId)}" /></td>
                      <td><input class="input sb-res-name" data-i="${i}" value="${escapeHtml(r.displayName)}" /></td>
                      <td><input class="input mono sb-res-caps" data-i="${i}" value="${escapeHtml((r.capabilities || []).join(', '))}" /></td>
                      <td><button class="btn btn-sm btn-danger sb-rm-res" data-i="${i}">&times;</button></td>
                    </tr>`
                    )
                    .join('')}
                </tbody>
              </table>
            </div>

            <div style="display:flex;justify-content:space-between;align-items:center;margin:14px 0 6px;">
              <h3 style="font-size:13px;margin:0;">Requests (${(draft.requests || []).length})</h3>
              <button id="sb-add-req-btn" class="btn btn-sm btn-secondary">+ Add Request</button>
            </div>
            <div class="table-wrap">
              <table class="data-table">
                <thead><tr><th>ID</th><th>Category</th><th>Priority Tier</th><th>Capabilities</th><th>Arr (s)</th><th>Dur (s)</th><th></th></tr></thead>
                <tbody>
                  ${(draft.requests || [])
                    .map(
                      (req, i) => `
                    <tr>
                      <td><input class="input mono sb-req-id" data-i="${i}" value="${escapeHtml(req.requestId)}" style="width:90px;" /></td>
                      <td><input class="input sb-req-cat" data-i="${i}" value="${escapeHtml(req.serviceCategory)}" style="width:105px;" /></td>
                      <td><input class="input sb-req-tier" data-i="${i}" value="${escapeHtml(req.priorityTier)}" style="width:100px;" /></td>
                      <td><input class="input mono sb-req-caps" data-i="${i}" value="${escapeHtml((req.requiredCapabilities || []).join(', '))}" /></td>
                      <td><input class="input mono sb-req-arr" data-i="${i}" type="number" min="0" value="${req.arrivalOffsetSeconds}" style="width:65px;" /></td>
                      <td><input class="input mono sb-req-dur" data-i="${i}" type="number" min="1" value="${req.serviceDurationSeconds}" style="width:65px;" /></td>
                      <td><button class="btn btn-sm btn-danger sb-rm-req" data-i="${i}">&times;</button></td>
                    </tr>`
                    )
                    .join('')}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
  `;

  const syncDraftFromInputs = () => {
    draft.name = root.querySelector('#sb-name').value.trim();
    draft.domainId = root.querySelector('#sb-domain').value;
    draft.description = root.querySelector('#sb-desc').value.trim();

    root.querySelectorAll('.sb-res-id').forEach((el) => {
      const i = Number(el.dataset.i);
      draft.resources[i].resourceId = el.value.trim();
    });
    root.querySelectorAll('.sb-res-name').forEach((el) => {
      const i = Number(el.dataset.i);
      draft.resources[i].displayName = el.value.trim();
    });
    root.querySelectorAll('.sb-res-caps').forEach((el) => {
      const i = Number(el.dataset.i);
      draft.resources[i].capabilities = el.value.split(',').map((s) => s.trim()).filter(Boolean);
    });

    root.querySelectorAll('.sb-req-id').forEach((el) => (draft.requests[Number(el.dataset.i)].requestId = el.value.trim()));
    root.querySelectorAll('.sb-req-cat').forEach((el) => (draft.requests[Number(el.dataset.i)].serviceCategory = el.value.trim()));
    root.querySelectorAll('.sb-req-tier').forEach((el) => (draft.requests[Number(el.dataset.i)].priorityTier = el.value.trim()));
    root.querySelectorAll('.sb-req-caps').forEach((el) => {
      draft.requests[Number(el.dataset.i)].requiredCapabilities = el.value.split(',').map((s) => s.trim()).filter(Boolean);
    });
    root.querySelectorAll('.sb-req-arr').forEach((el) => (draft.requests[Number(el.dataset.i)].arrivalOffsetSeconds = Number(el.value)));
    root.querySelectorAll('.sb-req-dur').forEach((el) => (draft.requests[Number(el.dataset.i)].serviceDurationSeconds = Number(el.value)));
  };

  root.querySelector('#sb-new-blank-btn')?.addEventListener('click', () => {
    draft = {
      scenarioId: '',
      name: 'New Custom Scenario',
      description: '',
      domainId: root.querySelector('#sb-domain')?.value || 'healthcare',
      resources: [{ resourceId: 'RES-1', displayName: 'Resource 1', capabilities: ['GENERAL'] }],
      requests: [{ requestId: 'REQ-1', label: 'Request 1', serviceCategory: 'GENERAL', priorityTier: 'STANDARD', requiredCapabilities: ['GENERAL'], arrivalOffsetSeconds: 0, serviceDurationSeconds: 120 }]
    };
    validationState = null;
    renderScenarioBuilder(root);
  });

  root.querySelector('#sb-reset-sample-btn')?.addEventListener('click', async () => {
    const domId = root.querySelector('#sb-domain').value;
    draft = await api.getSampleScenario(domId);
    draft.scenarioId = '';
    validationState = null;
    renderScenarioBuilder(root);
  });

  root.querySelector('#sb-add-res-btn')?.addEventListener('click', () => {
    syncDraftFromInputs();
    draft.resources.push({ resourceId: `RES-${draft.resources.length + 1}`, displayName: `Resource ${draft.resources.length + 1}`, capabilities: ['GENERAL'] });
    renderScenarioBuilder(root);
  });

  root.querySelector('#sb-add-req-btn')?.addEventListener('click', () => {
    syncDraftFromInputs();
    draft.requests.push({
      requestId: `REQ-${draft.requests.length + 1}`,
      label: `Request ${draft.requests.length + 1}`,
      serviceCategory: 'GENERAL',
      priorityTier: 'STANDARD',
      requiredCapabilities: ['GENERAL'],
      arrivalOffsetSeconds: draft.requests.length * 15,
      serviceDurationSeconds: 120
    });
    renderScenarioBuilder(root);
  });

  root.querySelectorAll('.sb-rm-res').forEach((b) =>
    b.addEventListener('click', () => {
      syncDraftFromInputs();
      draft.resources.splice(Number(b.dataset.i), 1);
      renderScenarioBuilder(root);
    })
  );

  root.querySelectorAll('.sb-rm-req').forEach((b) =>
    b.addEventListener('click', () => {
      syncDraftFromInputs();
      draft.requests.splice(Number(b.dataset.i), 1);
      renderScenarioBuilder(root);
    })
  );

  root.querySelector('#sb-validate-btn')?.addEventListener('click', async () => {
    syncDraftFromInputs();
    try {
      validationState = await api.validateScenario(draft);
      renderScenarioBuilder(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#sb-save-btn')?.addEventListener('click', async () => {
    syncDraftFromInputs();
    try {
      const saved = draft.scenarioId && !draft.scenarioId.startsWith('draft-')
        ? await api.updateScenario(draft.scenarioId, draft)
        : await api.createScenario(draft);
      draft = saved;
      validationState = { valid: true, errors: [] };
      showToast(`Saved scenario '${saved.name}'`);
      renderScenarioBuilder(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelectorAll('.sb-load-btn').forEach((el) =>
    el.addEventListener('click', () => {
      const found = scenarios.find((s) => s.scenarioId === el.dataset.id);
      if (found) {
        draft = structuredClone(found);
        validationState = null;
        renderScenarioBuilder(root);
      }
    })
  );

  root.querySelectorAll('.sb-dup-btn').forEach((el) =>
    el.addEventListener('click', async () => {
      try {
        await api.duplicateScenario(el.dataset.id, '');
        showToast('Scenario duplicated');
        renderScenarioBuilder(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );

  root.querySelectorAll('.sb-del-btn').forEach((el) =>
    el.addEventListener('click', async () => {
      try {
        await api.deleteScenario(el.dataset.id);
        showToast('Scenario deleted');
        renderScenarioBuilder(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );
}
