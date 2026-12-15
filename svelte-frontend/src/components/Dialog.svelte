<script>
  /** A modal on the native <dialog>: focus is trapped, Esc closes it, the page behind is inert. */
  let { open = $bindable(false), title, wide = false, children, footer = null } = $props()
  let dialog

  $effect(() => {
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  })
</script>

<dialog bind:this={dialog} class:wide aria-labelledby="dialog-title" onclose={() => (open = false)}
  onclick={(e) => { if (e.target === dialog) open = false }}>
  {#if open}
    <div class="box">
      <header>
        <h2 id="dialog-title">{title}</h2>
        <button type="button" class="btn btn-ghost icon-btn" aria-label="Fechar" onclick={() => (open = false)}>
          <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" /></svg>
        </button>
      </header>
      <div class="body">{@render children()}</div>
      {#if footer}<footer>{@render footer()}</footer>{/if}
    </div>
  {/if}
</dialog>

<style>
  dialog {
    width: min(520px, calc(100vw - 2rem)); max-height: calc(100vh - 3rem); padding: 0; border: 1px solid var(--line-strong);
    border-radius: var(--radius-lg); background: #15181e; color: var(--text-main); box-shadow: 0 24px 80px rgba(0, 0, 0, 0.6);
  }
  dialog.wide { width: min(720px, calc(100vw - 2rem)); }
  dialog::backdrop { background: rgba(3, 5, 8, 0.7); backdrop-filter: blur(3px); }
  dialog[open] { animation: pop 180ms ease-out; }
  @keyframes pop { from { opacity: 0; transform: translateY(8px) scale(0.98); } }
  .box { display: flex; flex-direction: column; max-height: calc(100vh - 3rem); }
  header { display: flex; align-items: center; justify-content: space-between; gap: 1rem; padding: 1rem 0.75rem 0.5rem 1.35rem; }
  h2 { font-size: 1.15rem; }
  .body { padding: 0.5rem 1.35rem 1.35rem; overflow-y: auto; }
  footer { display: flex; justify-content: flex-end; gap: 0.6rem; padding: 0.9rem 1.35rem; border-top: 1px solid var(--line); }
</style>
