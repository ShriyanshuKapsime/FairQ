import * as echarts from 'echarts';

const activeCharts = new WeakMap();

export function renderChart(containerEl, option) {
  if (!containerEl) return null;
  let instance = activeCharts.get(containerEl);
  if (!instance || instance.isDisposed()) {
    instance = echarts.init(containerEl);
    activeCharts.set(containerEl, instance);
    const ro = new ResizeObserver(() => {
      if (!instance.isDisposed()) instance.resize();
    });
    ro.observe(containerEl);
  }
  instance.setOption(option, true);
  return instance;
}

export function disposeChartsIn(rootEl) {
  if (!rootEl) return;
  rootEl.querySelectorAll('.chart-box, .chart-box-tall').forEach((el) => {
    const inst = activeCharts.get(el);
    if (inst && !inst.isDisposed()) {
      inst.dispose();
    }
  });
}
