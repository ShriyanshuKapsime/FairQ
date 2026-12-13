import { api } from '../api/client.js';
import { escapeHtml, fmtNum, fmtTime } from '../components/ui.js';
import { renderHubNav, AUDIT_TABS } from '../components/subnav.js';

let selectedOpportunity = null;

export async function renderAllocationExplorer(root) {
  const { decisions = [] } = await api.getDecisionHistory();
  if (decisions.length > 0 && !decisions.some((d) => d.opportunityNumber === selectedOpportunity)) {
    selectedOpportunity = decisions[0].opportunityNumber;
  }
  const active = decisions.find((d) => d.opportunityNumber === selectedOpportunity) || null;

  root.innerHTML = `
    ${renderHubNav(AUDIT_TABS, '#/allocation-explorer')}
    <div class="grid-sidebar-main">
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Allocation Opportunities (${decisions.length})</h2>
        </div>
        <div class="card-body" style="padding:8px;max-height:70vh;overflow-y:auto;">
          ${
            decisions.length === 0
              ? `<p class="muted" style="padding:12px;">No allocation decisions recorded yet. Run <strong>Allocate Next</strong> in Command Centre.</p>`
              : decisions
                  .map(
                    (d) => `
                  <button class="companion-item-btn ae-opp-btn" data-opp="${d.opportunityNumber}"
                    style="width:100%;margin-bottom:6px;${d.opportunityNumber === selectedOpportunity ? 'border-color:var(--accent);background:#f0fdfa;' : ''}">
                    <div style="display:flex;justify-content:space-between;">
                      <strong class="mono">#${d.opportunityNumber}</strong>
                      <span class="muted mono" style="font-size:11px;">${fmtTime(d.timestamp)}</span>
                    </div>
                    <div style="font-size:12px;margin-top:2px;">
                      Winner: <strong class="mono">${escapeHtml(d.selectedRequestId || 'None')}</strong> &rarr; <span class="mono">${escapeHtml(d.selectedResourceId || '—')}</span>
                    </div>
                    <div class="muted" style="font-size:11px;">${escapeHtml(d.schedulingPolicyName)}</div>
                  </button>`
                  )
                  .join('')
          }
        </div>
      </div>

      <div>
        ${
          !active
            ? `<div class="card"><div class="card-body muted">Select an allocation opportunity on the left to inspect its Java candidate score breakdown.</div></div>`
            : `
          <div class="card">
            <div class="card-header">
              <h2 class="card-title">Opportunity #${active.opportunityNumber} &mdash; Audit Record</h2>
              <span class="badge badge-info">${escapeHtml(active.schedulingPolicyName)}</span>
            </div>
            <div class="card-body">
              <p style="margin-top:0;">${escapeHtml(active.reason)}</p>
              <div class="kpi-grid">
                <div class="kpi-card">
                  <div class="kpi-label">Selected Request</div>
                  <div class="kpi-value" style="font-size:17px;">${escapeHtml(active.selectedRequestId || '—')}</div>
                  <div class="kpi-meta">Resource: ${escapeHtml(active.selectedResourceId || '—')}</div>
                </div>
                <div class="kpi-card">
                  <div class="kpi-label">Eligible / Ineligible</div>
                  <div class="kpi-value" style="font-size:17px;">${(active.eligibleRequestIds || []).length} / ${(active.ineligibleRequestIds || []).length}</div>
                  <div class="kpi-meta">${(active.availableResourceIds || []).length} available resources</div>
                </div>
                <div class="kpi-card">
                  <div class="kpi-label">Bypassed Eligible</div>
                  <div class="kpi-value" style="font-size:17px;">${(active.bypassedEligibleRequestIds || []).length}</div>
                  <div class="kpi-meta">Fairness debt updated centrally</div>
                </div>
              </div>
            </div>
          </div>

          <div class="card">
            <div class="card-header"><h2 class="card-title">Candidate Score Breakdown (S = wU&middot;U + wA&middot;A + wF&middot;F)</h2></div>
            <div class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Rank</th>
                    <th>Request</th>
                    <th>U(i)</th>
                    <th>A(i)</th>
                    <th>F(i) [Raw Debt]</th>
                    <th>Weights (wU/wA/wF)</th>
                    <th>Final Score</th>
                    <th>Compatible Resources</th>
                  </tr>
                </thead>
                <tbody>
                  ${(active.candidateBreakdowns || [])
                    .map(
                      (c) => `
                    <tr class="${c.selected ? 'selected-row' : ''}">
                      <td class="mono"><strong>#${c.rank}</strong> ${c.selected ? '<span class="badge badge-SERVING">SELECTED</span>' : ''}</td>
                      <td class="mono"><strong>${escapeHtml(c.requestId)}</strong></td>
                      <td class="mono">${fmtNum(c.urgencyValue, 3)}</td>
                      <td class="mono">${fmtNum(c.agingValue, 3)}</td>
                      <td class="mono">${fmtNum(c.fairnessDebtValue, 3)} [${c.rawDebtAtDecision}]</td>
                      <td class="mono">${fmtNum(c.urgencyWeight, 2)} / ${fmtNum(c.agingWeight, 2)} / ${fmtNum(c.fairnessWeight, 2)}</td>
                      <td class="mono"><strong>${fmtNum(c.finalScore, 4)}</strong></td>
                      <td class="mono" style="font-size:11.5px;">${escapeHtml((c.compatibleResourceIds || []).join(', '))}</td>
                    </tr>`
                    )
                    .join('')}
                </tbody>
              </table>
            </div>
          </div>

          ${
            (active.bypassedDebtUpdates || []).length > 0 || Object.keys(active.ineligibleReasons || {}).length > 0
              ? `
            <div class="grid-2">
              <div class="card">
                <div class="card-header"><h2 class="card-title">Bypassed Debt Updates</h2></div>
                <div class="card-body">
                  ${
                    (active.bypassedDebtUpdates || []).length === 0
                      ? `<span class="muted">None</span>`
                      : `<ul class="mono" style="margin:0;padding-left:18px;font-size:12px;">${active.bypassedDebtUpdates
                          .map((u) => `<li>${escapeHtml(u.requestId)}: ${u.debtBefore} &rarr; ${u.debtAfter}</li>`)
                          .join('')}</ul>`
                  }
                </div>
              </div>
              <div class="card">
                <div class="card-header"><h2 class="card-title">Ineligible Requests</h2></div>
                <div class="card-body">
                  ${
                    Object.keys(active.ineligibleReasons || {}).length === 0
                      ? `<span class="muted">None</span>`
                      : `<ul style="margin:0;padding-left:18px;font-size:12px;">${Object.entries(active.ineligibleReasons)
                          .map(([id, reason]) => `<li><strong class="mono">${escapeHtml(id)}</strong>: ${escapeHtml(reason)}</li>`)
                          .join('')}</ul>`
                  }
                </div>
              </div>
            </div>`
              : ''
          }
        `
        }
      </div>
    </div>
  `;

  root.querySelectorAll('.ae-opp-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      selectedOpportunity = Number(btn.dataset.opp);
      renderAllocationExplorer(root);
    });
  });
}
