import { api } from '../api/client.js';
import { store, setGlobalStatus, refreshGlobalState } from '../state/store.js';
import { escapeHtml, fmtNum, fmtPct, infoTip, openModal, showToast } from '../components/ui.js';

let activeTab = 'queue';
let statusFilter = 'ALL';
let searchQuery = '';
let allocating = false;

export async function renderCommandCentre(root) {
  const status = store.status || (await refreshGlobalState(true));
  const config = store.config;

  const m = status.metrics || {};
  const snapshot = status.snapshot || { requests: [], resources: [] };
  const requests = snapshot.requests || [];
  const resources = snapshot.resources || [];
  const hasRequests = requests.length > 0;

  const filteredRequests = requests.filter((r) => {
    const matchStatus = statusFilter === 'ALL' || r.status === statusFilter;
    const q = searchQuery.trim().toLowerCase();
    const matchQ =
      !q ||
      r.requestId.toLowerCase().includes(q) ||
      (r.label || '').toLowerCase().includes(q) ||
      (r.serviceCategory || '').toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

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

  const domainOptions = (config?.domains || [])
    .map(
      (d) =>
        `<option value="${escapeHtml(d.domainId)}" ${d.domainId === status.activeDomain?.domainId ? 'selected' : ''}>${escapeHtml(d.domainName.split('/')[0].trim())}</option>`
    )
    .join('');

  root.innerHTML = `
    ${
      !hasRequests
        ? `
      <div id="cc-quickstart-card" class="quickstart-banner">
        <div>
          <strong style="font-size:14px;color:var(--bg-sidebar);">Demo Guide (3 Quick Steps)</strong>
          <div class="quickstart-steps">
            <span><span class="quickstart-step-num">1</span><strong>Load Sample</strong> populates realistic requests</span>
            <span><span class="quickstart-step-num">2</span><strong>Allocate Next</strong> runs AFAS scoring in Java</span>
            <span><span class="quickstart-step-num">3</span><strong>See Decision Math</strong> audits why the winner won</span>
          </div>
        </div>
        <div class="toolbar">
          <button id="cc-qs-sample-btn" class="btn btn-primary btn-sm">1. Load Sample</button>
          <button id="cc-qs-tour-btn" class="btn btn-secondary btn-sm">? Page Tour</button>
        </div>
      </div>`
        : ''
    }

    <div class="kpi-grid">
      <div class="kpi-card kpi-royal">
        <div class="kpi-label">Waiting in Queue ${infoTip('Requests currently waiting to be assigned to a compatible resource.')}</div>
        <div class="kpi-value">${m.waitingRequests ?? 0}</div>
        <div class="kpi-meta">${m.assignedRequests ?? 0} assigned &bull; ${m.servingRequests ?? 0} serving</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Completed ${infoTip('Requests that finished service and released their resource.')}</div>
        <div class="kpi-value">${m.completedRequests ?? 0}</div>
        <div class="kpi-meta">${m.totalRequests ?? 0} total requests</div>
      </div>
      <div class="kpi-card kpi-maroon">
        <div class="kpi-label">Average Wait ${infoTip('Mean waiting duration from arrival until assignment or current time.')}</div>
        <div class="kpi-value">${fmtNum(m.averageWaitingSeconds, 1)}s</div>
        <div class="kpi-meta">Max: ${fmtNum(m.maxWaitingSeconds, 1)}s</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Available Resources ${infoTip('Service desks/staff ready to take a request (excluding OFFLINE/BUSY).')}</div>
        <div class="kpi-value">${m.availableResources ?? 0} <span class="muted" style="font-size:14px;">/ ${m.totalResources ?? 0}</span></div>
        <div class="kpi-meta">Util: ${fmtPct(m.availableCapacityUtilizationRatio ?? m.resourceUtilizationRatio, 0)}</div>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <div class="toolbar">
          <select id="cc-quick-domain" class="select" style="width:155px;" title="Switch demo domain & load sample">
            ${domainOptions}
          </select>
          <button id="cc-allocate-next-btn" class="btn btn-primary" data-fq-component="cc-allocate-next">
            Allocate Next &rarr;
          </button>
          <button id="cc-sample-btn" class="btn btn-secondary btn-sm">Load Sample</button>
          <button id="cc-new-req-btn" class="btn btn-secondary btn-sm">+ Request</button>
          <button id="cc-new-res-btn" class="btn btn-secondary btn-sm">+ Resource</button>
          ${(snapshot.decisionCount || 0) > 0 ? `<a href="#/allocation-explorer" class="btn btn-accent-outline btn-sm">See Decision Math &rarr;</a>` : ''}
        </div>
        <button id="cc-reset-btn" class="btn btn-danger btn-sm">Reset</button>
      </div>

      <div class="tab-bar" role="tablist">
        <button class="tab-btn ${activeTab === 'queue' ? 'active' : ''}" data-tab="queue">Queue (${requests.length})</button>
        <button class="tab-btn ${activeTab === 'resources' ? 'active' : ''}" data-tab="resources">Resources (${resources.length})</button>
        <button class="tab-btn ${activeTab === 'policy' ? 'active' : ''}" data-tab="policy">Policy &amp; Settings</button>
        <button class="tab-btn ${activeTab === 'activity' ? 'active' : ''}" data-tab="activity">Activity</button>
      </div>

      ${
        activeTab === 'queue'
          ? `
        <div style="padding:10px 18px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;" data-fq-component="cc-queue-table">
          <div class="toolbar">
            ${['ALL', 'WAITING', 'ASSIGNED', 'SERVING', 'COMPLETED']
              .map(
                (s) =>
                  `<button class="btn btn-sm ${statusFilter === s ? 'btn-primary' : 'btn-ghost'} cc-pill-filter" data-status="${s}">${s === 'ALL' ? 'All' : s.charAt(0) + s.slice(1).toLowerCase()}</button>`
              )
              .join('')}
          </div>
          <input id="cc-search-input" class="input" style="width:210px;" placeholder="Search request..." value="${escapeHtml(searchQuery)}" />
        </div>
        <div class="chart-caption" style="margin:10px 18px;">
          <strong>What this table signifies:</strong> Live requests in the Java queue engine. Watch <strong>Wait</strong> &amp; <strong>Debt</strong> grow while <code>WAITING</code>, then step requests from <code>ASSIGNED</code> &rarr; <code>SERVING</code> &rarr; <code>COMPLETED</code>.
        </div>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Request</th>
                <th>Status</th>
                <th>Wait ${infoTip('Seconds waiting in queue')} &bull; U ${infoTip('Normalized Urgency [0-1]')} &bull; Debt ${infoTip('Times bypassed while waiting')}</th>
                <th>Resource</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              ${
                filteredRequests.length === 0
                  ? `<tr><td colspan="5" class="muted" style="text-align:center;padding:28px;">No requests match. Click <strong>Load Sample</strong> or <strong>+ Request</strong> above.</td></tr>`
                  : filteredRequests
                      .map(
                        (r) => `
                    <tr>
                      <td>
                        <div><strong class="mono">${escapeHtml(r.requestId)}</strong> &middot; ${escapeHtml(r.label || r.serviceCategory)}</div>
                        <div class="muted" style="font-size:11.5px;">${escapeHtml(r.serviceCategory)} &bull; Needs: <span class="mono">${escapeHtml((r.requiredCapabilities || []).join(', '))}</span></div>
                      </td>
                      <td><span class="badge badge-${escapeHtml(r.status)}">${escapeHtml(r.status)}</span></td>
                      <td class="mono" style="font-size:12px;">
                        ${fmtNum(r.waitingSeconds, 1)}s &bull; U=${fmtNum(r.normalizedUrgency, 2)} &bull; Debt=${r.fairnessDebt}
                      </td>
                      <td class="mono">${escapeHtml(r.assignedResourceId || '—')}</td>
                      <td>
                        <div class="toolbar">
                          ${r.status === 'ASSIGNED' ? `<button class="btn btn-sm btn-primary cc-act" data-act="start" data-id="${escapeHtml(r.requestId)}">Start Service</button>` : ''}
                          ${r.status === 'SERVING' ? `<button class="btn btn-sm btn-primary cc-act" data-act="complete" data-id="${escapeHtml(r.requestId)}">Complete</button>` : ''}
                          ${['WAITING', 'ASSIGNED', 'SERVING'].includes(r.status) ? `<button class="btn btn-sm btn-ghost cc-act" data-act="cancel" data-id="${escapeHtml(r.requestId)}">Cancel</button>` : ''}
                        </div>
                      </td>
                    </tr>`
                      )
                      .join('')
              }
            </tbody>
          </table>
        </div>`
          : ''
      }

      ${
        activeTab === 'resources'
          ? `
        <div class="chart-caption" style="margin:12px 18px;">
          <strong>What this table signifies:</strong> Available service desks/staff and their capabilities. A request can only be assigned to a resource that has all of its required capabilities and is <code>AVAILABLE</code>.
        </div>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Resource</th>
                <th>Capabilities</th>
                <th>Status</th>
                <th>Completed</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              ${
                resources.length === 0
                  ? `<tr><td colspan="5" class="muted" style="text-align:center;padding:28px;">No resources registered. Click <strong>Load Sample</strong> or <strong>+ Resource</strong>.</td></tr>`
                  : resources
                      .map(
                        (res) => `
                    <tr>
                      <td><strong class="mono">${escapeHtml(res.resourceId)}</strong> &middot; ${escapeHtml(res.displayName)}</td>
                      <td class="mono" style="font-size:12px;">${escapeHtml((res.capabilities || []).join(', '))}</td>
                      <td><span class="badge badge-${escapeHtml(res.status)}">${escapeHtml(res.status)}</span></td>
                      <td class="mono">${res.completedCount}</td>
                      <td>
                        ${
                          res.status === 'AVAILABLE'
                            ? `<button class="btn btn-sm btn-secondary cc-res-toggle" data-id="${escapeHtml(res.resourceId)}" data-next="OFFLINE">Set Offline</button>`
                            : res.status === 'OFFLINE'
                              ? `<button class="btn btn-sm btn-primary cc-res-toggle" data-id="${escapeHtml(res.resourceId)}" data-next="AVAILABLE">Set Available</button>`
                              : `<span class="muted mono" style="font-size:11.5px;">Serving ${escapeHtml(res.currentRequestId || '')}</span>`
                        }
                      </td>
                    </tr>`
                      )
                      .join('')
              }
            </tbody>
          </table>
        </div>`
          : ''
      }

      ${
        activeTab === 'policy'
          ? `
        <div class="card-body">
          <div class="form-row">
            <div class="field">
              <label for="cc-sched-select">Scheduling Policy ${infoTip('Algorithm used to rank eligible WAITING requests during Allocate Next.')}</label>
              <select id="cc-sched-select" class="select" data-fq-component="cc-policy-selector">${schedOptions}</select>
            </div>
            <div class="field">
              <label for="cc-res-select">Resource Strategy ${infoTip('Rule used to pick among multiple compatible AVAILABLE resources.')}</label>
              <select id="cc-res-select" class="select">${resOptions}</select>
            </div>
            <div class="field">
              <label>Aging &amp; Fairness Parameters ${infoTip('Saturation = wait seconds for A(i)=1.0. Max Debt = bypass cap.')}</label>
              <div class="input mono" style="background:var(--bg-subtle);">
                Saturation: ${status.agingSaturationSeconds}s &bull; Max Debt: ${status.maxDebt} &bull; Step: +${status.debtIncrementStep}
              </div>
            </div>
          </div>
          <p class="muted" style="margin:6px 0 0;font-size:12.5px;">
            Customize weights in <a href="#/ahp-policy-studio" style="color:var(--accent);font-weight:600;">Domains &amp; AHP &rarr; AHP Weight Studio</a>.
          </p>
        </div>`
          : ''
      }

      ${
        activeTab === 'activity'
          ? `
        <div class="card-body">
          ${
            (status.activityLog || []).length === 0
              ? `<p class="muted">No activity recorded yet.</p>`
              : `<ul style="margin:0;padding-left:18px;font-size:12.5px;">${(status.activityLog || [])
                  .slice(0, 20)
                  .map((line) => `<li style="margin-bottom:5px;">${escapeHtml(line)}</li>`)
                  .join('')}</ul>`
          }
        </div>`
          : ''
      }
    </div>
  `;

  root.querySelectorAll('.tab-btn').forEach((btn) =>
    btn.addEventListener('click', () => {
      activeTab = btn.dataset.tab;
      renderCommandCentre(root);
    })
  );

  root.querySelectorAll('.cc-pill-filter').forEach((btn) =>
    btn.addEventListener('click', () => {
      statusFilter = btn.dataset.status;
      renderCommandCentre(root);
    })
  );

  root.querySelector('#cc-search-input')?.addEventListener('input', (e) => {
    searchQuery = e.target.value;
    renderCommandCentre(root);
  });

  root.querySelector('#cc-quick-domain')?.addEventListener('change', async (e) => {
    try {
      const updated = await api.activateDomain(e.target.value, true);
      setGlobalStatus(updated);
      showToast(`Switched to ${updated.activeDomain?.domainName?.split('/')[0]?.trim()} sample`);
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-qs-sample-btn')?.addEventListener('click', () => root.querySelector('#cc-sample-btn')?.click());
  root.querySelector('#cc-qs-tour-btn')?.addEventListener('click', () => document.getElementById('page-tour-btn')?.click());

  root.querySelector('#cc-sample-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.loadSample();
      setGlobalStatus(updated);
      showToast('Loaded domain sample');
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-reset-btn')?.addEventListener('click', async () => {
    try {
      const updated = await api.resetSession();
      setGlobalStatus(updated);
      showToast('Queue reset');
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
      if (res.allocated && res.decisionRecord) {
        showToast(`Assigned ${res.decisionRecord.selectedRequestId} → ${res.decisionRecord.selectedResourceId}`);
      } else {
        showToast(`No allocation: ${res.outcome}`);
      }
      await refreshGlobalState();
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      allocating = false;
    }
  });

  root.querySelector('#cc-new-req-btn')?.addEventListener('click', () => {
    openModal({
      title: 'New Queue Request',
      bodyHtml: `
        <form id="mod-req-form">
          <div class="form-row">
            <div class="field"><label>Request ID</label><input id="m-req-id" class="input mono" required value="${escapeHtml(status.suggestedNextRequestId || 'REQ-001')}" /></div>
            <div class="field"><label>Category</label><input id="m-req-cat" class="input" required value="GENERAL" /></div>
          </div>
          <div class="form-row">
            <div class="field"><label>Label</label><input id="m-req-label" class="input" placeholder="e.g., Patient Triage" /></div>
            <div class="field"><label>Required Capabilities</label><input id="m-req-caps" class="input mono" value="GENERAL" /></div>
          </div>
          <div class="field"><label>Normalized Urgency [0.0 – 1.0]</label><input id="m-req-urg" class="input mono" type="number" step="0.05" min="0" max="1" value="0.50" required /></div>
        </form>
      `,
      footerHtml: `<button class="btn btn-primary" id="m-req-submit">Add Request</button>`,
      onMount: (body, footer, close) => {
        footer.querySelector('#m-req-submit').addEventListener('click', async () => {
          try {
            const reqId = body.querySelector('#m-req-id').value.trim();
            await api.registerRequest({
              requestId: reqId,
              serviceCategory: body.querySelector('#m-req-cat').value.trim(),
              label: body.querySelector('#m-req-label').value.trim(),
              rawCapabilities: body.querySelector('#m-req-caps').value.trim(),
              normalizedUrgency: Number(body.querySelector('#m-req-urg').value)
            });
            close();
            showToast(`Added request ${reqId}`);
            await refreshGlobalState();
            renderCommandCentre(root);
          } catch (err) {
            showToast(err.message, true);
          }
        });
      }
    });
  });

  root.querySelector('#cc-new-res-btn')?.addEventListener('click', () => {
    openModal({
      title: 'New Service Resource',
      bodyHtml: `
        <form id="mod-res-form">
          <div class="form-row">
            <div class="field"><label>Resource ID</label><input id="m-res-id" class="input mono" required value="${escapeHtml(status.suggestedNextResourceId || 'RES-01')}" /></div>
            <div class="field"><label>Display Name</label><input id="m-res-name" class="input" required value="Service Desk 1" /></div>
          </div>
          <div class="field"><label>Capabilities (comma-sep)</label><input id="m-res-caps" class="input mono" value="GENERAL" /></div>
        </form>
      `,
      footerHtml: `<button class="btn btn-primary" id="m-res-submit">Add Resource</button>`,
      onMount: (body, footer, close) => {
        footer.querySelector('#m-res-submit').addEventListener('click', async () => {
          try {
            const resId = body.querySelector('#m-res-id').value.trim();
            await api.registerResource({
              resourceId: resId,
              displayName: body.querySelector('#m-res-name').value.trim(),
              rawCapabilities: body.querySelector('#m-res-caps').value.trim()
            });
            close();
            showToast(`Added resource ${resId}`);
            await refreshGlobalState();
            renderCommandCentre(root);
          } catch (err) {
            showToast(err.message, true);
          }
        });
      }
    });
  });

  root.querySelector('#cc-sched-select')?.addEventListener('change', async (e) => {
    try {
      const updated = await api.updatePolicies({ schedulingPolicyId: e.target.value });
      setGlobalStatus(updated);
      showToast(`Policy: ${updated.activePolicy?.name}`);
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#cc-res-select')?.addEventListener('change', async (e) => {
    try {
      const updated = await api.updatePolicies({ resourceSelectionPolicyId: e.target.value });
      setGlobalStatus(updated);
      showToast(`Strategy: ${updated.activeResourceStrategy?.name}`);
      renderCommandCentre(root);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelectorAll('.cc-act').forEach((btn) =>
    btn.addEventListener('click', async () => {
      const { act, id } = btn.dataset;
      try {
        if (act === 'start') await api.startRequest(id);
        else if (act === 'complete') await api.completeRequest(id);
        else if (act === 'cancel') await api.cancelRequest(id);
        showToast(`${id}: ${act}`);
        await refreshGlobalState();
        renderCommandCentre(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );

  root.querySelectorAll('.cc-res-toggle').forEach((btn) =>
    btn.addEventListener('click', async () => {
      try {
        await api.updateResourceStatus(btn.dataset.id, btn.dataset.next);
        showToast(`${btn.dataset.id} → ${btn.dataset.next}`);
        await refreshGlobalState();
        renderCommandCentre(root);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );
}
