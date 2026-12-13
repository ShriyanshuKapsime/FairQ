import { refreshGlobalState } from './state/store.js';
import { initModalHandlers, initTooltips, showToast } from './components/ui.js';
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
    title: 'Live Demo',
    nav: 'command-centre',
    render: renderCommandCentre
  },
  'allocation-explorer': {
    title: 'Decision Audit',
    nav: 'allocation-explorer',
    render: renderAllocationExplorer
  },
  'fairness-timeline': {
    title: 'Decision Audit',
    nav: 'allocation-explorer',
    render: renderFairnessTimeline
  },
  'domain-explorer': {
    title: 'Domains & AHP',
    nav: 'domain-explorer',
    render: renderDomainExplorer
  },
  'ahp-policy-studio': {
    title: 'Domains & AHP',
    nav: 'domain-explorer',
    render: renderAhpPolicyStudio
  },
  'policy-comparison': {
    title: 'Benchmarks & Lab',
    nav: 'policy-comparison',
    render: renderPolicyComparison
  },
  'scenario-builder': {
    title: 'Benchmarks & Lab',
    nav: 'policy-comparison',
    render: renderScenarioBuilder
  },
  'experiment-lab': {
    title: 'Benchmarks & Lab',
    nav: 'policy-comparison',
    render: renderExperimentLab
  },
  'experiment-reports': {
    title: 'Benchmarks & Lab',
    nav: 'policy-comparison',
    render: renderExperimentReports
  },
  'advanced-research-lab': {
    title: 'Benchmarks & Lab',
    nav: 'policy-comparison',
    render: renderAdvancedResearchLab
  },
  'concept-explorer': {
    title: 'Concepts & Code',
    nav: 'concept-explorer',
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

  document.querySelectorAll('.nav-item').forEach((el) => {
    el.classList.toggle('active', el.dataset.route === (route.nav || slug));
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
  initTooltips();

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
