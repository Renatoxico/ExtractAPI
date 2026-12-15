<script>
  import { categoryColor, categoryShortName } from '../../lib/categoryColors.js'
  import { formatBRL, formatCompactBRL, formatShortDate } from '../../lib/formatters.js'

  /** spending: the insights endpoint's { granularity, categories, periods }. */
  let { spending, dayCount = 0 } = $props()

  const MAX_STACKED = 4
  let active = $state(-1)

  // The biggest categories get their own color; the rest stack together as "Outras".
  let named = $derived((spending?.categories ?? []).slice(0, MAX_STACKED))
  // Days with no spending still get a (empty) column, so the bars line up with the calendar.
  let filled = $derived.by(() => {
    const list = spending?.periods ?? []
    if (spending?.granularity !== 'DAY' || list.length < 2) return list
    const byDay = new Map(list.map(p => [p.start, p]))
    const out = []
    const end = new Date(`${list[list.length - 1].start}T00:00:00Z`)
    for (let d = new Date(`${list[0].start}T00:00:00Z`); d <= end; d.setUTCDate(d.getUTCDate() + 1)) {
      const key = d.toISOString().slice(0, 10)
      out.push(byDay.get(key) ?? { start: key, total: 0, count: 0, slices: [] })
    }
    return out
  })
  let periods = $derived(filled.map(p => {
    const slices = named.map(category => ({ category, total: Number(p.slices.find(s => s.category === category)?.total ?? 0) }))
    const rest = Number(p.total) - slices.reduce((s, x) => s + x.total, 0)
    if (rest > 0.004) slices.push({ category: 'Outras', total: rest })
    return { ...p, total: Number(p.total), slices }
  }))
  let max = $derived(Math.max(...periods.map(p => p.total), 1))
  let units = $derived(spending?.granularity === 'WEEK' ? Math.max(periods.length, 1) : Math.max(dayCount, periods.length, 1))
  let average = $derived(periods.reduce((s, p) => s + p.total, 0) / units)
  let ticks = $derived(periods.length <= 1 ? periods : [0, 0.25, 0.5, 0.75, 1].map(f => periods[Math.round(f * (periods.length - 1))]).filter((p, i, a) => a.indexOf(p) === i))
  let unit = $derived(spending?.granularity === 'WEEK' ? 'semana' : 'dia')
  let focus = $derived(active >= 0 ? periods[active] : null)

  const colorOf = (category) => category === 'Outras' ? '#5b6472' : categoryColor(category)
  const periodLabel = (p) => spending?.granularity === 'WEEK' ? `Semana de ${formatShortDate(p.start)}` : formatShortDate(p.start)
</script>

<div class="chart">
  <div class="head">
    <div>
      <h2 class="card-title">Gastos ao longo do {spending?.granularity === 'WEEK' ? 'período' : 'mês'}</h2>
      <p class="card-sub">Por {unit}, empilhado por categoria. A linha tracejada é a média por {unit}: <span class="num">{formatBRL(average)}</span>.</p>
    </div>
    <ul class="legend">
      {#each [...named, ...(periods.some(p => p.slices.some(s => s.category === 'Outras')) ? ['Outras'] : [])] as category}
        <li><span style={`background:${colorOf(category)}`}></span>{category === 'Outras' ? 'Outras' : categoryShortName(category)}</li>
      {/each}
    </ul>
  </div>

  <div class="plot" role="img" aria-label={`Gastos por ${unit}. Maior: ${formatBRL(max)}. Média: ${formatBRL(average)}.`}>
    <div class="avg" style={`bottom:${(average / max) * 100}%`} aria-hidden="true"></div>
    {#each periods as p, i (p.start)}
      <button type="button" class="col" class:on={active === i} aria-label={`${periodLabel(p)}: ${formatBRL(p.total)}`}
        onmouseenter={() => (active = i)} onmouseleave={() => (active = -1)} onfocus={() => (active = i)} onblur={() => (active = -1)}>
        <span class="stack" style={`height:${(p.total / max) * 100}%;animation-delay:${i * 12}ms`}>
          {#each p.slices as s}
            {#if s.total > 0}<span style={`flex:${s.total};background:${colorOf(s.category)}`}></span>{/if}
          {/each}
        </span>
      </button>
    {/each}
    {#if focus}
      <div class="tip" style={`left:${((active + 0.5) / periods.length) * 100}%`} role="status">
        <p class="tip-title">{periodLabel(focus)} · <span class="num">{formatBRL(focus.total)}</span></p>
        {#each focus.slices.filter(s => s.total > 0) as s}
          <p class="tip-row"><span style={`background:${colorOf(s.category)}`}></span>{s.category === 'Outras' ? 'Outras' : categoryShortName(s.category)} <span class="num">{formatBRL(s.total)}</span></p>
        {/each}
      </div>
    {/if}
  </div>
  <div class="axis num" aria-hidden="true">
    {#each ticks as p}<span>{formatShortDate(p.start)}</span>{/each}
  </div>
  <p class="sr-only">Maior {unit}: {formatCompactBRL(max)}.</p>
</div>

<style>
  .chart { display: flex; flex-direction: column; gap: 0.9rem; }
  .head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: flex-end; gap: 0.75rem; }
  .legend { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 0.4rem 0.9rem; font-size: 0.78rem; color: var(--text-muted); }
  .legend li { display: flex; align-items: center; gap: 6px; }
  .legend span { width: 10px; height: 10px; border-radius: 3px; }
  .plot { position: relative; height: 210px; display: flex; align-items: flex-end; gap: clamp(2px, 0.5vw, 6px); border-bottom: 1px solid var(--line-strong); }
  .avg { position: absolute; left: 0; right: 0; border-top: 1px dashed rgba(255, 255, 255, 0.35); pointer-events: none; }
  .col { flex: 1; min-width: 0; height: 100%; display: flex; align-items: flex-end; padding: 0; border: 0; background: transparent; cursor: default; border-radius: 4px; }
  .col.on { background: rgba(255, 255, 255, 0.04); }
  .stack { width: 100%; display: flex; flex-direction: column-reverse; gap: 1px; border-radius: 4px 4px 2px 2px; overflow: hidden; transform-origin: bottom; animation: rise 500ms cubic-bezier(.2, .8, .2, 1) both; }
  .stack span { min-height: 1px; }
  @keyframes rise { from { transform: scaleY(0); } }
  .axis { display: flex; justify-content: space-between; color: var(--text-muted); font-size: 0.75rem; }
  .tip {
    position: absolute; top: -0.5rem; transform: translate(-50%, -100%); z-index: 5; min-width: 180px;
    padding: 0.6rem 0.75rem; border-radius: 12px; background: #1b1f27; border: 1px solid var(--line-strong);
    box-shadow: 0 10px 30px rgba(0, 0, 0, 0.45); font-size: 0.8rem; pointer-events: none;
  }
  .tip-title { font-weight: 700; margin-bottom: 0.3rem; white-space: nowrap; }
  .tip-row { display: flex; align-items: center; gap: 6px; color: var(--text-muted); white-space: nowrap; }
  .tip-row .num { margin-left: auto; padding-left: 0.75rem; color: var(--text-main); }
  .tip-row span:first-child { width: 8px; height: 8px; border-radius: 2px; }
</style>
