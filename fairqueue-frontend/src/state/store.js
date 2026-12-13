import { api } from '../api/client.js';

export const store = {
  status: null,
  config: null,
  transientDrillDownReport: null,
  transientDrillDownJobRef: null,
  selectedConceptTopicId: null,
  listeners: new Set()
};

export function subscribe(listener) {
  store.listeners.add(listener);
  return () => store.listeners.delete(listener);
}

export function notifyStateChange() {
  for (const fn of store.listeners) {
    try {
      fn(store);
    } catch (err) {
      console.error('Store listener error:', err);
    }
  }
}

export async function refreshGlobalState(includeConfig = false) {
  const statusPromise = api.getStatus();
  const configPromise = includeConfig || !store.config ? api.getConfiguration() : Promise.resolve(store.config);
  const [status, config] = await Promise.all([statusPromise, configPromise]);
  store.status = status;
  store.config = config;
  updateTopbarAndHealth(status);
  notifyStateChange();
  return status;
}

export function setGlobalStatus(status) {
  store.status = status;
  updateTopbarAndHealth(status);
  notifyStateChange();
}

export function updateTopbarAndHealth(status) {
  const pill = document.getElementById('api-health-pill');
  const pillText = document.getElementById('api-health-text');
  if (pill && pillText) {
    pill.classList.remove('offline');
    pill.classList.add('online');
    pillText.textContent = 'Java Engine Connected';
  }

  if (!status) return;
  const domainBadge = document.getElementById('top-domain-badge');
  const policyBadge = document.getElementById('top-policy-badge');
  const weightsBadge = document.getElementById('top-weights-badge');
  const recoveryBanner = document.getElementById('recovery-banner');

  if (domainBadge) {
    const rawDom = status.activeDomain?.domainName || 'Baseline';
    domainBadge.textContent = rawDom.split('/')[0].trim();
  }
  if (policyBadge) {
    const rawPol = status.activePolicy?.name || '—';
    policyBadge.textContent = rawPol.replace(/\s*\([^)]*\)/g, '').trim();
  }
  if (weightsBadge && status.activeWeightProfile) {
    const w = status.activeWeightProfile;
    weightsBadge.textContent = `${w.urgencyWeight.toFixed(2)}/${w.agingWeight.toFixed(2)}/${w.fairnessDebtWeight.toFixed(2)}`;
  }
  if (recoveryBanner) {
    if (status.recoveryWarnings && status.recoveryWarnings.length > 0) {
      recoveryBanner.hidden = false;
      recoveryBanner.textContent = `Recovery notice: ${status.recoveryWarnings.join(' | ')}`;
    } else {
      recoveryBanner.hidden = true;
    }
  }
}
