// The web app's addresses. nginx already serves index.html for any unknown path, so these work
// on reload and as bookmarks.

const REPORT_TABS = { '': 'resumo', despesas: 'despesas', conferir: 'conferir' };

/** "/r/abc/despesas" -> { name: 'report', reportId: 'abc', tab: 'despesas' }. */
export function matchRoute(pathname) {
  const path = String(pathname || '/').replace(/\/+$/, '') || '/';
  if (path === '/') return { name: 'home' };
  if (path === '/conta') return { name: 'account' };

  const sample = /^\/exemplo(?:\/(despesas|conferir))?$/.exec(path);
  if (sample) return { name: 'report', sample: true, reportId: 'exemplo', tab: REPORT_TABS[sample[1] ?? ''] };

  const report = /^\/r\/([A-Za-z0-9_-]{1,32})(?:\/(despesas|conferir))?$/.exec(path);
  if (report) return { name: 'report', sample: false, reportId: report[1], tab: REPORT_TABS[report[2] ?? ''] };

  return { name: 'notFound' };
}

/** Address of a report tab: reportPath('abc', 'despesas') -> "/r/abc/despesas". */
export function reportPath(reportId, tab = 'resumo', { sample = false } = {}) {
  const base = sample ? '/exemplo' : `/r/${encodeURIComponent(reportId)}`;
  return tab === 'resumo' ? base : `${base}/${tab}`;
}

/** Paths the server answers itself (legal pages), which must load as normal pages. */
export function isServerPath(pathname) {
  return /^\/(terms|privacy|extract|v2|api)(\/|$)/.test(pathname);
}
