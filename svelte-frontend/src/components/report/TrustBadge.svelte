<script>
  import { trustHeadline, trustState } from '../../lib/quality.js'

  let { quality, onOpen } = $props()
  let state = $derived(trustState(quality))
</script>

<button type="button" class="badge {state}" onclick={onOpen} aria-haspopup="dialog">
  {#if state === 'verified'}
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6z" /><path d="m8.5 12 2.5 2.5 4.5-5" /></svg>
  {:else if state === 'mismatch'}
    <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="M12 7v6M12 16.5v.5" /></svg>
  {:else}
    <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="m8.5 12 2.5 2.5 4.5-5" /></svg>
  {/if}
  <span>{trustHeadline(quality)}</span>
  {#if state === 'verified'}<span class="shine" aria-hidden="true"></span>{/if}
</button>

<style>
  .badge {
    position: relative; overflow: hidden; display: inline-flex; align-items: center; gap: 0.55rem;
    min-height: 40px; padding: 0 1rem; border-radius: 999px; font-size: 0.85rem; font-weight: 600; cursor: pointer;
    border: 1px solid var(--line-strong); background: rgba(255, 255, 255, 0.05); color: #d5dce5;
  }
  .badge svg { width: 18px; height: 18px; fill: none; stroke: currentColor; stroke-width: 2.2; stroke-linecap: round; stroke-linejoin: round; flex: none; }
  .badge.verified { border-color: var(--primary-line); background: var(--primary-soft); color: #d1fae5; }
  .badge.verified svg { stroke: var(--primary); }
  .badge.mismatch { border-color: var(--amber-line); background: var(--amber-soft); color: #fde7c0; }
  .badge.mismatch svg { stroke: var(--amber); }
  .badge:hover { filter: brightness(1.12); }
  /* One quiet sweep of light when a verified report opens. */
  .shine { position: absolute; inset: 0; background: linear-gradient(100deg, transparent 30%, rgba(255, 255, 255, 0.22) 50%, transparent 70%); transform: translateX(-100%); animation: sweep 1.4s 0.4s ease-out 1 forwards; pointer-events: none; }
  @keyframes sweep { to { transform: translateX(100%); } }
</style>
