<script>
  import { attentionSummary } from '../../lib/review.js'
  import { plural } from '../../lib/formatters.js'

  let { attention, href, onDismiss } = $props()
</script>

<section class="attention" aria-label="Para conferir">
  <span class="icon" aria-hidden="true">
    <svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9" /><path d="M12 7v6M12 16.5v.5" /></svg>
  </span>
  <div class="text">
    <p class="title">{plural(attention.total, 'coisa para conferir', 'coisas para conferir')}</p>
    <p class="muted">{attentionSummary(attention)}</p>
  </div>
  <a class="btn btn-amber" {href}>Resolver agora</a>
  <button type="button" class="btn btn-ghost icon-btn" aria-label="Dispensar por agora" onclick={onDismiss}>
    <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" /></svg>
  </button>
</section>

<style>
  .attention { display: flex; flex-wrap: wrap; align-items: center; gap: 1rem; padding: 0.9rem 1rem 0.9rem 1.2rem; border-radius: var(--radius-md); background: var(--card-raised); border: 1px solid var(--amber-line); animation: drop 300ms ease-out; }
  @keyframes drop { from { opacity: 0; transform: translateY(-6px); } }
  .icon { width: 40px; height: 40px; border-radius: 12px; background: var(--amber-soft); display: flex; align-items: center; justify-content: center; flex: none; }
  .icon svg { width: 20px; height: 20px; fill: none; stroke: var(--amber); stroke-width: 2; stroke-linecap: round; }
  .text { flex: 1; min-width: 14rem; }
  .title { font-weight: 600; }
  .text .muted { font-size: 0.88rem; }
</style>
