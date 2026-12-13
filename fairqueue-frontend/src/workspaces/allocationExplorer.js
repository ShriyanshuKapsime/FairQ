import { api } from '../api/client.js';
import { escapeHtml, fmtNum, fmtTime, infoTip } from '../components/ui.js';
import { renderHubNav, AUDIT_TABS } from '../components/subnav.js';

let selectedOpportunity = null;

export async function renderAllocationExplorer(root) {
  const { decisions = [] } = await api.getDecisionHistory();
  if (decisions.length > 0 && !decisions.some((d) => d.opportunityNumber === selectedOpportunity)) {
    selectedOpportunity = decisions[0].opportunityNumber;
  }
  const active = decisions.find((d) => d.opportunityNumber === selectedOpportunity) || null;
  const firstBreakdown = active?.candidateBreakdowns?.[0];

  root.innerHTML = `
    ${renderHubNav(AUDIT_TABS, '#/allocation-explorer')}

    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">Allocation Opportunities (${decisions.length}) ${infoTip('Each click of Allocate Next records an immutable Java decision snapshot.')}</h2>
        </div>
        ${
          decisions.length > 0
            ? `<div class="toolbar">
                <label for="ae-opp-select" style="font-size:12px;color:var(--text-secondary);">Inspect Opportunity:</label>
                <select id="ae-opp-select" class="select mono" style="width:280px;">
                  ${decisions
                    .map(
                      (d) =>
                        `<option value="${d.opportunityNumber}" ${d.opportunityNumber === selectedOpportunity ? 'selected' : ''}>#${d.opportunityNumber} &bull; ${escapeHtml(d.selectedRequestId || 'None')} &rarr; ${escapeHtml(d.selectedResourceId || '—')} (${fmtTime(d.timestamp)})</option>`
                    )
                    .join('')}
                </select>
              </div>`
            : ''
        }
      </div>

      ${
        !active
          ? `<div class="card-body muted">No allocation decisions yet. Go to <a href="#/command-centre" style="color:var(--accent);font-weight:600;">Live Demo</a>, load a sample, and click <strong>Allocate Next</strong>.</div>`
          : `
        <div class="card-body">
          <p style="margin:0 0 14px;">${escapeHtml(active.reason)}</p>
          <div class="kpi-grid" style="margin-bottom:0;">
            <div class="kpi-card kpi-royal">
              <div class="kpi-label">Winner ${infoTip('Request with the highest policy score at this opportunity.')}</div>
              <div class="kpi-value" style="font-size:18px;">${escapeHtml(active.selectedRequestId || '—')}</div>
              <div class="kpi-meta">Assigned to <span class="mono">${escapeHtml(active.selectedResourceId || '—')}</span></div>
            </div>
            <div class="kpi-card">
              <div class="kpi-label">Candidates ${infoTip('Eligible = WAITING requests with >= 1 compatible AVAILABLE resource.')}</div>
              <div class="kpi-value" style="font-size:18px;">${(active.eligibleRequestIds || []).length} eligible</div>
              <div class="kpi-meta">${(active.ineligibleRequestIds || []).length} ineligible</div>
            </div>
            <div class="kpi-card kpi-maroon">
              <div class="kpi-label">Bypassed Eligible ${infoTip('Eligible requests not chosen here; their Fairness Debt increments centrally.')}</div>
              <div class="kpi-value" style="font-size:18px;">${(active.bypassedEligibleRequestIds || []).length}</div>
              <div class="kpi-meta">${escapeHtml(active.schedulingPolicyName)}</div>
            </div>
          </div>
        </div>`
      }
    </div>

    ${
      active
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">
            Candidate Score Breakdown ${infoTip('AFAS Formula: S(i) = wU*U(i) + wA*A(i) + wF*F(i)')}
          </h2>
          ${
            firstBreakdown
              ? `<span class="badge badge-info mono">Weights: wU=${fmtNum(firstBreakdown.urgencyWeight, 2)} &bull; wA=${fmtNum(firstBreakdown.agingWeight, 2)} &bull; wF=${fmtNum(firstBreakdown.fairnessWeight, 2)}</span>`
              : ''
          }
        </div>
        <div class="chart-caption" style="margin:12px 18px;">
          <strong>What this table signifies:</strong> Every eligible <code>WAITING</code> candidate evaluated at this allocation step, ranked by final AFAS score <code>S(i) = wU&middot;U + wA&middot;A + wF&middot;F</code>. Rank <strong>#1</strong> wins the resource; bypassed candidates gain Fairness Debt.
        </div>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Rank</th>
                <th>Request</th>
                <th>U(i) ${infoTip('Normalized Urgency [0.0-1.0] from domain rules')}</th>
                <th>A(i) ${infoTip('Normalized Aging [0.0-1.0] = waitSeconds / saturationSeconds')}</th>
                <th>F(i) ${infoTip('Normalized Fairness Debt = rawDebt / maxDebt')}</th>
                <th>Score ${infoTip('Final composite score: wU*U + wA*A + wF*F')}</th>
                <th>Compatible Resources</th>
              </tr>
            </thead>
            <tbody>
              ${(active.candidateBreakdowns || [])
                .map(
                  (c) => `
                <tr class="${c.selected ? 'selected-row' : ''}">
                  <td class="mono"><strong>#${c.rank}</strong> ${c.selected ? '<span class="badge badge-info">WINNER</span>' : ''}</td>
                  <td class="mono"><strong>${escapeHtml(c.requestId)}</strong></td>
                  <td class="mono">${fmtNum(c.urgencyValue, 3)}</td>
                  <td class="mono">${fmtNum(c.agingValue, 3)}</td>
                  <td class="mono">${fmtNum(c.fairnessDebtValue, 3)} <span class="muted">(debt ${c.rawDebtAtDecision})</span></td>
                  <td class="mono"><strong>${fmtNum(c.finalScore, 4)}</strong></td>
                  <td class="mono" style="font-size:12px;">${escapeHtml((c.compatibleResourceIds || []).join(', '))}</td>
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
            <div class="card-header"><h2 class="card-title">Bypassed Debt Updates ${infoTip('FairnessDebtManager increments bypassed eligible candidates by +step.')}</h2></div>
            <div class="card-body">
              ${
                (active.bypassedDebtUpdates || []).length === 0
                  ? `<span class="muted">None</span>`
                  : `<ul class="mono" style="margin:0;padding-left:18px;font-size:12.5px;">${active.bypassedDebtUpdates
                      .map((u) => `<li>${escapeHtml(u.requestId)}: ${u.debtBefore} &rarr; ${u.debtAfter}</li>`)
                      .join('')}</ul>`
              }
            </div>
          </div>
          <div class="card">
            <div class="card-header"><h2 class="card-title">Ineligible Requests ${infoTip('Requests skipped because no matching AVAILABLE resource existed.')}</h2></div>
            <div class="card-body">
              ${
                Object.keys(active.ineligibleReasons || {}).length === 0
                  ? `<span class="muted">None</span>`
                  : `<ul style="margin:0;padding-left:18px;font-size:12.5px;">${Object.entries(active.ineligibleReasons)
                      .map(([id, reason]) => `<li><strong class="mono">${escapeHtml(id)}</strong>: ${escapeHtml(reason)}</li>`)
                      .join('')}</ul>`
              }
            </div>
          </div>
        </div>`
          : ''
      }
    `
        : ''
    }
  `;

  root.querySelector('#ae-opp-select')?.addEventListener('change', (e) => {
    selectedOpportunity = Number(e.target.value);
    renderAllocationExplorer(root);
  });
}
