<script>
  import { onMount, tick } from 'svelte'
  import { router } from '../../lib/router.svelte.js'
  import { addExpense, recategorizeMany, removeExpense, current } from '../../lib/reportStore.svelte.js'
  import { filterExpenses, sumAmounts } from '../../lib/expenseFilters.js'
  import { categoryColor, categoryKey, categoryShortName, isUncategorized } from '../../lib/categoryColors.js'
  import { EXPENSE_CATEGORIES } from '../../lib/expenseEditing.js'
  import { formatBRL, formatShortDate, plural } from '../../lib/formatters.js'
  import CategoryDialog from './CategoryDialog.svelte'
  import AddExpenseDialog from './AddExpenseDialog.svelte'

  let { report, quality, sample, reportId } = $props()

  const params = new URLSearchParams(router.search)
  let query = $state(params.get('busca') ?? '')
  let category = $state(params.get('categoria') ?? '')
  let onlyReview = $state(params.get('filtro') === 'conferir')
  let sort = $state('date')
  let selected = $state(new Set())
  let focusIndex = $state(-1)
  let categoryDialog = $state({ open: false, names: [], rowCount: 0, initial: '' })
  let addOpen = $state(false)
  let pendingDelete = $state(null)
  let message = $state('')
  let searchInput
  let tableBody

  // Keep the filters in the address, so a link from the summary or a reload shows the same list.
  $effect(() => {
    const next = new URLSearchParams()
    if (query) next.set('busca', query)
    if (category) next.set('categoria', category)
    if (onlyReview) next.set('filtro', 'conferir')
    const search = next.toString() ? `?${next}` : ''
    if (search !== router.search) {
      history.replaceState({}, '', location.pathname + search)
      router.search = search
    }
  })

  let reviewIds = $derived(quality?.reviewExpenseIds ?? [])
  let reviewSet = $derived(new Set(reviewIds))
  let visible = $derived(filterExpenses(
    (report?.expenses ?? []).filter(e => e.expenseId !== pendingDelete?.expense.expenseId),
    { query, category, onlyReview, reviewIds, sort }))
  let visibleTotal = $derived(sumAmounts(visible))
  let reportTotal = $derived(sumAmounts(report?.expenses))
  let selectedRows = $derived(visible.filter(e => selected.has(e.expenseId)))
  let filtered = $derived(Boolean(query || category || onlyReview))
  let categoriesInReport = $derived([...new Set((report?.expenses ?? []).map(e => categoryKey(e.category)))])
  let pendingCount = $derived((report?.expenses ?? []).filter(e => reviewSet.has(e.expenseId) || isUncategorized(e.category)).length)

  $effect(() => {
    // Drop selections that are no longer on screen (filtered out or deleted).
    const ids = new Set(visible.map(e => e.expenseId))
    if ([...selected].some(id => !ids.has(id))) selected = new Set([...selected].filter(id => ids.has(id)))
    if (focusIndex >= visible.length) focusIndex = visible.length - 1
  })

  function toggle(id) {
    const next = new Set(selected)
    next.has(id) ? next.delete(id) : next.add(id)
    selected = next
  }

  function toggleAll() {
    selected = selectedRows.length === visible.length ? new Set() : new Set(visible.map(e => e.expenseId))
  }

  function openCategory(rows) {
    if (sample || !rows.length) return
    const names = [...new Set(rows.map(r => r.expenseName))]
    const rowCount = (report?.expenses ?? []).filter(e => names.includes(e.expenseName)).length
    const cats = [...new Set(rows.map(r => r.category))]
    categoryDialog = { open: true, names, rowCount, initial: cats.length === 1 && !isUncategorized(cats[0]) ? cats[0] : '' }
  }

  async function saveCategory(value) {
    const ok = await recategorizeMany(categoryDialog.names, value)
    if (ok) {
      say(`${plural(categoryDialog.rowCount, 'despesa movida', 'despesas movidas')} para ${categoryShortName(value)}.`)
      selected = new Set()
    }
  }

  // Deleting waits a few seconds, so "Desfazer" can simply cancel it.
  function scheduleDelete(expense) {
    if (sample || !expense) return
    if (pendingDelete) commitDelete()
    const timer = setTimeout(commitDelete, 5000)
    pendingDelete = { expense, timer }
  }

  async function commitDelete() {
    const pending = pendingDelete
    if (!pending) return
    clearTimeout(pending.timer)
    try {
      await removeExpense(pending.expense.expenseId)
    } catch (err) {
      say(err.message ?? 'Não foi possível excluir a despesa.')
    } finally {
      if (pendingDelete === pending) pendingDelete = null
    }
  }

  function undoDelete() {
    if (!pendingDelete) return
    clearTimeout(pendingDelete.timer)
    pendingDelete = null
    say('Exclusão desfeita.')
  }

  async function saveNew(expense) {
    await addExpense(expense)
    say('Despesa adicionada.')
  }

  function say(text) {
    message = text
    setTimeout(() => { if (message === text) message = '' }, 4000)
  }

  async function focusRow(index) {
    focusIndex = Math.max(0, Math.min(index, visible.length - 1))
    await tick()
    tableBody?.querySelectorAll('tr')[focusIndex]?.focus()
  }

  onMount(() => {
    const onKey = (e) => {
      if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.altKey) return
      if (document.querySelector('dialog[open]')) return
      const typing = /^(INPUT|SELECT|TEXTAREA)$/.test(e.target.tagName)
      if (e.key === '/' && !typing) { e.preventDefault(); searchInput?.focus(); return }
      if (e.key === 'Escape' && typing && e.target === searchInput) { searchInput.blur(); return }
      if (typing) return
      const row = visible[focusIndex]
      switch (e.key) {
        case 'j': case 'ArrowDown': e.preventDefault(); focusRow(focusIndex + 1); break
        case 'k': case 'ArrowUp': e.preventDefault(); focusRow(focusIndex - 1); break
        case 'x': if (row) { e.preventDefault(); toggle(row.expenseId) } break
        case 'c': e.preventDefault(); openCategory(selectedRows.length ? selectedRows : row ? [row] : []); break
        case 'n': if (!sample) { e.preventDefault(); addOpen = true } break
        case 'Delete': case 'Backspace': if (row && !selectedRows.length) { e.preventDefault(); scheduleDelete(row) } break
        case 'z': if (pendingDelete) { e.preventDefault(); undoDelete() } break
      }
    }
    window.addEventListener('keydown', onKey)
    return () => {
      window.removeEventListener('keydown', onKey)
      if (pendingDelete) commitDelete()
    }
  })

  const latestDate = $derived([...(report?.expenses ?? [])].map(e => e.date).sort().at(-1) ?? '')
</script>

<div class="expenses">
  <div class="toolbar">
    <label class="search">
      <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7" /><path d="m20 20-4-4" /></svg>
      <span class="sr-only">Buscar despesas</span>
      <input bind:this={searchInput} bind:value={query} type="search" placeholder="Buscar por nome" />
      <kbd aria-hidden="true">/</kbd>
    </label>
    <label class="select">
      <span class="sr-only">Categoria</span>
      <select class="input" bind:value={category}>
        <option value="">Todas as categorias</option>
        {#each EXPENSE_CATEGORIES.filter(c => categoriesInReport.includes(c)) as c}<option value={c}>{c}</option>{/each}
      </select>
    </label>
    <button type="button" class="chip" class:on={onlyReview} aria-pressed={onlyReview} onclick={() => (onlyReview = !onlyReview)} disabled={!pendingCount && !onlyReview}>
      A conferir{pendingCount ? ` (${pendingCount})` : ''}
    </button>
    <label class="select">
      <span class="sr-only">Ordenar</span>
      <select class="input" bind:value={sort}>
        <option value="date">Mais recentes</option>
        <option value="amount">Maiores valores</option>
        <option value="name">Nome (A–Z)</option>
      </select>
    </label>
    <button type="button" class="btn btn-primary" onclick={() => (addOpen = true)} disabled={sample} title={sample ? 'Disponível nos seus relatórios' : 'Atalho: n'}>+ Adicionar despesa</button>
  </div>

  {#if selectedRows.length}
    <div class="bulk" role="region" aria-label="Ações para as despesas selecionadas">
      <p><strong>{plural(selectedRows.length, 'despesa selecionada', 'despesas selecionadas')}</strong> <span class="num">{formatBRL(sumAmounts(selectedRows))}</span></p>
      <div class="bulk-actions">
        <button type="button" class="btn btn-primary btn-sm" onclick={() => openCategory(selectedRows)} disabled={sample || current.saving}>Mudar categoria <kbd>c</kbd></button>
        <button type="button" class="btn btn-ghost btn-sm" onclick={() => (selected = new Set())}>Limpar seleção</button>
      </div>
    </div>
  {/if}

  <div class="table-wrap card">
    <table>
      <thead>
        <tr>
          <th class="check"><input type="checkbox" aria-label="Selecionar todas as despesas visíveis" checked={visible.length > 0 && selectedRows.length === visible.length} onchange={toggleAll} disabled={!visible.length} /></th>
          <th>Data</th>
          <th>Estabelecimento</th>
          <th>Categoria</th>
          <th class="hide-sm">Origem</th>
          <th class="amount">Valor</th>
          <th class="actions"><span class="sr-only">Ações</span></th>
        </tr>
      </thead>
      <tbody bind:this={tableBody}>
        {#each visible as e, i (e.expenseId)}
          {@const uncategorized = isUncategorized(e.category)}
          <tr tabindex="-1" class:sel={selected.has(e.expenseId)} class:focus={focusIndex === i} onfocus={() => (focusIndex = i)}>
            <td class="check"><input type="checkbox" aria-label={`Selecionar ${e.expenseName}`} checked={selected.has(e.expenseId)} onchange={() => toggle(e.expenseId)} /></td>
            <td class="date num">{formatShortDate(e.date)}</td>
            <td class="name">
              <span>{e.expenseName}</span>
              {#if reviewSet.has(e.expenseId)}<span class="flag" title="O leitor não conseguiu confirmar este valor">a conferir</span>{/if}
            </td>
            <td>
              <button type="button" class="cat" class:missing={uncategorized} style={`--c:${categoryColor(e.category)}`} onclick={() => openCategory([e])} disabled={sample} aria-label={`Categoria: ${uncategorized ? 'sem categoria' : e.category}. Mudar`}>
                <span class="cat-dot" aria-hidden="true"></span>{uncategorized ? 'Sem categoria' : categoryShortName(e.category)}
              </button>
            </td>
            <td class="hide-sm muted">{e.source === 'MANUAL' ? 'Manual' : 'Extrato'}</td>
            <td class="amount num">{formatBRL(e.amount)}</td>
            <td class="actions">
              <button type="button" class="btn btn-ghost btn-sm icon-btn" aria-label={`Excluir ${e.expenseName}`} onclick={() => scheduleDelete(e)} disabled={sample}>
                <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" /></svg>
              </button>
            </td>
          </tr>
        {:else}
          <tr><td colspan="7" class="empty">{filtered ? 'Nenhuma despesa com esses filtros.' : 'Este relatório não tem despesas.'}
            {#if filtered}<button type="button" class="btn btn-ghost btn-sm" onclick={() => { query = ''; category = ''; onlyReview = false }}>Limpar filtros</button>{/if}
          </td></tr>
        {/each}
      </tbody>
    </table>
  </div>

  <div class="foot">
    <p class="num"><strong>{plural(visible.length, 'despesa', 'despesas')}</strong>{#if filtered} <span class="muted">com esses filtros</span>{/if} · <strong>{formatBRL(visibleTotal)}</strong>{#if filtered} <span class="muted">de {formatBRL(reportTotal)}</span>{/if}</p>
    <p class="keys muted" aria-hidden="true"><span><kbd>j</kbd> <kbd>k</kbd> navegar</span><span><kbd>x</kbd> selecionar</span><span><kbd>c</kbd> categoria</span><span><kbd>n</kbd> nova</span><span><kbd>⌫</kbd> excluir</span></p>
  </div>
</div>

{#if pendingDelete || message}
  <div class="toast" role="status" aria-live="polite">
    {#if pendingDelete}
      <span>Despesa excluída: {pendingDelete.expense.expenseName}</span>
      <button type="button" class="btn btn-sm" onclick={undoDelete}>Desfazer <kbd>z</kbd></button>
    {:else}
      <span>{message}</span>
    {/if}
  </div>
{/if}

<CategoryDialog bind:open={categoryDialog.open} names={categoryDialog.names} rowCount={categoryDialog.rowCount} initial={categoryDialog.initial} onSave={saveCategory} />
<AddExpenseDialog bind:open={addOpen} defaultDate={latestDate} onSave={saveNew} />

<style>
  .expenses { display: flex; flex-direction: column; gap: 1rem; min-width: 0; }
  .toolbar { display: flex; flex-wrap: wrap; gap: 0.6rem; align-items: center; }
  .search { flex: 1 1 280px; display: flex; align-items: center; gap: 0.6rem; min-height: 44px; padding: 0 0.85rem; border-radius: var(--radius-sm); background: var(--card-raised); border: 1px solid var(--line-strong); }
  .search:focus-within { border-color: var(--primary); box-shadow: 0 0 0 3px var(--primary-soft); }
  .search svg { width: 18px; height: 18px; fill: none; stroke: var(--text-muted); stroke-width: 2; flex: none; }
  .search input { flex: 1; min-width: 0; border: 0; outline: none; background: transparent; }
  .select .input { min-width: 11rem; background: var(--card-raised); }
  .chip { min-height: 44px; padding: 0 1rem; border-radius: 999px; border: 1px solid var(--amber-line); background: transparent; color: #fcd9a0; font-weight: 500; cursor: pointer; }
  .chip.on { background: var(--amber-soft); border-color: var(--amber); }
  .chip:disabled { opacity: 0.4; cursor: default; }
  .bulk { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.75rem; padding: 0.6rem 0.75rem 0.6rem 1rem; border-radius: var(--radius-md); background: #10251c; border: 1px solid var(--primary-line); }
  .bulk .num { color: #a7d7c2; margin-left: 0.4rem; }
  .bulk-actions { display: flex; gap: 0.5rem; }
  .bulk kbd { background: rgba(0, 0, 0, 0.15); color: var(--primary-ink); border-color: rgba(0, 0, 0, 0.2); }
  /* Size containment: the table scrolls inside the card instead of widening the page on phones. */
  .table-wrap { overflow-x: auto; contain: inline-size; -webkit-overflow-scrolling: touch; }
  table { width: 100%; min-width: 760px; border-collapse: collapse; font-size: 0.9rem; }
  th { padding: 0.85rem 0.6rem; text-align: left; font-size: 0.72rem; font-weight: 600; letter-spacing: 0.08em; text-transform: uppercase; color: var(--text-muted); }
  td { padding: 0.55rem 0.6rem; border-top: 1px solid var(--line); vertical-align: middle; }
  tr.sel td { background: rgba(16, 185, 129, 0.07); }
  tr.focus td { background: rgba(255, 255, 255, 0.035); }
  tr.sel.focus td { background: rgba(16, 185, 129, 0.11); }
  tr:focus { outline: none; }
  tr:focus-visible td:first-child { box-shadow: inset 3px 0 0 var(--primary); }
  .check { width: 44px; padding-left: 1rem; }
  .check input { width: 16px; height: 16px; accent-color: var(--primary); }
  .date { white-space: nowrap; color: var(--text-muted); width: 5.5rem; }
  .name span:first-child { font-weight: 500; }
  .flag { margin-left: 0.5rem; padding: 2px 7px; border-radius: 999px; font-size: 0.7rem; font-weight: 600; background: var(--amber-soft); color: #fcd34d; white-space: nowrap; }
  .cat { display: inline-flex; align-items: center; gap: 0.45rem; padding: 4px 10px; border-radius: 999px; border: 1px solid var(--line-strong); background: rgba(255, 255, 255, 0.03); font-size: 0.8rem; font-weight: 500; cursor: pointer; white-space: nowrap; }
  .cat:hover:not(:disabled) { background: var(--surface-1); }
  .cat:disabled { cursor: default; }
  .cat.missing { border-color: rgba(245, 158, 11, 0.6); color: #fde7c0; }
  .cat-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--c); }
  .amount { text-align: right; font-weight: 600; white-space: nowrap; padding-right: 0.5rem; }
  .actions { width: 48px; text-align: right; padding-right: 0.6rem; }
  .actions .btn { color: var(--text-muted); width: 34px; }
  .actions .btn:hover:not(:disabled) { color: #ffb4ae; }
  .empty { padding: 2rem; text-align: center; color: var(--text-muted); }
  .foot { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 0.75rem; padding: 0.85rem 1.1rem; border-radius: var(--radius-md); background: var(--card-raised); border: 1px solid var(--line); font-size: 0.9rem; position: sticky; bottom: 0.75rem; }
  .keys { display: flex; flex-wrap: wrap; gap: 0.9rem; font-size: 0.75rem; }
  .toast { position: fixed; left: 50%; bottom: 1.5rem; transform: translateX(-50%); z-index: 60; display: flex; align-items: center; gap: 1rem; padding: 0.6rem 0.7rem 0.6rem 1.1rem; border-radius: 14px; background: #1f242d; border: 1px solid var(--line-strong); box-shadow: 0 12px 40px rgba(0, 0, 0, 0.5); font-size: 0.9rem; max-width: calc(100vw - 2rem); }
  @media (max-width: 720px) {
    .hide-sm { display: none; }
    table { min-width: 560px; }
    .keys { display: none; }
    .foot { bottom: calc(4.6rem + env(safe-area-inset-bottom)); }
    .toast { bottom: calc(5rem + env(safe-area-inset-bottom)); }
  }
</style>
