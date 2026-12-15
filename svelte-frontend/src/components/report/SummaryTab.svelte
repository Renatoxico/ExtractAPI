<script>
  import { reportPath } from '../../lib/routes.js'
  import AttentionCard from './AttentionCard.svelte'
  import CategoryMap from './CategoryMap.svelte'
  import SpendingChart from './SpendingChart.svelte'
  import InsightCards from './InsightCards.svelte'

  let { insights, attention, sample, reportId } = $props()

  // Dismissing hides the card until the pending items change.
  let dismissed = $state('')
  let signature = $derived(`${reportId}:${attention.uncategorized}:${attention.toReview}`)

  const expensesHref = (params) => `${reportPath(reportId, 'despesas', { sample })}?${new URLSearchParams(params)}`
</script>

<div class="summary">
  {#if attention.total && dismissed !== signature}
    <AttentionCard {attention} href={reportPath(reportId, 'conferir', { sample })} onDismiss={() => (dismissed = signature)} />
  {/if}

  {#if !insights}
    <div class="card card-pad"><p class="muted">Os destaques deste relatório não carregaram. As despesas continuam disponíveis na aba Despesas.</p></div>
  {:else if !insights.count}
    <div class="card card-pad"><p class="muted">Este relatório não tem despesas.</p></div>
  {:else}
    <section class="card card-pad">
      <div class="section-head">
        <h2 class="card-title">Para onde foi</h2>
        <p class="card-sub">Cada bloco é proporcional ao valor. Clique para ver as despesas da categoria.</p>
      </div>
      <CategoryMap categories={insights.categories} total={insights.total} hrefFor={(category) => expensesHref({ categoria: category })} />
    </section>

    {#if insights.spending?.periods?.length}
      <section class="card card-pad">
        <SpendingChart spending={insights.spending} dayCount={insights.period?.dayCount ?? 0} />
      </section>
    {/if}

    <InsightCards {insights} expensesHref={(key) => expensesHref({ busca: key })} />
  {/if}
</div>

<style>
  .summary { display: flex; flex-direction: column; gap: 1.2rem; }
  .section-head { margin-bottom: 1rem; }
</style>
