import { refreshGlobalState } from './state/store.js';
import { initModalHandlers, showToast } from './components/ui.js';
import { disposeChartsIn } from './components/charts.js';
import { initCompanion, setCompanionWorkspace } from './components/companion.js';
import { initTourHandlers, startPageTour } from './components/tour.js';

import { renderCommandCentre } from './workspaces/commandCentre.js';
import { renderAllocationExplorer } from './workspaces/allocationExplorer.js';
import { renderFairnessTimeline } from './workspaces/fairnessTimeline.js';
import { renderDomainExplorer } from './workspaces/domainExplorer.js';
import { renderAhpPolicyStudio } from './workspaces/ahpPolicyStudio.js';
import { renderPolicyComparison } from './workspaces/policyComparison.js';
import { renderScenarioBuilder } from './workspaces/scenarioBuilder.js';
import { renderExperimentLab } from './workspaces/experimentLab.js';
import { renderExperimentReports } from './workspaces/experimentReports.js';
import { renderAdvancedResearchLab } from './workspaces/advancedResearchLab.js';
import { renderConceptExplorer } from './workspaces/conceptExplorer.js';

const ROUTES = {
  'command-centre': {
    title: 'Command Centre',
    subtitle: 'Live Queue, Resource Management & Atomic Allocation Telemetry',
    render: renderCommandCentre
  },
  'allocation-explorer': {
    title: 'Allocation Explorer',
    subtitle: 'Decision Audit Trail & Candidate Score Breakdown',
    render: renderAllocationExplorer
  },
  'fairness-timeline': {
    title: 'Fairness Timeline',
    subtitle: 'Chronological Request Lifecycle & Bypass Debt Events',
    render: renderFairnessTimeline
  },
  'domain-explorer': {
    title: 'Domain Explorer',
    subtitle: 'Multi-Domain Profiles, Urgency Rules & Persistent Overrides',
    render: renderDomainExplorer
  },
  'ahp-policy-studio': {
    title: 'AHP Policy Studio',
    subtitle: 'Saaty Pairwise Comparisons, Consistency Ratio & Weight Profiles',
    render: renderAhpPolicyStudio
  },
  'policy-comparison': {
    title: 'Policy Comparison',
    subtitle: 'Identical-Workload Simulation Across Scheduling Policies',
    render: renderPolicyComparison
  },
  'scenario-builder': {
    title: 'Scenario Builder',
    subtitle: 'Author, Validate & Persist Custom Simulation Workloads',
    render: renderScenarioBuilder
  },
  'experiment-lab': {
    title: 'Experiment Lab',
    subtitle: 'Asynchronous Deterministic & Stochastic Experiment Runner',
    render: renderExperimentLab
  },
  'experiment-reports': {
    title: 'Experiment Reports',
    subtitle: 'Saved Reports, Analytical Observations & CSV/PDF Exports',
    render: renderExperimentReports
  },
  'advanced-research-lab': {
    title: 'Advanced Research Lab',
    subtitle: 'Multi-Dimensional Parameter Sweeps, 2D Heatmaps & Pareto Frontier',
    render: renderAdvancedResearchLab
  },
  'concept-explorer': {
    title: 'Concept Explorer',
    subtitle: 'FairQueue Architecture, Java OOP Syllabus & AFAS Sandbox',
    render: renderConceptExplorer
  }
};

function getRouteSlug() {
  const hash = window.location.hash.replace(/^#\/?/, '').trim();
  return ROUTES[hash] ? hash : 'command-centre';
}

async function navigate() {
  const slug = getRouteSlug();
  const route = ROUTES[slug];
  const root = document.getElementById('workspace-root');
  if (!root) return;

  disposeChartsIn(root);

  document.getElementById('workspace-title').textContent = route.title;
  document.getElementById('workspace-subtitle').textContent = route.subtitle;

  document.querySelectorAll('.nav-item').forEach((el) => {
    el.classList.toggle('active', el.dataset.route === slug);
  });

  setCompanionWorkspace(slug);

  // Close mobile drawer on navigate
  document.getElementById('sidebar')?.classList.remove('open');
  const backdrop = document.getElementById('sidebar-backdrop');
  if (backdrop) backdrop.hidden = true;

  try {
    await route.render(root);
  } catch (err) {
    root.innerHTML = `<div class="card"><div class="card-body"><strong>Error loading workspace:</strong> ${err.message}</div></div>`;
    showToast(err.message, true);
  }
}

async function bootstrap() {
  initModalHandlers();

  const sidebar = document.getElementById('sidebar');
  const backdrop = document.getElementById('sidebar-backdrop');
  const closeDrawer = () => {
    sidebar?.classList.remove('open');
    if (backdrop) backdrop.hidden = true;
  };
  document.getElementById('sidebar-toggle-btn')?.addEventListener('click', () => {
    sidebar?.classList.add('open');
    if (backdrop) backdrop.hidden = false;
  });
  document.getElementById('sidebar-close-btn')?.addEventListener('click', closeDrawer);
  backdrop?.addEventListener('click', closeDrawer);

  document.getElementById('refresh-clock-btn')?.addEventListener('click', async () => {
    try {
      await refreshGlobalState();
      await navigate();
      showToast('Synchronized with Java Clock');
    } catch (err) {
      showToast(err.message, true);
    }
  });

  try {
    await refreshGlobalState(true);
  } catch {
    const pill = document.getElementById('api-health-pill');
    const pillText = document.getElementById('api-health-text');
    if (pill && pillText) {
      pill.classList.add('offline');
      pillText.textContent = 'API Offline (port 8080)';
    }
  }

  document.getElementById('page-tour-btn')?.addEventListener('click', () => {
    startPageTour(getRouteSlug());
  });

  initTourHandlers();
  initCompanion();
  window.addEventListener('hashchange', navigate);
  await navigate();
}

bootstrap();
