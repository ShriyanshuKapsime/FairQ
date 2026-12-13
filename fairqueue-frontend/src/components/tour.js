const TOURS = {
  'command-centre': [
    {
      selector: '.topbar-telemetry',
      title: 'Live Engine Telemetry',
      body: 'This bar always shows your active Domain, Scheduling Policy, and AFAS weights (Urgency / Aging / Fairness Debt) straight from the Java backend.'
    },
    {
      selector: '#cc-quickstart-card',
      title: '3-Step Quick Start',
      body: 'New to FairQueue? Click "Load Domain Sample" to populate realistic requests and resources, then click "Allocate Next" to watch the Java engine score and assign the top candidate.'
    },
    {
      selector: '#cc-allocate-next-btn',
      title: 'Atomic Allocation (Allocate Next)',
      body: 'Triggers one allocation opportunity in DefaultQueueEngine. Eligible WAITING requests are scored; bypassed requests automatically accrue Fairness Debt so no request starves.'
    },
    {
      selector: '[data-fq-component="cc-queue-table"]',
      title: 'Live Queue & Lifecycle Actions',
      body: 'Track every request from WAITING -> ASSIGNED -> SERVING -> COMPLETED. Use the action buttons on each row to step requests through their lifecycle.'
    },
    {
      selector: '#companion-pill',
      title: 'Java Concept Companion',
      body: 'Want to see the exact Java classes and source code behind any control? Open the Java Companion pill anytime and click "Inspect Target".'
    }
  ],
  'allocation-explorer': [
    {
      selector: '.grid-sidebar-main > .card:first-child',
      title: 'Allocation Opportunities',
      body: 'Every time you click "Allocate Next", Java records an immutable AllocationDecisionRecord. Pick any opportunity here to audit why that request won.'
    },
    {
      selector: '.grid-sidebar-main > div',
      title: 'AFAS Score Breakdown',
      body: 'Inspect each candidate\'s exact Urgency U(i), Aging A(i), Fairness Debt F(i), weights, and final score S = wU*U + wA*A + wF*F, plus bypassed debt updates.'
    }
  ],
  'fairness-timeline': [
    {
      selector: '#ft-req-select',
      title: 'Filter by Request',
      body: 'Select a specific request (or view all) to trace its complete chronological history from arrival to completion or cancellation.'
    },
    {
      selector: '.data-table',
      title: 'Chronological Event Log',
      body: 'See every REQUEST_REGISTERED, ELIGIBLE_AT_OPPORTUNITY, REQUEST_BYPASSED_DEBT_UPDATED, and SERVICE_COMPLETED event emitted by the Java engine.'
    }
  ],
  'domain-explorer': [
    {
      selector: '.grid-sidebar-main > .card:first-child',
      title: 'Choose a Domain',
      body: 'FairQueue supports Healthcare, Banking, Education, and Government profiles—each with domain-specific urgency tiers and default resources.'
    },
    {
      selector: '#de-activate-sample-btn',
      title: 'Activate & Load Sample',
      body: 'Switches the live Java engine to this domain (cleanly resetting the queue) and loads its illustrative sample workload.'
    },
    {
      selector: '#de-cfg-form',
      title: 'Persistent Overrides',
      body: 'Tune Aging Saturation, Max Debt, and default policies for any domain. Overrides are persisted as JSON in Java under /data/.'
    }
  ],
  'ahp-policy-studio': [
    {
      selector: '#ahp-method',
      title: 'Analytic Hierarchy Process (AHP)',
      body: 'Instead of guessing weights, use Saaty 1-9 pairwise comparisons (Urgency vs Aging, Urgency vs Fairness, Aging vs Fairness) to derive normalized weights in Java.'
    },
    {
      selector: '#ahp-save-btn',
      title: 'Consistency Ratio (CR) & Profiles',
      body: 'Java computes lambdaMax, CI, and CR. If CR < 0.10, judgments are consistent. Save profiles or apply them directly to the live FairQueue AFAS engine.'
    }
  ],
  'policy-comparison': [
    {
      selector: '#pc-workload-select',
      title: 'Identical-Workload Benchmark',
      body: 'Pick a stress or domain workload and run FCFS, Static Priority, Aging Only, Aging + Debt, and FairQueue AFAS on the exact same inputs.'
    },
    {
      selector: '#pc-wait-chart',
      title: 'Visual Trade-Off Charts',
      body: 'Compare average/max waiting times against total bypasses and max fairness debt side by side.'
    }
  ],
  'scenario-builder': [
    {
      selector: '#sb-validate-btn',
      title: 'Author & Validate Workloads',
      body: 'Create custom resources and requests with arrival offsets and service durations, then validate capability compatibility and domain urgency rules in Java.'
    },
    {
      selector: '#sb-save-btn',
      title: 'Reuse in Experiments',
      body: 'Saved scenarios are stored on disk by Java and become available in Experiment Lab.'
    }
  ],
  'experiment-lab': [
    {
      selector: '#el-run-btn',
      title: 'Async Experiment Runner',
      body: 'Configure Deterministic or Seeded Stochastic multi-repetition experiments. Jobs run on a bounded Java executor without blocking the UI.'
    },
    {
      selector: '#el-mode',
      title: 'Reproducibility & Metrics',
      body: 'Compare Avg/P95/Max wait, Jain\'s Fairness Index, starvation count, and throughput across policies, then save or export to CSV/PDF.'
    }
  ],
  'experiment-reports': [
    {
      selector: '.grid-sidebar-main > .card:first-child',
      title: 'Saved & Drill-Down Reports',
      body: 'Browse all persisted ExperimentReports or inspect transient combination drill-downs sent from the Advanced Research Lab.'
    },
    {
      selector: '#er-pdf-btn',
      title: 'Java-Generated CSV & PDF',
      body: 'Export publication-ready CSV or raw PDF 1.4 reports generated directly by Java exporters.'
    }
  ],
  'advanced-research-lab': [
    {
      selector: '#arl-type',
      title: '6 Parameter Sweep Types',
      body: 'Sweep single weights, 2D weight grids, arrival load multipliers, resource capacities, service durations, or combined grids.'
    },
    {
      selector: '#arl-pareto-chart',
      title: '2D Heatmaps & Pareto Frontier',
      body: 'Explore Java-computed 2D heatmaps and Pareto-efficient policy configurations, and drill into any combination inside Experiment Reports.'
    }
  ],
  'concept-explorer': [
    {
      selector: '#ce-sandbox-form',
      title: 'Interactive AFAS Sandbox',
      body: 'Test how U(i), A(i), F(i) and weights combine into S(i) using PriorityCalculator.calculateAfasScore() in Java.'
    },
    {
      selector: '#ce-mod-filter',
      title: 'OOP Syllabus & Live Source',
      body: 'Browse all 13 FairQueue concepts and Semester III Java OOP modules, and inspect real .java source excerpts.'
    }
  ]
};

let activeTour = [];
let currentStep = 0;
let highlightedEl = null;

export function startPageTour(routeSlug) {
  const steps = TOURS[routeSlug] || TOURS['command-centre'];
  activeTour = steps;
  currentStep = 0;
  renderTourStep();
}

export function closeTour() {
  clearHighlight();
  const overlay = document.getElementById('tour-overlay');
  if (overlay) overlay.hidden = true;
}

function clearHighlight() {
  if (highlightedEl) {
    highlightedEl.classList.remove('tour-highlight');
    highlightedEl = null;
  }
}

function renderTourStep() {
  const overlay = document.getElementById('tour-overlay');
  const titleEl = document.getElementById('tour-title');
  const bodyEl = document.getElementById('tour-body');
  const stepEl = document.getElementById('tour-step-indicator');
  const prevBtn = document.getElementById('tour-prev-btn');
  const nextBtn = document.getElementById('tour-next-btn');
  const card = document.getElementById('tour-card');
  if (!overlay || !activeTour.length) return;

  clearHighlight();
  const step = activeTour[currentStep];
  const target = step.selector ? document.querySelector(step.selector) : null;

  overlay.hidden = false;
  titleEl.textContent = step.title;
  bodyEl.textContent = step.body;
  stepEl.textContent = `Step ${currentStep + 1} of ${activeTour.length}`;
  prevBtn.disabled = currentStep === 0;
  nextBtn.textContent = currentStep === activeTour.length - 1 ? 'Finish' : 'Next →';

  if (target) {
    target.classList.add('tour-highlight');
    highlightedEl = target;
    target.scrollIntoView({ behavior: 'smooth', block: 'center' });
    const rect = target.getBoundingClientRect();
    const cardWidth = 360;
    const left = Math.max(16, Math.min(window.innerWidth - cardWidth - 16, rect.left));
    const spaceBelow = window.innerHeight - rect.bottom;
    const top = spaceBelow > 210 ? rect.bottom + 12 : Math.max(16, rect.top - 200);
    card.style.left = `${left}px`;
    card.style.top = `${top}px`;
    card.style.transform = 'none';
  } else {
    card.style.left = '50%';
    card.style.top = '50%';
    card.style.transform = 'translate(-50%, -50%)';
  }
}

export function initTourHandlers() {
  document.getElementById('tour-prev-btn')?.addEventListener('click', () => {
    if (currentStep > 0) {
      currentStep--;
      renderTourStep();
    }
  });

  document.getElementById('tour-next-btn')?.addEventListener('click', () => {
    if (currentStep < activeTour.length - 1) {
      currentStep++;
      renderTourStep();
    } else {
      closeTour();
    }
  });

  document.getElementById('tour-close-btn')?.addEventListener('click', closeTour);
  document.getElementById('tour-overlay')?.addEventListener('click', (e) => {
    if (e.target.id === 'tour-overlay') closeTour();
  });

  document.addEventListener('keydown', (e) => {
    const overlay = document.getElementById('tour-overlay');
    if (e.key === 'Escape' && overlay && !overlay.hidden) {
      closeTour();
    }
  });
}
