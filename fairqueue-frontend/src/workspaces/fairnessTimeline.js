import { api } from '../api/client.js';
import { escapeHtml, fmtTime } from '../components/ui.js';
import { renderHubNav, AUDIT_TABS } from '../components/subnav.js';

let selectedRequestId = '';

export async function renderFairnessTimeline(root) {
  const [{ requests = [] }, { events = [] }] = await Promise.all([
    api.listRequests('ALL', ''),
    api.getTimelineEvents(selectedRequestId)
  ]);

  root.innerHTML = `
    ${renderHubNav(AUDIT_TABS, '#/fairness-timeline')}
    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Fairness &amp; Lifecycle Event Timeline (${events.length})</h2>
        <div class="toolbar">
          <label for="ft-req-select" style="font-size:12px;color:var(--text-secondary);">Filter by Request:</label>
          <select id="ft-req-select" class="select" style="width:240px;">
            <option value="">All Requests (${requests.length})</option>
            ${requests
              .map(
                (r) =>
                  `<option value="${escapeHtml(r.requestId)}" ${selectedRequestId === r.requestId ? 'selected' : ''}>${escapeHtml(r.requestId)} (${escapeHtml(r.status)})</option>`
              )
              .join('')}
          </select>
        </div>
      </div>
      <div class="chart-caption" style="margin:12px 18px;">
        <strong>What this table signifies:</strong> Immutable chronological audit log of every queue event in Java—proving zero silent state changes and showing exact Fairness Debt increments whenever a request is bypassed.
      </div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Seq</th>
              <th>Time</th>
              <th>Request</th>
              <th>Event Type</th>
              <th>Opp #</th>
              <th>Resource</th>
              <th>Debt</th>
              <th>Explanation</th>
            </tr>
          </thead>
          <tbody>
            ${
              events.length === 0
                ? `<tr><td colspan="8" class="muted" style="text-align:center;padding:20px;">No timeline events recorded yet.</td></tr>`
                : events
                    .map(
                      (ev) => `
                  <tr>
                    <td class="mono">${ev.sequenceNumber}</td>
                    <td class="mono">${fmtTime(ev.timestamp)}</td>
                    <td class="mono"><strong>${escapeHtml(ev.requestId)}</strong></td>
                    <td><span class="badge badge-info mono">${escapeHtml(ev.eventType)}</span></td>
                    <td class="mono">${ev.opportunityNumber != null ? `#${ev.opportunityNumber}` : '—'}</td>
                    <td class="mono">${escapeHtml(ev.resourceId || '—')}</td>
                    <td class="mono">${ev.debtBefore != null ? `${ev.debtBefore} &rarr; ${ev.debtAfter}` : '—'}</td>
                    <td>${escapeHtml(ev.explanation)}</td>
                  </tr>`
                    )
                    .join('')
            }
          </tbody>
        </table>
      </div>
    </div>
  `;

  root.querySelector('#ft-req-select')?.addEventListener('change', (e) => {
    selectedRequestId = e.target.value;
    renderFairnessTimeline(root);
  });
}
