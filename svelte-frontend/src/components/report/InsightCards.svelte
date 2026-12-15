<script>
  import { categoryColor, categoryShortName } from '../../lib/categoryColors.js'
  import { formatBRL, formatPercent, formatShortDate, plural } from '../../lib/formatters.js'

  let { insights, expensesHref = null } = $props()

  const WEEKDAYS = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado']
  const INITIALS = ['D', 'S', 'T', 'Q', 'Q', 'S', 'S']

  let top = $derived(insights?.topCategory)
  let rhythm = $derived(insights?.weekRhythm)
  let small = $derived(insights?.smallPurchases)
  let regulars = $derived(insights?.regulars ?? [])
  let rhythmMax = $derived(rhythm ? Math.max(...rhythm.averages.map(Number), 1) : 1)
  let peakName = $derived(rhythm ? WEEKDAYS[rhythm.peak] : '')
  let peakArticle = $derived(rhythm && (rhythm.peak === 0 || rhythm.peak === 6) ? 'o' : 'a')
  let quietArticle = $derived(rhythm && (rhythm.quiet === 0 || rhythm.quiet === 6) ? 'o' : 'a')
</script>

<div class="grid">
  {#if top}
    <article class="card card-pad insight">
      <p class="eyebrow">Para onde foi a maior parte</p>
      <p class="sentence"><strong style={`color:${categoryColor(top.category)}`}>{categoryShortName(top.category)}</strong> levou {formatPercent(top.share)} dos seus gastos: <span class="num">{formatBRL(top.total)}</span>.</p>
      <div class="meter" aria-hidden="true"><span style={`width:${top.share * 100}%;background:${categoryColor(top.category)}`}></span></div>
    </article>
  {/if}

  {#if rhythm}
    <article class="card card-pad insight">
      <p class="eyebrow">Ritmo da semana</p>
      <p class="sentence">Seu dia mais caro é {peakArticle} <strong class="accent">{peakName}</strong>; o mais leve, {quietArticle} {WEEKDAYS[rhythm.quiet]}.</p>
      <div class="week" role="img" aria-label={`Média por dia da semana. Maior: ${peakName}, ${formatBRL(rhythm.averages[rhythm.peak])}.`}>
        {#each rhythm.averages as value, i}
          <div class="day">
            <span class="day-bar" class:peak={i === rhythm.peak} style={`height:${Math.max((Number(value) / rhythmMax) * 100, 3)}%`}></span>
            <span class="day-label" aria-hidden="true">{INITIALS[i]}</span>
          </div>
        {/each}
      </div>
    </article>
  {/if}

  {#if small}
    <article class="card card-pad insight">
      <p class="eyebrow">Compras pequenas</p>
      <p class="figure num">{formatBRL(small.total)}</p>
      <p class="muted">{plural(small.count, 'compra', 'compras')} abaixo de {formatBRL(small.threshold)}{small.category ? `, a maioria em ${categoryShortName(small.category)}` : ''}. Sozinhas parecem pouco; juntas, somam {formatPercent(small.share)} do total.</p>
    </article>
  {/if}

  {#if regulars.length}
    <article class="card card-pad insight">
      <p class="eyebrow">Lugares a que você voltou</p>
      <ul class="regulars">
        {#each regulars as r (r.merchantKey)}
          <li>
            <span class="dot" style={`background:${categoryColor(r.category)}`} aria-hidden="true"></span>
            {#if expensesHref}
              <a href={expensesHref(r.merchantKey)} class="reg-name">{r.name}</a>
            {:else}
              <span class="reg-name">{r.name}</span>
            {/if}
            <span class="muted num">{r.visits}×</span>
            <span class="num reg-total">{formatBRL(r.total)}</span>
          </li>
        {/each}
      </ul>
    </article>
  {/if}

  {#if insights?.biggest || insights?.priciestDay}
    <article class="card card-pad insight">
      <p class="eyebrow">Recordes</p>
      <dl class="records">
        {#if insights.biggest}
          <div><dt>Maior compra</dt><dd><span class="rec-name">{insights.biggest.expenseName}</span><span class="num">{formatBRL(insights.biggest.amount)}</span></dd></div>
        {/if}
        {#if insights.priciestDay}
          <div><dt>Dia mais caro</dt><dd><span>{formatShortDate(insights.priciestDay.date)}</span><span class="num">{formatBRL(insights.priciestDay.total)}</span></dd></div>
        {/if}
        {#if insights.busiestDay}
          <div><dt>Dia com mais compras</dt><dd><span>{formatShortDate(insights.busiestDay.date)}</span><span class="num">{plural(insights.busiestDay.count, 'compra', 'compras')}</span></dd></div>
        {/if}
      </dl>
    </article>
  {/if}
</div>

<style>
  .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 1rem; }
  .insight { display: flex; flex-direction: column; gap: 0.75rem; }
  .sentence { font-size: 1.05rem; line-height: 1.45; }
  .accent { color: var(--primary); }
  .meter { height: 8px; border-radius: 4px; background: rgba(255, 255, 255, 0.06); overflow: hidden; }
  .meter span { display: block; height: 100%; border-radius: 4px; animation: fill 700ms ease-out both; transform-origin: left; }
  @keyframes fill { from { transform: scaleX(0); } }
  .week { height: 72px; display: flex; align-items: flex-end; gap: 6px; }
  .day { flex: 1; height: 100%; display: flex; flex-direction: column; justify-content: flex-end; align-items: center; gap: 4px; }
  .day-bar { width: 100%; border-radius: 4px; background: rgba(255, 255, 255, 0.15); }
  .day-bar.peak { background: var(--primary); }
  .day-label { font-size: 0.7rem; color: var(--text-muted); }
  .figure { font-size: 1.75rem; font-weight: 800; letter-spacing: -0.02em; }
  .regulars { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.5rem; font-size: 0.9rem; }
  .regulars li { display: flex; align-items: center; gap: 0.5rem; }
  .dot { width: 8px; height: 8px; border-radius: 50%; flex: none; }
  .reg-name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--text-main); }
  a.reg-name:hover { color: var(--primary); }
  .reg-total { font-weight: 600; min-width: 6rem; text-align: right; }
  .records { margin: 0; display: flex; flex-direction: column; gap: 0.6rem; }
  .records dt { font-size: 0.75rem; color: var(--text-muted); }
  .records dd { margin: 0; display: flex; justify-content: space-between; gap: 0.75rem; font-size: 0.9rem; font-weight: 600; }
  .rec-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
