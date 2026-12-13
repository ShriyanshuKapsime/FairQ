import { api } from '../api/client.js';
import { store } from '../state/store.js';
import { escapeHtml, fmtNum, showToast } from '../components/ui.js';

let searchQuery = '';
let selectedModule = 'ALL';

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
    <div class="card">
      <div class="card-header">
        <h2 class="card-title">Educational AFAS Score Sandbox (Computed in Java)</h2>
        <span class="mono muted" style="font-size:12px;">PriorityCalculator.calculateAfasScore()</span>
      </div>
      <div class="card-body">
        <form id="ce-sandbox-form" class="form-row">
          <div class="field"><label>U(i)</label><input id="sb-u" class="input mono" type="number" step="0.05" min="0" max="1" value="0.80" /></div>
          <div class="field"><label>A(i)</label><input id="sb-a" class="input mono" type="number" step="0.05" min="0" max="1" value="0.40" /></div>
          <div class="field"><label>F(i)</label><input id="sb-f" class="input mono" type="number" step="0.05" min="0" max="1" value="0.20" /></div>
          <div class="field"><label>wU</label><input id="sb-wu" class="input mono" type="number" step="0.05" min="0" max="1" value="0.50" /></div>
          <div class="field"><label>wA</label><input id="sb-wa" class="input mono" type="number" step="0.05" min="0" max="1" value="0.30" /></div>
          <div class="field"><label>wF</label><input id="sb-wf" class="input mono" type="number" step="0.05" min="0" max="1" value="0.20" /></div>
          <div class="field" style="justify-content:flex-end;"><button type="submit" class="btn btn-primary">Calculate</button></div>
        </form>
        <div id="ce-sandbox-out" class="mono" style="font-size:12.5px;padding:8px 10px;background:var(--bg-subtle);border-radius:6px;">
          S = (0.50 * 0.80) + (0.30 * 0.40) + (0.20 * 0.20) = 0.5600
        </div>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <h2 class="card-title">FairQueue Concepts (${topics.length})</h2>
          <input id="ce-search" class="input" style="width:190px;" placeholder="Search concepts..." value="${escapeHtml(searchQuery)}" />
        </div>
        <div class="card-body" style="max-height:60vh;overflow-y:auto;">
          ${topics
            .map(
              (t) => `
            <div style="padding:10px;margin-bottom:10px;border:1px solid ${highlightedId === t.id ? 'var(--accent)' : 'var(--border)'};border-radius:8px;background:${highlightedId === t.id ? '#f0fdfa' : '#fff'};">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
                <strong>${escapeHtml(t.title)}</strong>
                <span class="badge badge-info">${escapeHtml(t.category)}</span>
              </div>
              <p style="margin:6px 0;font-size:12.5px;">${escapeHtml(t.summary)}</p>
              ${t.formula ? `<div class="mono" style="font-size:11.5px;background:var(--bg-subtle);padding:5px 8px;border-radius:4px;margin-bottom:6px;">${escapeHtml(t.formula)}</div>` : ''}
              <div class="muted" style="font-size:11.5px;">Java: ${escapeHtml(t.fairQueueImplementation)}</div>
            </div>`
            )
            .join('')}
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <h2 class="card-title">Java OOP Syllabus &amp; Source Excerpts</h2>
          <select id="ce-mod-filter" class="select" style="width:220px;">
            <option value="ALL">All Syllabus Modules</option>
            ${modules.map((m) => `<option value="${escapeHtml(m.id)}" ${selectedModule === m.id ? 'selected' : ''}>${escapeHtml(m.title)}</option>`).join('')}
          </select>
        </div>
        <div class="card-body" style="max-height:60vh;overflow-y:auto;">
          ${components
            .map(
              (c) => `
            <div style="padding:10px;margin-bottom:10px;border:1px solid var(--border);border-radius:8px;">
              <strong>${escapeHtml(c.displayTitle)}</strong>
              <div class="muted mono" style="font-size:11px;">${escapeHtml(c.workspaceName)} &bull; ${escapeHtml(c.endpoint || '')}</div>
              <p style="margin:6px 0;font-size:12.5px;">${escapeHtml(c.whatItDoes)}</p>
              ${(c.sourceReferences || []).length > 0 ? `<button class="btn btn-sm btn-secondary ce-view-src" data-comp="${escapeHtml(c.componentId)}">View Java Source (${escapeHtml(c.sourceReferences[0].title)})</button>` : ''}
            </div>`
            )
            .join('')}
          <pre id="ce-src-preview" class="code-block" hidden></pre>
        </div>
      </div>
    </div>
  `;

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
      root.querySelector('#ce-sandbox-out').textContent = `${res.formula} (Score: ${fmtNum(res.score, 4)})`;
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
