<script>
  import { session } from '../lib/session.svelte.js'
  import { current } from '../lib/reportStore.svelte.js'
  import { reportPath } from '../lib/routes.js'

  let { route, user } = $props()

  // "Relatórios" goes back to the report last opened, or the latest one in the history.
  let reportHref = $derived.by(() => {
    if (current.reportId && !current.sample) return reportPath(current.reportId)
    const latest = session.history[0]
    return latest ? reportPath(latest.reportId) : '/exemplo'
  })
  let initial = $derived((user?.displayName ?? user?.email ?? '?').trim().charAt(0).toUpperCase())
</script>

<nav class="rail" aria-label="Navegação principal">
  <a class="brand" href="/" aria-label="Somaí, início">
    <img src="/somai-icon.png" alt="" width="40" height="40" />
  </a>
  <a class="item" href="/" aria-current={route.name === 'home' ? 'page' : undefined}>
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 11 12 4l9 7v9h-6v-6H9v6H3z" /></svg>
    <span>Início</span>
  </a>
  <a class="item" href={reportHref} aria-current={route.name === 'report' ? 'page' : undefined}>
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 3h9l4 4v14H6z" /><path d="M9 12h7M9 16h7M9 8h3" /></svg>
    <span>{user ? 'Relatório' : 'Exemplo'}</span>
  </a>
  <div class="spacer"></div>
  <a class="item account" href="/conta" aria-current={route.name === 'account' ? 'page' : undefined} aria-label="Conta">
    {#if user?.photoURL}
      <img class="avatar" src={user.photoURL} alt="" referrerpolicy="no-referrer" />
    {:else}
      <span class="avatar">{user ? initial : ''}
        {#if !user}<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4" /><path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6" /></svg>{/if}
      </span>
    {/if}
    <span>Conta</span>
  </a>
</nav>

<style>
  .rail {
    position: sticky; top: 0; height: 100vh; width: 76px; flex: none;
    display: flex; flex-direction: column; align-items: center; gap: 0.4rem;
    padding: 1.1rem 0; background: var(--bg-rail); border-right: 1px solid var(--line); z-index: 20;
  }
  .brand { margin-bottom: 1rem; border-radius: 12px; }
  .brand img { display: block; border-radius: 12px; }
  .item {
    width: 60px; min-height: 52px; border-radius: 12px; display: flex; flex-direction: column;
    align-items: center; justify-content: center; gap: 3px; color: var(--text-muted); font-size: 0.66rem; font-weight: 600;
  }
  .item:hover { color: var(--text-main); background: var(--surface-1); }
  .item[aria-current='page'] { color: var(--primary); background: var(--primary-soft); }
  .item svg { width: 21px; height: 21px; fill: none; stroke: currentColor; stroke-width: 2; stroke-linejoin: round; stroke-linecap: round; }
  .spacer { flex: 1; }
  .avatar {
    width: 32px; height: 32px; border-radius: 50%; background: var(--surface-2); color: var(--text-main);
    display: inline-flex; align-items: center; justify-content: center; font-size: 0.8rem; font-weight: 700; object-fit: cover;
  }
  .avatar svg { width: 18px; height: 18px; }
  @media (max-width: 720px) {
    .rail {
      position: fixed; top: auto; bottom: 0; left: 0; right: 0; height: auto; width: auto;
      flex-direction: row; justify-content: space-around; padding: 0.35rem 0.5rem calc(0.35rem + env(safe-area-inset-bottom));
      border-right: 0; border-top: 1px solid var(--line); background: rgba(15, 17, 22, 0.96); backdrop-filter: blur(16px);
    }
    .brand, .spacer { display: none; }
    .item { width: auto; flex: 1; }
  }
</style>
