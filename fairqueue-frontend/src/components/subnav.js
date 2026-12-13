export function renderHubNav(items, activeHash) {
  return `
    <div class="hub-nav" role="navigation" aria-label="Section tabs">
      ${items
        .map(
          (item) =>
            `<a href="${item.hash}" class="hub-tab ${item.hash === activeHash ? 'active' : ''}">${item.label}</a>`
        )
        .join('')}
    </div>
  `;
}

export const AUDIT_TABS = [
  { hash: '#/allocation-explorer', label: 'Decision Breakdown' },
  { hash: '#/fairness-timeline', label: 'Event Timeline' }
];

export const CONFIG_TABS = [
  { hash: '#/domain-explorer', label: 'Domain Profiles' },
  { hash: '#/ahp-policy-studio', label: 'AHP Weight Studio' }
];

export const LAB_TABS = [
  { hash: '#/policy-comparison', label: 'Policy Comparison' },
  { hash: '#/experiment-lab', label: 'Experiment Lab' },
  { hash: '#/experiment-reports', label: 'Reports' },
  { hash: '#/scenario-builder', label: 'Scenarios' },
  { hash: '#/advanced-research-lab', label: 'Parameter Sweeps' }
];
