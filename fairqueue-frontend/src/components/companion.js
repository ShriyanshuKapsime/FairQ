import { api } from '../api/client.js';
import { escapeHtml, showToast } from './ui.js';
import { store } from '../state/store.js';

let allComponents = [];
let inspectMode = false;
let currentRoute = 'command-centre';

export async function initCompanion() {
  const panel = document.getElementById('concept-companion');
  const pill = document.getElementById('companion-pill');
  const toggleBtn = document.getElementById('companion-toggle-btn');
  const closeBtn = document.getElementById('companion-close-btn');
  const minBtn = document.getElementById('companion-min-btn');
  const inspectBtn = document.getElementById('companion-inspect-btn');
  const dragHandle = document.getElementById('companion-drag-handle');

  try {
    const res = await api.getConceptComponents();
    allComponents = res.components || [];
  } catch {
    allComponents = [];
  }

  const openPanel = () => {
    panel.hidden = false;
    if (pill) pill.hidden = true;
    renderCompanionList();
  };

  const minimizeToPill = () => {
    setInspectMode(false);
    panel.hidden = true;
    if (pill) pill.hidden = false;
  };

  toggleBtn?.addEventListener('click', () => {
    if (panel.hidden) openPanel();
    else minimizeToPill();
  });

  pill?.addEventListener('click', openPanel);
  minBtn?.addEventListener('click', minimizeToPill);
  closeBtn?.addEventListener('click', minimizeToPill);

  inspectBtn?.addEventListener('click', () => {
    setInspectMode(!inspectMode);
  });

  // Document capture-phase listener so inspecting controls never fires mutations
  document.addEventListener(
    'click',
    (e) => {
      if (!inspectMode) return;
      if (e.target.closest('#concept-companion')) return;

      const target = e.target.closest('[data-fq-component]');
      e.preventDefault();
      e.stopPropagation();

      if (target) {
        const compId = target.getAttribute('data-fq-component');
        setInspectMode(false);
        panel.hidden = false;
        const pillEl = document.getElementById('companion-pill');
        if (pillEl) pillEl.hidden = true;
        showComponentDetail(compId);
      } else {
        setInspectMode(false);
        showToast('No mapped Java component on that element. Try a dashed-outlined control.');
      }
    },
    true
  );

  // Draggable header
  if (dragHandle && panel) {
    let dragging = false;
    let startX = 0;
    let startY = 0;
    let startLeft = 0;
    let startTop = 0;

    dragHandle.addEventListener('mousedown', (e) => {
      if (e.target.closest('button')) return;
      dragging = true;
      const rect = panel.getBoundingClientRect();
      panel.style.right = 'auto';
      panel.style.bottom = 'auto';
      panel.style.left = `${rect.left}px`;
      panel.style.top = `${rect.top}px`;
      startX = e.clientX;
      startY = e.clientY;
      startLeft = rect.left;
      startTop = rect.top;
    });

    window.addEventListener('mousemove', (e) => {
      if (!dragging) return;
      const nextLeft = Math.max(8, Math.min(window.innerWidth - panel.offsetWidth - 8, startLeft + (e.clientX - startX)));
      const nextTop = Math.max(8, Math.min(window.innerHeight - 60, startTop + (e.clientY - startY)));
      panel.style.left = `${nextLeft}px`;
      panel.style.top = `${nextTop}px`;
    });

    window.addEventListener('mouseup', () => {
      dragging = false;
    });
  }
}

export function setCompanionWorkspace(routeSlug) {
  currentRoute = routeSlug;
  const panel = document.getElementById('concept-companion');
  if (panel && !panel.hidden) {
    renderCompanionList();
  }
}

function setInspectMode(active) {
  inspectMode = active;
  document.body.classList.toggle('fq-inspect-active', active);
  const btn = document.getElementById('companion-inspect-btn');
  if (btn) {
    btn.textContent = active ? 'Cancel Inspect' : 'Inspect Target';
  }
}

function renderCompanionList() {
  const listEl = document.getElementById('companion-component-list');
  const detailEl = document.getElementById('companion-detail');
  if (!listEl) return;

  const matching = allComponents.filter(
    (c) => !c.workspaceSlug || c.workspaceSlug === currentRoute || c.workspaceName?.toLowerCase().replace(/\s+/g, '-') === currentRoute
  );
  const items = matching.length > 0 ? matching : allComponents.slice(0, 6);

  listEl.innerHTML = items
    .map(
      (c) => `
      <button class="companion-item-btn" data-comp-id="${escapeHtml(c.componentId)}">
        <strong>${escapeHtml(c.displayTitle)}</strong><br/>
        <span class="muted mono" style="font-size:11px;">${escapeHtml(c.endpoint || c.legacyFxId || '')}</span>
      </button>`
    )
    .join('');

  listEl.querySelectorAll('[data-comp-id]').forEach((btn) => {
    btn.addEventListener('click', () => showComponentDetail(btn.getAttribute('data-comp-id')));
  });

  if (detailEl && !detailEl.dataset.activeId && items.length > 0) {
    detailEl.hidden = true;
  }
}

export async function showComponentDetail(componentId) {
  const detailEl = document.getElementById('companion-detail');
  if (!detailEl) return;
  const comp = allComponents.find((c) => c.componentId === componentId);
  if (!comp) {
    detailEl.hidden = false;
    detailEl.innerHTML = `<p class="muted">Component '${escapeHtml(componentId)}' not found in registry.</p>`;
    return;
  }

  detailEl.dataset.activeId = componentId;
  detailEl.hidden = false;
  detailEl.innerHTML = `
    <div style="border-top:1px solid var(--border);padding-top:10px;margin-top:8px;">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
        <strong>${escapeHtml(comp.displayTitle)}</strong>
        ${comp.relatedConceptTopicId ? `<button class="btn btn-sm btn-accent-outline" id="comp-open-explorer-btn">Concept Explorer &rarr;</button>` : ''}
      </div>
      ${comp.endpoint ? `<div class="mono muted" style="font-size:11px;margin:4px 0;">${escapeHtml(comp.endpoint)}</div>` : ''}
      <p style="margin:6px 0;">${escapeHtml(comp.whatItDoes)}</p>

      <div style="font-weight:600;font-size:12px;margin-top:8px;">Execution Flow</div>
      <ol style="margin:4px 0 8px 18px;padding:0;font-size:12px;">
        ${(comp.executionFlowSteps || []).map((s) => `<li>${escapeHtml(s)}</li>`).join('')}
      </ol>

      <div style="font-weight:600;font-size:12px;margin-top:8px;">Java Classes</div>
      <div style="display:flex;flex-wrap:wrap;gap:4px;margin:4px 0 8px;">
        ${(comp.involvedClasses || []).map((cls) => `<span class="badge badge-info mono">${escapeHtml(cls.className.split('.').pop())}</span>`).join('')}
      </div>

      ${(comp.sourceReferences || []).length > 0 ? `
        <div style="font-weight:600;font-size:12px;margin-top:8px;">Live Java Source Excerpt</div>
        <div style="display:flex;gap:6px;flex-wrap:wrap;margin:4px 0;">
          ${comp.sourceReferences.map((ref, idx) => `<button class="btn btn-sm btn-secondary comp-src-btn" data-idx="${idx}">${escapeHtml(ref.title)}</button>`).join('')}
        </div>
        <pre id="comp-source-code" class="code-block" style="max-height:200px;">Select a source reference above...</pre>
      ` : ''}

      ${comp.quiz ? `
        <div style="margin-top:10px;padding:10px;background:var(--bg-subtle);border:1px solid var(--border);border-radius:6px;">
          <div style="font-weight:600;font-size:12px;margin-bottom:6px;">Quick Check: ${escapeHtml(comp.quiz.question)}</div>
          <div style="display:flex;flex-direction:column;gap:4px;">
            ${comp.quiz.options.map((opt, idx) => `<button class="btn btn-sm btn-secondary comp-quiz-opt" style="justify-content:flex-start;text-align:left;white-space:normal;" data-idx="${idx}">${escapeHtml(opt)}</button>`).join('')}
          </div>
          <div id="comp-quiz-feedback" style="margin-top:6px;font-size:12px;"></div>
        </div>
      ` : ''}
    </div>
  `;

  detailEl.querySelector('#comp-open-explorer-btn')?.addEventListener('click', () => {
    store.selectedConceptTopicId = comp.relatedConceptTopicId;
    window.location.hash = '#/concept-explorer';
  });

  const loadExcerpt = async (idx) => {
    const pre = detailEl.querySelector('#comp-source-code');
    if (!pre) return;
    pre.textContent = 'Loading Java source...';
    try {
      const res = await api.getConceptSource(comp.componentId, idx);
      pre.textContent = res.excerpt;
    } catch (err) {
      pre.textContent = `Unable to load excerpt: ${err.message}`;
    }
  };

  detailEl.querySelectorAll('.comp-src-btn').forEach((btn) => {
    btn.addEventListener('click', () => loadExcerpt(Number(btn.dataset.idx)));
  });
  if ((comp.sourceReferences || []).length > 0) {
    loadExcerpt(0);
  }

  detailEl.querySelectorAll('.comp-quiz-opt').forEach((btn) => {
    btn.addEventListener('click', () => {
      const idx = Number(btn.dataset.idx);
      const fb = detailEl.querySelector('#comp-quiz-feedback');
      if (!fb) return;
      const correct = idx === comp.quiz.correctOptionIndex;
      fb.innerHTML = `<span style="color:${correct ? '#047857' : '#b91c1c'};font-weight:600;">${correct ? 'Correct!' : 'Not quite.'}</span> ${escapeHtml(comp.quiz.explanation)}`;
    });
  });
}
