import { api } from '../api/client.js';
import { store } from '../state/store.js';
import { escapeHtml, fmtNum, infoTip, showToast } from '../components/ui.js';

let searchQuery = '';
let selectedModule = 'ALL';
let activeTab = 'sandbox';

export async function renderConceptExplorer(root) {
  const [{ topics = [] }, syllabus] = await Promise.all([
    api.getConceptTopics(searchQuery),
    api.getConceptSyllabus()
  ]);

  const modules = syllabus.modules || [];
  const components = (syllabus.components || []).filter(
    (c) => selectedModule === 'ALL' || (c.javaConcepts || []).some((jc) => jc.syllabusModule === selectedModule)
  );
  const highlightedId = store.selectedConceptTopicId;

  root.innerHTML = `
    <div class="hub-nav" role="tablist">
      <button class="hub-tab ${activeTab === 'sandbox' ? 'active' : ''}" data-ctab="sandbox">1. Interactive AFAS Calculator</button>
      <button class="hub-tab ${activeTab === 'concepts' ? 'active' : ''}" data-ctab="concepts">2. Core Concepts (${topics.length})</button>
      <button class="hub-tab ${activeTab === 'code' ? 'active' : ''}" data-ctab="code">3. Java Architecture &amp; Source</button>
    </div>

    ${
      activeTab === 'sandbox'
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">How FairQueue Scores Every Request (Step-by-Step) ${infoTip('Runs PriorityCalculator.calculateAfasScore() directly on the Java backend.')}</h2>
        </div>
        <div class="card-body">
          <form id="ce-sandbox-form" class="form-row">
            <div class="field"><label>Urgency U(i) ${infoTip('Domain urgency from 0.0 (routine) to 1.0 (critical).')}</label><input id="sb-u" class="input mono" type="number" step="0.05" min="0" max="1" value="0.80" /></div>
            <div class="field"><label>Aging A(i) ${infoTip('Wait time divided by saturation window (capped at 1.0).')}</label><input id="sb-a" class="input mono" type="number" step="0.05" min="0" max="1" value="0.40" /></div>
            <div class="field"><label>Fairness F(i) ${infoTip('Bypass debt divided by maxDebt (capped at 1.0).')}</label><input id="sb-f" class="input mono" type="number" step="0.05" min="0" max="1" value="0.20" /></div>
            <div class="field"><label>Weight wU ${infoTip('Importance of Urgency (wU + wA + wF must equal 1.0).')}</label><input id="sb-wu" class="input mono" type="number" step="0.05" min="0" max="1" value="0.50" /></div>
            <div class="field"><label>Weight wA ${infoTip('Importance of Aging.')}</label><input id="sb-wa" class="input mono" type="number" step="0.05" min="0" max="1" value="0.30" /></div>
            <div class="field"><label>Weight wF ${infoTip('Importance of Fairness Debt.')}</label><input id="sb-wf" class="input mono" type="number" step="0.05" min="0" max="1" value="0.20" /></div>
            <div class="field" style="justify-content:flex-end;"><button type="submit" class="btn btn-primary">Compute in Java</button></div>
          </form>

          <div class="kpi-grid" style="margin-top:12px;">
            <div class="kpi-card">
              <div class="kpi-label">Step 1: Urgency Term</div>
              <div id="ce-step-u" class="kpi-value">0.4000</div>
              <div class="kpi-meta">wU &times; U(i)</div>
            </div>
            <div class="kpi-card">
              <div class="kpi-label">Step 2: Aging Term</div>
              <div id="ce-step-a" class="kpi-value">0.1200</div>
              <div class="kpi-meta">wA &times; A(i)</div>
            </div>
            <div class="kpi-card kpi-maroon">
              <div class="kpi-label">Step 3: Fairness Term</div>
              <div id="ce-step-f" class="kpi-value">0.0400</div>
              <div class="kpi-meta">wF &times; F(i)</div>
            </div>
            <div class="kpi-card kpi-royal">
              <div class="kpi-label">Step 4: Final Score S(i)</div>
              <div id="ce-step-total" class="kpi-value">0.5600</div>
              <div class="kpi-meta">Highest S(i) wins allocation</div>
            </div>
          </div>
        </div>
      </div>`
        : ''
    }

    ${
      activeTab === 'concepts'
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">FairQueue Concepts (${topics.length})</h2>
          <input id="ce-search" class="input" style="width:220px;" placeholder="Filter concepts..." value="${escapeHtml(searchQuery)}" />
        </div>
        <div class="card-body">
          <div class="grid-2">
            ${topics
              .map(
                (t) => `
              <div class="kpi-card ${highlightedId === t.id ? 'kpi-royal' : ''}">
                <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:6px;">
                  <strong style="color:var(--bg-sidebar);">${escapeHtml(t.title)}</strong>
                  <span class="badge badge-maroon">${escapeHtml(t.category)}</span>
                </div>
                <p style="margin:0 0 8px;font-size:13px;color:var(--text-secondary);">${escapeHtml(t.summary)}</p>
                ${t.formula ? `<div class="mono" style="font-size:11.5px;background:var(--bg-subtle);padding:6px 8px;border-radius:6px;margin-bottom:8px;">${escapeHtml(t.formula)}</div>` : ''}
                <details style="font-size:12px;color:var(--text-muted);">
                  <summary style="cursor:pointer;font-weight:600;color:var(--accent);">Java Implementation &amp; Example</summary>
                  <div style="margin-top:6px;">${escapeHtml(t.fairQueueImplementation)}</div>
                  ${t.example ? `<div style="margin-top:4px;"><em>Example:</em> ${escapeHtml(t.example)}</div>` : ''}
                </details>
              </div>`
              )
              .join('')}
          </div>
        </div>
      </div>`
        : ''
    }

    ${
      activeTab === 'code'
        ? `
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Java Components &amp; Live Repository Source</h2>
          <select id="ce-mod-filter" class="select" style="width:240px;">
            <option value="ALL">All Java OOP Syllabus Modules</option>
            ${modules.map((m) => `<option value="${escapeHtml(m.id)}" ${selectedModule === m.id ? 'selected' : ''}>${escapeHtml(m.title)}</option>`).join('')}
          </select>
        </div>
        <div class="card-body">
          <div class="grid-2">
            ${components
              .map(
                (c) => `
              <div class="kpi-card">
                <strong style="color:var(--bg-sidebar);">${escapeHtml(c.displayTitle)}</strong>
                <div class="muted mono" style="font-size:11px;margin:3px 0 6px;">${escapeHtml(c.workspaceName)} &bull; ${escapeHtml(c.endpoint || '')}</div>
                <p style="margin:0 0 8px;font-size:12.5px;color:var(--text-secondary);">${escapeHtml(c.whatItDoes)}</p>
                ${(c.sourceReferences || []).length > 0 ? `<button class="btn btn-sm btn-primary ce-view-src" data-comp="${escapeHtml(c.componentId)}">Inspect Java Source (${escapeHtml(c.sourceReferences[0].title)})</button>` : ''}
              </div>`
              )
              .join('')}
          </div>
          <pre id="ce-src-preview" class="code-block" style="margin-top:16px;" hidden></pre>
        </div>
      </div>`
        : ''
    }
  `;

  root.querySelectorAll('[data-ctab]').forEach((btn) =>
    btn.addEventListener('click', () => {
      activeTab = btn.dataset.ctab;
      renderConceptExplorer(root);
    })
  );

  root.querySelector('#ce-sandbox-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      const res = await api.calculateAfasSandbox({
        u: Number(root.querySelector('#sb-u').value),
        a: Number(root.querySelector('#sb-a').value),
        f: Number(root.querySelector('#sb-f').value),
        wU: Number(root.querySelector('#sb-wu').value),
        wA: Number(root.querySelector('#sb-wa').value),
        wF: Number(root.querySelector('#sb-wf').value)
      });
      root.querySelector('#ce-step-u').textContent = fmtNum(res.urgencyTerm, 4);
      root.querySelector('#ce-step-a').textContent = fmtNum(res.agingTerm, 4);
      root.querySelector('#ce-step-f').textContent = fmtNum(res.fairnessTerm, 4);
      root.querySelector('#ce-step-total').textContent = fmtNum(res.score, 4);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  root.querySelector('#ce-search')?.addEventListener('input', (e) => {
    searchQuery = e.target.value;
    renderConceptExplorer(root);
  });

  root.querySelector('#ce-mod-filter')?.addEventListener('change', (e) => {
    selectedModule = e.target.value;
    renderConceptExplorer(root);
  });

  root.querySelectorAll('.ce-view-src').forEach((btn) =>
    btn.addEventListener('click', async () => {
      const pre = root.querySelector('#ce-src-preview');
      pre.hidden = false;
      pre.textContent = 'Loading Java source...';
      try {
        const res = await api.getConceptSource(btn.dataset.comp, 0);
        pre.textContent = res.excerpt;
        pre.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      } catch (err) {
        pre.textContent = err.message;
      }
    })
  );
}
