<script>
  import { recategorize, removeExpense, setReviewed } from '../../lib/reportStore.svelte.js'
  import { reportPath } from '../../lib/routes.js'
  import { EXPENSE_CATEGORIES } from '../../lib/expenseEditing.js'
  import { categoryColor, categoryShortName } from '../../lib/categoryColors.js'
  import { formatBRL, formatShortDate, plural } from '../../lib/formatters.js'
  import CategoryDialog from './CategoryDialog.svelte'

  let { report, attention, sample, reportId } = $props()

  let dialog = $state({ open: false, names: [], rowCount: 0 })
  let busyId = $state(null)
  let toast = $state(null)
  let error = $state('')

  // The categories people pick most, offered as one-click buttons.
  const QUICK = ['Restaurante / Lanches', 'Supermercado', 'Transporte / Auto', 'Outros / Transferências']

  async function classify(name, category) {
    if (sample) return
    busyId = name
    error = ''
    try {
      await recategorize(name, category)
      show(`${name} agora é ${categoryShortName(category)}.`)
    } catch (err) {
      error = err.message
    } finally {
      busyId = null
    }
  }

  async function confirm(expense) {
    if (sample) return
    busyId = expense.expenseId
    error = ''
    try {
      await setReviewed(expense.expenseId, true)
      show('Marcado como certo.', () => setReviewed(expense.expenseId, false))
    } catch (err) {
      error = err.message
    } finally {
      busyId = null
    }
  }

  async function remove(expense) {
    if (sample) return
    busyId = expense.expenseId
    error = ''
    try {
      await removeExpense(expense.expenseId)
      show('Despesa excluída.')
    } catch (err) {
      error = err.message
    } finally {
      busyId = null
    }
  }

  function show(text, undo = null) {
    const entry = { text, undo }
    toast = entry
    setTimeout(() => { if (toast === entry) toast = null }, 6000)
  }

  async function runUndo() {
    const undo = toast?.undo
    toast = null
    if (undo) {
      try { await undo() } catch (err) { error = err.message }
    }
  }

  function openPicker(entry) {
    dialog = { open: true, names: [entry.name], rowCount: entry.expenses.length }
  }
</script>

<div class="review">
  {#if error}<p class="error" role="alert">{error}</p>{/if}
  {#if sample}<p class="muted">No exemplo, os botões ficam desligados. No seu relatório, cada escolha já vale na hora.</p>{/if}

  {#if !attention.total}
    <div class="card card-pad done">
      <span class="done-icon" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="m6 12.5 4 4 8-9" /></svg></span>
      <div>
        <h2 class="card-title">Tudo em ordem</h2>
        <p class="muted">Nada para conferir neste relatório.</p>
      </div>
      <a class="btn" href={reportPath(reportId, 'resumo', { sample })}>Voltar ao resumo</a>
    </div>
  {/if}

  {#if attention.uncategorizedNames.length}
    <section class="card card-pad">
      <h2 class="card-title">Sem categoria</h2>
      <p class="card-sub">Escolha uma vez por nome: a categoria vale para todas as despesas com esse nome.</p>
      <ul class="items">
        {#each attention.uncategorizedNames as entry (entry.name)}
          <li class="item">
            <div class="item-main">
              <p class="item-name">{entry.name}</p>
              <p class="muted num">{plural(entry.expenses.length, 'despesa', 'despesas')} · {formatBRL(entry.total)}</p>
            </div>
            <div class="quick">
              {#each QUICK.filter(c => EXPENSE_CATEGORIES.includes(c)) as c}
                <button type="button" class="pill" style={`--c:${categoryColor(c)}`} onclick={() => classify(entry.name, c)} disabled={sample || busyId !== null}>{categoryShortName(c)}</button>
              {/each}
              <button type="button" class="btn btn-sm" onclick={() => openPicker(entry)} disabled={sample || busyId !== null}>Outra…</button>
            </div>
          </li>
        {/each}
      </ul>
    </section>
  {/if}

  {#if attention.reviewExpenses.length}
    <section class="card card-pad">
      <h2 class="card-title">Valores para conferir</h2>
      <p class="card-sub">O leitor não conseguiu confirmar estas linhas com o total do documento. Compare com o PDF: se estiver certo, marque; se não for gasto seu, exclua.</p>
      <ul class="items">
        {#each attention.reviewExpenses as e (e.expenseId)}
          <li class="item">
            <div class="item-main">
              <p class="item-name">{e.expenseName}</p>
              <p class="muted num">{formatShortDate(e.date)} · {categoryShortName(e.category)}</p>
            </div>
            <p class="item-amount num">{formatBRL(e.amount)}</p>
            <div class="quick">
              <button type="button" class="btn btn-primary btn-sm" onclick={() => confirm(e)} disabled={sample || busyId !== null}>Está certo</button>
              <button type="button" class="btn btn-danger btn-sm" onclick={() => remove(e)} disabled={sample || busyId !== null}>Excluir</button>
            </div>
          </li>
        {/each}
      </ul>
    </section>
  {/if}
</div>

{#if toast}
  <div class="toast" role="status" aria-live="polite">
    <span>{toast.text}</span>
    {#if toast.undo}<button type="button" class="btn btn-sm" onclick={runUndo}>Desfazer</button>{/if}
  </div>
{/if}

<CategoryDialog bind:open={dialog.open} names={dialog.names} rowCount={dialog.rowCount} onSave={(c) => classify(dialog.names[0], c)} />

<style>
  .review { display: flex; flex-direction: column; gap: 1.1rem; }
  .error { color: #ffb4ae; }
  .done { display: flex; flex-wrap: wrap; align-items: center; gap: 1rem; }
  .done > div { flex: 1; min-width: 12rem; }
  .done-icon { width: 48px; height: 48px; border-radius: 14px; background: var(--primary-soft); display: flex; align-items: center; justify-content: center; }
  .done-icon svg { width: 26px; height: 26px; fill: none; stroke: var(--primary); stroke-width: 2.6; stroke-linecap: round; stroke-linejoin: round; }
  .items { list-style: none; margin: 1rem 0 0; padding: 0; display: flex; flex-direction: column; }
  .item { display: flex; flex-wrap: wrap; align-items: center; gap: 0.75rem 1rem; padding: 0.85rem 0; border-top: 1px solid var(--line); animation: in 250ms ease-out; }
  @keyframes in { from { opacity: 0; } }
  .item-main { flex: 1; min-width: 12rem; }
  .item-name { font-weight: 600; }
  .item-main .muted { font-size: 0.82rem; }
  .item-amount { font-weight: 700; min-width: 6.5rem; text-align: right; }
  .quick { display: flex; flex-wrap: wrap; gap: 0.4rem; }
  .pill { display: inline-flex; align-items: center; gap: 0.4rem; min-height: 34px; padding: 0 0.8rem; border-radius: 999px; border: 1px solid color-mix(in srgb, var(--c) 55%, transparent); background: color-mix(in srgb, var(--c) 14%, transparent); font-size: 0.8rem; font-weight: 600; cursor: pointer; }
  .pill:hover:not(:disabled) { background: color-mix(in srgb, var(--c) 26%, transparent); }
  .pill:disabled { opacity: 0.45; cursor: default; }
  .toast { position: fixed; left: 50%; bottom: 1.5rem; transform: translateX(-50%); z-index: 60; display: flex; align-items: center; gap: 1rem; padding: 0.6rem 0.7rem 0.6rem 1.1rem; border-radius: 14px; background: #1f242d; border: 1px solid var(--line-strong); box-shadow: 0 12px 40px rgba(0, 0, 0, 0.5); font-size: 0.9rem; }
  @media (max-width: 720px) { .toast { bottom: calc(5rem + env(safe-area-inset-bottom)); } }
</style>
