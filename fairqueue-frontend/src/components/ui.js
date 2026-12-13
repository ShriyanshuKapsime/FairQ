export function escapeHtml(val) {
  if (val === null || val === undefined) return '';
  return String(val)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function infoTip(text) {
  return `<span class="info-tip" tabindex="0" data-tip="${escapeHtml(text)}" aria-label="${escapeHtml(text)}">i</span>`;
}

export function initTooltips() {
  let tipEl = document.getElementById('fq-tooltip');
  if (!tipEl) {
    tipEl = document.createElement('div');
    tipEl.id = 'fq-tooltip';
    tipEl.className = 'fq-tooltip';
    tipEl.hidden = true;
    document.body.appendChild(tipEl);
  }

  const show = (target) => {
    const text = target?.getAttribute?.('data-tip');
    if (!text) return;
    tipEl.textContent = text;
    tipEl.hidden = false;

    const rect = target.getBoundingClientRect();
    const tipRect = tipEl.getBoundingClientRect();
    const margin = 10;

    let left = rect.left + rect.width / 2 - tipRect.width / 2;
    left = Math.max(margin, Math.min(window.innerWidth - tipRect.width - margin, left));

    let top = rect.top - tipRect.height - 8;
    if (top < margin) {
      top = rect.bottom + 8;
    }

    tipEl.style.left = `${left}px`;
    tipEl.style.top = `${top}px`;
  };

  const hide = () => {
    tipEl.hidden = true;
  };

  document.addEventListener('mouseover', (e) => {
    const target = e.target.closest('.info-tip[data-tip]');
    if (target) show(target);
  });

  document.addEventListener('mouseout', (e) => {
    const target = e.target.closest('.info-tip[data-tip]');
    if (target) hide();
  });

  document.addEventListener('focusin', (e) => {
    const target = e.target.closest('.info-tip[data-tip]');
    if (target) show(target);
  });

  document.addEventListener('focusout', (e) => {
    const target = e.target.closest('.info-tip[data-tip]');
    if (target) hide();
  });

  window.addEventListener('scroll', hide, true);
}

export function fmtNum(val, digits = 2, fallback = '—') {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return fallback;
  return Number(val).toFixed(digits);
}

export function fmtPct(ratio, digits = 1, fallback = '—') {
  if (ratio === null || ratio === undefined || Number.isNaN(Number(ratio))) return fallback;
  return `${(Number(ratio) * 100).toFixed(digits)}%`;
}

export function fmtTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleTimeString([], { hour12: false, hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

export function showToast(message, isError = false) {
  const container = document.getElementById('toast-container');
  if (!container) return;
  const el = document.createElement('div');
  el.className = `toast${isError ? ' error' : ''}`;
  el.textContent = message;
  container.appendChild(el);
  setTimeout(() => {
    el.remove();
  }, 4200);
}

export function openModal({ title, bodyHtml, footerHtml = '', onMount = null }) {
  const backdrop = document.getElementById('modal-backdrop');
  const titleEl = document.getElementById('modal-title');
  const bodyEl = document.getElementById('modal-body');
  const footerEl = document.getElementById('modal-footer');
  if (!backdrop) return;

  titleEl.textContent = title;
  bodyEl.innerHTML = bodyHtml;
  footerEl.innerHTML = footerHtml;
  backdrop.hidden = false;

  if (onMount) onMount(bodyEl, footerEl, closeModal);
}

export function closeModal() {
  const backdrop = document.getElementById('modal-backdrop');
  if (backdrop) backdrop.hidden = true;
}

export function initModalHandlers() {
  const closeBtn = document.getElementById('modal-close-btn');
  const backdrop = document.getElementById('modal-backdrop');
  if (closeBtn) closeBtn.addEventListener('click', closeModal);
  if (backdrop) {
    backdrop.addEventListener('click', (e) => {
      if (e.target === backdrop) closeModal();
    });
  }
}
