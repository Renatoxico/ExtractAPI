import { matchRoute, isServerPath } from './routes.js';

/** Current address, kept in step with the browser's history. */
export const router = $state({
  path: typeof location === 'undefined' ? '/' : location.pathname,
  search: typeof location === 'undefined' ? '' : location.search,
  route: matchRoute(typeof location === 'undefined' ? '/' : location.pathname)
});

function sync() {
  router.path = location.pathname;
  router.search = location.search;
  router.route = matchRoute(location.pathname);
}

export function navigate(to, { replace = false } = {}) {
  const url = new URL(to, location.href);
  if (url.pathname + url.search === location.pathname + location.search) return;
  history[replace ? 'replaceState' : 'pushState']({}, '', url.pathname + url.search + url.hash);
  sync();
  if (!url.hash) window.scrollTo({ top: 0 });
}

/** Turns same-site <a href="/..."> clicks into in-app navigation. Returns a cleanup function. */
export function startRouter() {
  const onPop = () => sync();
  const onClick = (event) => {
    if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    const anchor = event.target.closest?.('a[href]');
    if (!anchor || anchor.target || anchor.hasAttribute('download') || anchor.dataset.native !== undefined) return;
    const url = new URL(anchor.href, location.href);
    if (url.origin !== location.origin || isServerPath(url.pathname)) return;
    event.preventDefault();
    navigate(url.pathname + url.search + url.hash);
  };
  window.addEventListener('popstate', onPop);
  document.addEventListener('click', onClick);
  return () => {
    window.removeEventListener('popstate', onPop);
    document.removeEventListener('click', onClick);
  };
}
