const API_BASE = '/api/v1';

export class ApiError extends Error {
  constructor(status, code, message, details = []) {
    super(message || `HTTP ${status}`);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

async function request(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (options.body && !(options.body instanceof FormData) && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }

  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers
  });

  if (!response.ok) {
    let errPayload = null;
    try {
      errPayload = await response.json();
    } catch {
      // non-JSON error
    }
    throw new ApiError(
      response.status,
      errPayload?.code || 'HTTP_ERROR',
      errPayload?.message || response.statusText || 'Request failed',
      errPayload?.details || []
    );
  }

  if (response.status === 204) {
    return null;
  }
  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    return response.json();
  }
  return response;
}

export async function downloadBinary(path, options = {}, fallbackFilename = 'download.bin') {
  const headers = { ...(options.headers || {}) };
  if (options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const response = await fetch(`${API_BASE}${path}`, { ...options, headers });
  if (!response.ok) {
    let msg = `Download failed (${response.status})`;
    try {
      const err = await response.json();
      if (err?.message) msg = err.message;
    } catch {
      // ignore
    }
    throw new ApiError(response.status, 'DOWNLOAD_ERROR', msg);
  }
  const blob = await response.blob();
  const disposition = response.headers.get('Content-Disposition') || '';
  const match = disposition.match(/filename="([^"]+)"/i);
  const filename = match ? match[1] : fallbackFilename;

  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export const api = {
  // Health & Application
  health: () => request('/health'),
  getStatus: () => request('/application/status'),
  getConfiguration: () => request('/application/configuration'),
  updatePolicies: (body) => request('/application/policies', { method: 'PUT', body: JSON.stringify(body) }),
  loadSample: () => request('/application/sample', { method: 'POST' }),
  resetSession: () => request('/application/reset', { method: 'POST' }),

  // Queue & Resources
  listRequests: (status = 'ALL', q = '') =>
    request(`/queue/requests?status=${encodeURIComponent(status)}&q=${encodeURIComponent(q)}`),
  registerRequest: (body) => request('/queue/requests', { method: 'POST', body: JSON.stringify(body) }),
  startRequest: (id) => request(`/queue/requests/${encodeURIComponent(id)}/start`, { method: 'POST' }),
  completeRequest: (id) => request(`/queue/requests/${encodeURIComponent(id)}/complete`, { method: 'POST' }),
  cancelRequest: (id) => request(`/queue/requests/${encodeURIComponent(id)}/cancel`, { method: 'POST' }),
  expireRequest: (id) => request(`/queue/requests/${encodeURIComponent(id)}/expire`, { method: 'POST' }),

  listResources: () => request('/resources'),
  registerResource: (body) => request('/resources', { method: 'POST', body: JSON.stringify(body) }),
  updateResourceStatus: (id, status) =>
    request(`/resources/${encodeURIComponent(id)}/status`, { method: 'PUT', body: JSON.stringify({ status }) }),

  // Allocations & Timeline
  allocateNext: (idempotencyKey) =>
    request('/allocations/next', {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {}
    }),
  getDecisionHistory: () => request('/allocations/history'),
  getDecisionByOpportunity: (num) => request(`/allocations/${num}`),
  getTimelineEvents: (requestId = '') =>
    request(`/timeline/events${requestId ? `?requestId=${encodeURIComponent(requestId)}` : ''}`),

  // Domains & AHP & Weights
  listDomains: () => request('/domains'),
  getDomainProfile: (id) => request(`/domains/${encodeURIComponent(id)}/profile`),
  activateDomain: (domainId, loadSampleScenario) =>
    request('/domains/activate', { method: 'POST', body: JSON.stringify({ domainId, loadSampleScenario }) }),
  saveDomainConfig: (id, body) =>
    request(`/domains/${encodeURIComponent(id)}/configuration`, { method: 'PUT', body: JSON.stringify(body) }),
  resetDomainConfig: (id) =>
    request(`/domains/${encodeURIComponent(id)}/configuration`, { method: 'DELETE' }),

  calculateAhp: (body) => request('/ahp/calculate', { method: 'POST', body: JSON.stringify(body) }),
  listWeightProfiles: () => request('/weights/profiles'),
  saveAhpProfile: (body) => request('/weights/profiles/ahp', { method: 'POST', body: JSON.stringify(body) }),
  saveCustomProfile: (body) => request('/weights/profiles/custom', { method: 'POST', body: JSON.stringify(body) }),
  duplicateWeightProfile: (id, label) =>
    request(`/weights/profiles/${encodeURIComponent(id)}/duplicate`, { method: 'POST', body: JSON.stringify({ label }) }),
  renameWeightProfile: (id, label) =>
    request(`/weights/profiles/${encodeURIComponent(id)}/rename`, { method: 'PUT', body: JSON.stringify({ label }) }),
  deleteWeightProfile: (id) => request(`/weights/profiles/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  applyWeightProfile: (id, activateAfasPolicy = true) =>
    request(`/weights/profiles/${encodeURIComponent(id)}/apply`, {
      method: 'POST',
      body: JSON.stringify({ activateAfasPolicy })
    }),
  applyAhpDirectly: (body) => request('/weights/apply-ahp', { method: 'POST', body: JSON.stringify(body) }),

  // Simulations & Scenarios
  listWorkloads: () => request('/simulations/workloads'),
  comparePolicies: (body) => request('/simulations/compare', { method: 'POST', body: JSON.stringify(body) }),

  listScenarios: () => request('/scenarios'),
  getSampleScenario: (domainId) => request(`/scenarios/sample/${encodeURIComponent(domainId)}`),
  previewScenarioUrgency: (domainId, priorityTier) =>
    request('/scenarios/urgency-preview', { method: 'POST', body: JSON.stringify({ domainId, priorityTier }) }),
  validateScenario: (body) => request('/scenarios/validate', { method: 'POST', body: JSON.stringify(body) }),
  createScenario: (body) => request('/scenarios', { method: 'POST', body: JSON.stringify(body) }),
  updateScenario: (id, body) => request(`/scenarios/${encodeURIComponent(id)}`, { method: 'PUT', body: JSON.stringify(body) }),
  duplicateScenario: (id, name) =>
    request(`/scenarios/${encodeURIComponent(id)}/duplicate`, { method: 'POST', body: JSON.stringify({ name }) }),
  deleteScenario: (id) => request(`/scenarios/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Experiments, Research Sweeps, Jobs, Exports
  submitExperimentJob: (body) => request('/experiments/jobs', { method: 'POST', body: JSON.stringify(body) }),
  listExperiments: () => request('/experiments'),
  getExperiment: (id) => request(`/experiments/${encodeURIComponent(id)}`),
  saveExperimentFromJob: (jobId, combinationIndex = null) =>
    request('/experiments', { method: 'POST', body: JSON.stringify({ jobId, combinationIndex }) }),
  deleteExperiment: (id) => request(`/experiments/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  exportExperimentCsv: (id) => downloadBinary(`/experiments/${encodeURIComponent(id)}/export/csv`, {}, `${id}.csv`),
  exportExperimentPdf: (id) => downloadBinary(`/experiments/${encodeURIComponent(id)}/export/pdf`, {}, `${id}.pdf`),
  exportTransientExperimentCsv: (jobId, combinationIndex = null) =>
    downloadBinary('/experiments/export/csv', { method: 'POST', body: JSON.stringify({ jobId, combinationIndex }) }, 'experiment.csv'),
  exportTransientExperimentPdf: (jobId, combinationIndex = null) =>
    downloadBinary('/experiments/export/pdf', { method: 'POST', body: JSON.stringify({ jobId, combinationIndex }) }, 'experiment.pdf'),

  getJobStatus: (jobId) => request(`/jobs/${encodeURIComponent(jobId)}`),
  cancelJob: (jobId) => request(`/jobs/${encodeURIComponent(jobId)}/cancel`, { method: 'POST' }),

  validateSweep: (body) => request('/research/sweeps/validate', { method: 'POST', body: JSON.stringify(body) }),
  submitSweepJob: (body) => request('/research/sweeps/jobs', { method: 'POST', body: JSON.stringify(body) }),
  buildSweepHeatmap: (body) => request('/research/sweeps/heatmap', { method: 'POST', body: JSON.stringify(body) }),
  listSweeps: () => request('/research/sweeps'),
  getSweep: (id) => request(`/research/sweeps/${encodeURIComponent(id)}`),
  saveSweepFromJob: (jobId) => request('/research/sweeps', { method: 'POST', body: JSON.stringify({ jobId }) }),
  deleteSweep: (id) => request(`/research/sweeps/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  exportSweepCsv: (id) => downloadBinary(`/research/sweeps/${encodeURIComponent(id)}/export/csv`, {}, `${id}.csv`),
  exportSweepPdf: (id) => downloadBinary(`/research/sweeps/${encodeURIComponent(id)}/export/pdf`, {}, `${id}.pdf`),
  exportTransientSweepCsv: (jobId) =>
    downloadBinary('/research/sweeps/export/csv', { method: 'POST', body: JSON.stringify({ jobId }) }, 'sweep.csv'),
  exportTransientSweepPdf: (jobId) =>
    downloadBinary('/research/sweeps/export/pdf', { method: 'POST', body: JSON.stringify({ jobId }) }, 'sweep.pdf'),

  // Concepts & Companion
  getConceptTopics: (q = '') => request(`/concepts/topics?q=${encodeURIComponent(q)}`),
  getConceptSyllabus: () => request('/concepts/syllabus'),
  getConceptComponents: (workspace = '') =>
    request(`/concepts/components${workspace ? `?workspace=${encodeURIComponent(workspace)}` : ''}`),
  getConceptSource: (componentId, index = 0) =>
    request(`/concepts/source?componentId=${encodeURIComponent(componentId)}&index=${index}`),
  calculateAfasSandbox: (body) => request('/concepts/sandbox/afas', { method: 'POST', body: JSON.stringify(body) })
};
