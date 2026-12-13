import { api } from '../api/client.js';
import { store, setGlobalStatus, refreshGlobalState } from '../state/store.js';
import { escapeHtml, fmtNum, fmtPct, fmtTime, showToast } from '../components/ui.js';

let statusFilter = 'ALL';
let searchQuery = '';
let allocating = false;
let showAddForms = false;

export async function renderCommandCentre(root) {
  const status = store.status || (await refreshGlobalState(true));
  const config = store.config;

  const schedOptions = (config?.schedulingPolicies || [])
    .map(
      (p) =>
        `<option value="${escapeHtml(p.id)}" ${p.id === status.activePolicy?.id ? 'selected' : ''}>${escapeHtml(p.displayName)}</option>`
    )
    .join('');

  const resOptions = (config?.resourceStrategies || [])
    .map(
      (p) =>
        `<option value="${escapeHtml(p.id)}" ${p.id === status.activeResourceStrategy?.id ? 'selected' : ''}>${escapeHtml(p.displayName)}</option>`
    )
    .join('');

  const m = status.metrics || {};
  const snapshot = status.snapshot || { requests: [], resources: [] };
  const filteredRequests = (snapshot.requests || []).filter((r) => {
    const matchStatus = statusFilter === 'ALL' || r.status === statusFilter;
    const q = searchQuery.trim().toLowerCase();
    const matchQ =
      !q ||
      r.requestId.toLowerCase().includes(q) ||
      (r.label || '').toLowerCase().includes(q) ||
      (r.serviceCategory || '').toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

  const hasRequests = (snapshot.requests || []).length > 0;

  root.innerHTML = `
    ${
      !hasRequests
        ? `
      <div id="cc-quickstart-card" class="quickstart-banner">
        <div>
          <strong style="font-size:14px;">Welcome to FairQueue Command Centre</strong>
          <div class="quickstart-steps">
            <span><span class="quickstart-step-num">1</span>Click <strong>Load Domain Sample</strong> to populate requests &amp; resources</span>
            <span><span class="quickstart-step-num">2</span>Click <strong>Allocate Next</strong> to run AFAS scoring</span>
            <span><span class="quickstart-step-num">3</span>Open <strong>Allocation Explorer</strong> to audit the math</span>
          </div>
        </div>
        <div class="toolbar">
          <button id="cc-qs-sample-btn" class="btn btn-primary btn-sm">Load Domain Sample</button>
          <button id="cc-qs-tour-btn" class="btn btn-secondary btn-sm">Take Page Tour</button>
        </div>
      </div>`
        : ''
    }

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">Waiting / Total</div>
        <div class="kpi-value">${m.waitingRequests ?? 0} <span class="muted" style="font-size:14px;">/ ${m.totalRequests ?? 0}</span></div>
        <div class="kpi-meta">${m.assignedRequests ?? 0} assigned &bull; ${m.servingRequests ?? 0} serving</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Completed</div>
        <div class="kpi-value">${m.completedRequests ?? 0}</div>
        <div class="kpi-meta">${m.cancelledRequests ?? 0} cancelled &bull; ${m.expiredRequests ?? 0} expired</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Avg / Max Wait</div>
        <div class="kpi-value">${fmtNum(m.averageWaitingSeconds, 1)}s</div>
        <div class="kpi-meta">Max: ${fmtNum(m.maxWaitingSeconds, 1)}s</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Resource Utilization</div>
        <div class="kpi-value">${fmtPct(m.availableCapacityUtilizationRatio ?? m.resourceUtilizationRatio, 1)}</div>
        <div class="kpi-meta">${m.availableResources ?? 0} avail &bull; ${m.busyResources ?? 0} busy &bull; ${m.offlineResources ?? 0} offline</div>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Engine Controls &amp; Allocation</h2>
        <div class="toolbar">
          <button id="cc-toggle-forms-btn" class="btn btn-secondary btn-sm">${showAddForms ? 'Hide Add Forms' : '+ Add Request / Resource'}</button>
          <button id="cc-sample-btn" class="btn btn-secondary btn-sm">Load Domain Sample</button>
          <button id="cc-reset-btn" class="btn btn-danger btn-sm">Reset Queue</button>
          <button id="cc-allocate-next-btn" class="btn btn-primary" data-fq-component="cc-allocate-next">
            Allocate Next &rarr;
          </button>
        </div>
      </div>
      <div class="card-body">
        <div class="form-row">
          <div class="field">
            <label for="cc-sched-select">Scheduling Policy</label>
            <select id="cc-sched-select" class="select" data-fq-component="cc-policy-selector">${schedOptions}</select>
          </div>
          <div class="field">
            <label for="cc-res-select">Resource Selection Strategy</label>
            <select id="cc-res-select" class="select">${resOptions}</select>
          </div>
          <div class="field">
            <label>Aging &amp; Fairness Parameters</label>
            <div class="input mono" style="background:var(--bg-subtle);">
              Saturation: ${status.agingSaturationSeconds}s &bull; Max Debt: ${status.maxDebt} &bull; Step: +${status.debtIncrementStep}
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="grid-2" ${showAddForms ? '' : 'hidden'}>
      <div class="card">
        <div class="card-header"><h2 class="card-title">Register Request</h2></div>
        <div class="card-body">
          <form id="cc-req-form">
            <div class="form-row">
              <div class="field">
                <label for="cc-req-id">Request ID</label>
                <input id="cc-req-id" class="input mono" required value="${escapeHtml(status.suggestedNextRequestId || 'REQ-001')}" />
              </div>
              <div class="field">
                <label for="cc-req-cat">Service Category</label>
                <input id="cc-req-cat" class="input" required value="GENERAL" />
              </div>
            </div>
            <div class="form-row">
              <div class="field">
                <label for="cc-req-label">Label</label>
                <input id="cc-req-label" class="input" placeholder="e.g., Patient Triage" />
              </div>
              <div class="field">
                <label for="cc-req-caps">Required Capabilities (comma-sep)</label>
                <input id="cc-req-caps" class="input mono" value="GENERAL" />
              </div>
            </div>
            <div class="form-row">
              <div class="field">
                <label for="cc-req-urg">Normalized Urgency [0.0 &ndash; 1.0]</label>
                <input id="cc-req-urg" class="input mono" type="number" step="0.05" min="0" max="1" value="0.50" required />
              </div>
              <div class="field" style="justify-content:flex-end;">
                <button type="submit" class="btn btn-primary">Register Request</button>
              </div>
            </div>
          </form>
        </div>
      </div>

      <div class="card">
        <div class="card-header"><h2 class="card-title">Register Service Resource</h2></div>
        <div class="card-body">
          <form id="cc-res-form">
            <div class="form-row">
              <div class="field">
                <label for="cc-res-id">Resource ID</label>
                <input id="cc-res-id" class="input mono" required value="${escapeHtml(status.suggestedNextResourceId || 'RES-01')}" />
              </div>
              <div class="field">
                <label for="cc-res-name">Display Name</label>
                <input id="cc-res-name" class="input" required value="Service Desk 1" />
              </div>
            </div>
            <div class="form-row">
              <div class="field">
                <label for="cc-res-caps">Capabilities (comma-sep)</label>
                <input id="cc-res-caps" class="input mono" value="GENERAL" />
              </div>
              <div class="field" style="justify-content:flex-end;">
                <button type="submit" class="btn btn-secondary">Register Resource</button>
              </div>
            </div>
          </form>
        </div>
      </div>
    </div>

    <div class="card" data-fq-component="cc-queue-table">
      <div class="card-header">
        <h2 class="card-title">Live Queue (${filteredRequests.length})</h2>
        <div class="toolbar">
          <input id="cc-search-input" class="input" style="width:190px;" placeholder="Search ID, label, category..." value="${escapeHtml(searchQuery)}" />
          <select id="cc-status-filter" class="select" style="width:140px;">
            ${['ALL', 'WAITING', 'ASSIGNED', 'SERVING', 'COMPLETED', 'CANCELLED', 'EXPIRED']
              .map((s) => `<option value="${s}" ${statusFilter === s ? 'selected' : ''}>${s}</option>`)
              .join('')}
          </select>
        </div>
      </div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>ID</th>
              <th>Label / Category</th>
              <th>Capabilities</th>
              <th>U(i)</th>
              <th>A(i)</th>
              <th>Debt F(i)</th>
              <th>Wait</th>
              <th>Status</th>
              <th>Resource</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            ${
              filteredRequests.length === 0
                ? `<tr><td colspan="10" class="muted" style="text-align:center;padding:20px;">No requests match the current filter. Load a domain sample or register a request above.</td></tr>`
                : filteredRequests
                    .map(
                      (r) => `
                  <tr>
                    <td class="mono"><strong>${escapeHtml(r.requestId)}</strong></td>
                    <td>
                      <div>${escapeHtml(r.label || r.requestId)}</div>
                      <div class="muted" style="font-size:11px;">${escapeHtml(r.serviceCategory)}</div>
                    </td>
                    <td class="mono" style="font-size:11.5px;">${escapeHtml((r.requiredCapabilities || []).join(', '))}</td>
                    <td class="mono">${fmtNum(r.normalizedUrgency, 2)}</td>
                    <td class="mono">${fmtNum(r.agingPreview, 2)}</td>
                    <td class="mono">${r.fairnessDebt}</td>
                    <td class="mono">${fmtNum(r.waitingSeconds, 1)}s</td>
                    <td><span class="badge badge-${escapeHtml(r.status)}">${escapeHtml(r.status)}</span></td>
                    <td class="mono">${escapeHtml(r.assignedResourceId || '—')}</td>
                    <td>
                      <div class="toolbar">
                        ${r.status === 'ASSIGNED' ? `<button class="btn btn-sm btn-primary cc-act" data-act="start" data-id="${escapeHtml(r.requestId)}">Start</button>` : ''}
                        ${r.status === 'SERVING' ? `<button class="btn btn-sm btn-primary cc-act" data-act="complete" data-id="${escapeHtml(r.requestId)}">Complete</button>` : ''}
                        ${['WAITING', 'ASSIGNED', 'SERVING'].includes(r.status) ? `<button class="btn btn-sm btn-danger cc-act" data-act="cancel" data-id="${escapeHtml(r.requestId)}">Cancel</button>` : ''}
                        ${r.status === 'WAITING' ? `<button class="btn btn-sm btn-secondary cc-act" data-act="expire" data-id="${escapeHtml(r.requestId)}">Expire</button>` : ''}
                      </div>
                    </td>
                  </tr>`
                    )
                    .join('')
            }
          </tbody>
        </table>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <div class="card-header"><h2 class="card-title">Service Resources (${(snapshot.resources || []).length})</h2></div>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>ID</th>
                <th>Name</th>
                <th>Capabilities</th>
                <th>Status</th>
                <th>Completed</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              ${
                (snapshot.resources || []).length === 0
                  ? `<tr><td colspan="6" class="muted" style="text-align:center;padding:16px;">No resources registered.</td></tr>`
                  : (snapshot.resources || [])
                      .map(
                        (res) => `
                    <tr>
                      <td class="mono"><strong>${escapeHtml(res.resourceId)}</strong></td>
                      <td>${escapeHtml(res.displayName)}</td>
                      <td class="mono" style="font-size:11.5px;">${escapeHtml((res.capabilities || []).join(', '))}</td>
                      <td><span class="badge badge-${escapeHtml(res.status)}">${escapeHtml(res.status)}</span></td>
                      <td class="mono">${res.completedCount}</td>
                      <td>
                        ${
                          res.status === 'AVAILABLE'
                            ? `<button class="btn btn-sm btn-secondary cc-res-toggle" data-id="${escapeHtml(res.resourceId)}" data-next="OFFLINE">Set Offline</button>`
                            : res.status === 'OFFLINE'
                              ? `<button class="btn btn-sm btn-primary cc-res-toggle" data-id="${escapeHtml(res.resourceId)}" data-next="AVAILABLE">Set Available</button>`
                              : `<span class="muted mono" style="font-size:11px;">Serving ${escapeHtml(res.currentRequestId || '')}</span>`
                        }
                      </td>
                    </tr>`
                      )
                      .join('')
              }
            </tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <div class="card-header"><h2 class="card-title">Engine Activity Feed</h2></div>
        <div class="card-body" style="max-height:260px;overflow-y:auto;">
          ${
            (status.activityLog || []).length === 0
              ? `<p class="muted">No activity recorded yet.</p>`
              : `<ul style="margin:0;padding-left:18px;font-size:12.5px;">${(status.activityLog || [])
                  .slice(0, 25)
                  .map((line) => `<li style="margin-bottom:4px;">${escapeHtml(line)}</li>`)
                  .join('')}</ul>`
          }
        </div>
      </div>
    </div>
  `;

  // Bindings
  root.querySelector('#cc-sched-select')?.addEventListener('change', async (e) => {
    try {
      const updated = await api.updatePolicies({ schedulingPolicyId: e.target.value });
      setGlobalStatus(updated);
      showToast(`Switched scheduling policy to ${updated.activePolicy?.name}`);
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-res-select')?.addEventListener('change', async (e) => {
    try {
      const updated = await api.updatePolicies({ resourceSelectionPolicyId: e.target.value });
      setGlobalStatus(updated);
      showToast(`Switched resource strategy to ${updated.activeResourceStrategy?.name}`);
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-toggle-forms-btn')?.addEventListener('click', () => {
    showAddForms = !showAddForms;
    renderCommandCentre(root);
  });

  root.querySelector('#cc-qs-sample-btn')?.addEventListener('click', () => {
    root.querySelector('#cc-sample-btn')?.click();
  });

  root.querySelector('#cc-qs-tour-btn')?.addEventListener('click', () => {
    document.getElementById('page-tour-btn')?.click();
  });

  root.querySelector('#cc-sample-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.loadSample();
      setGlobalStatus(updated);
      showToast('Loaded domain illustrative sample');
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-reset-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.resetSession();
      setGlobalStatus(updated);
      showToast('Operational queue reset');
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-allocate-next-btn')?.addEventListener('click', async (e) => {
    if (allocating) return;
    allocating = true;
    e.currentTarget.disabled = true;
    try {
      const key = `alloc-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
      const res = await api.allocateNext(key);
      showToast(res.explanation || `Allocation outcome: ${res.outcome}`);
      await refreshGlobalState();
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      allocating = false;
    }
  });

  root.querySelector('#cc-req-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await api.registerRequest({
        requestId: root.querySelector('#cc-req-id').value.trim(),
        serviceCategory: root.querySelector('#cc-req-cat').value.trim(),
        label: root.querySelector('#cc-req-label').value.trim(),
        rawCapabilities: root.querySelector('#cc-req-caps').value.trim(),
        normalizedUrgency: Number(root.querySelector('#cc-req-urg').value)
      });
      showToast('Request registered');
      await refreshGlobalState();
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-res-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await api.registerResource({
        resourceId: root.querySelector('#cc-res-id').value.trim(),
        displayName: root.querySelector('#cc-res-name').value.trim(),
        rawCapabilities: root.querySelector('#cc-res-caps').value.trim()
      });
      showToast('Resource registered');
      await refreshGlobalState();
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-search-input')?.addEventListener('input', (e) => {
    searchQuery = e.target.value;
    renderCommandCentre(root);
  });

  root.querySelector('#cc-status-filter')?.addEventListener('change', (e) => {
    statusFilter = e.target.value;
    renderCommandCentre(root);
  });

  root.querySelectorAll('.cc-act').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const { act, id } = btn.dataset;
      try {
        if (act === 'start') await api.startRequest(id);
        else if (act === 'complete') await api.completeRequest(id);
        else if (act === 'cancel') await api.cancelRequest(id);
        else if (act === 'expire') await api.expireRequest(id);
        showToast(`${act.toUpperCase()} executed for ${id}`);
        await refreshGlobalState();
        renderCommandCentre(root);
      } catch (err) {
        showToast(err.message, true);
      }
    });
  });

  root.querySelectorAll('.cc-res-toggle').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api.updateResourceStatus(btn.dataset.id, btn.dataset.next);
        showToast(`Resource ${btn.dataset.id} -> ${btn.dataset.next}`);
        await refreshGlobalState();
        renderCommandCentre(root);
      } catch (err) {
        showToast(err.message, true);
      }
    });
  });
}
