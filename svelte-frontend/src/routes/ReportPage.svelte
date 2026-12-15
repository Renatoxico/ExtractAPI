<script>
  import { session } from '../lib/session.svelte.js'
  import { current, openReport, showSample } from '../lib/reportStore.svelte.js'
  import { exportReportCsv } from '../lib/api.js'
  import { reportPath } from '../lib/routes.js'
  import { attention as attentionOf } from '../lib/review.js'
  import { reportTitle } from '../lib/quality.js'
  import { formatBRL, formatCreatedAt, formatMonth, formatPeriod, plural } from '../lib/formatters.js'
  import ErrorBanner from '../components/ErrorBanner.svelte'
  import TrustBadge from '../components/report/TrustBadge.svelte'
  import QualityDialog from '../components/report/QualityDialog.svelte'
  import ReceiptDialog from '../components/report/ReceiptDialog.svelte'
  import SummaryTab from '../components/report/SummaryTab.svelte'
  import ExpensesTab from '../components/report/ExpensesTab.svelte'
  import ReviewTab from '../components/report/ReviewTab.svelte'

  let { route } = $props()

  let showQuality = $state(false)
  let showReceipt = $state(false)
  let exporting = $state(false)
  let exportError = $state('')

  $effect(() => {
    if (route.sample) {
      if (!current.sample) showSample()
    } else if (session.user) {
      openReport(route.reportId)
    }
  })

  let ready = $derived(Boolean(current.report) && (route.sample ? current.sample : current.reportId === route.reportId))
  let report = $derived(ready ? current.report : null)
  let quality = $derived(ready && current.quality?.reportId === report?.reportId ? current.quality : null)
  let insights = $derived(ready && current.insights?.reportId === report?.reportId ? current.insights : null)
  let attention = $derived(attentionOf(report, quality))
  let total = $derived(insights ? Number(insights.total) : (report?.expenses ?? []).reduce((s, e) => s + Number(e.amount), 0))
  let count = $derived(report?.expenses?.length ?? 0)
  let categoryCount = $derived(insights?.categories?.length ?? 0)
  let period = $derived(insights?.period)

  let title = $derived.by(() => {
    if (!report) return ''
    const docs = quality?.documents ?? []
    const base = reportTitle({ banks: docs.map(d => d.bank), documentTypes: docs.map(d => d.documentType) })
    const month = formatMonth(period?.end)
    if (base && month) return `${base} · ${month}`
    return base ?? `Relatório de ${formatCreatedAt(report.createdAt)}`
  })

  $effect(() => { if (title) document.title = `${title} · Somaí` })

  const tabs = [
    { id: 'resumo', label: 'Resumo' },
    { id: 'despesas', label: 'Despesas' },
    { id: 'conferir', label: 'Conferir' }
  ]
  const tabHref = (tab) => reportPath(route.reportId, tab, { sample: route.sample })

  async function exportCsv() {
    if (route.sample || exporting) return
    exporting = true
    exportError = ''
    const id = route.reportId
    try {
      const blob = await exportReportCsv(id)
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `somai_${id}.csv`
      document.body.appendChild(link)
      link.click()
      link.remove()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (err) {
      exportError = err.message ?? 'Não foi possível exportar o relatório.'
    } finally {
      exporting = false
    }
  }
</script>

{#if route.sample && !session.user}
  <div class="sample-note">
    <p><strong>Relatório de exemplo.</strong> Os valores são fictícios. Entre para ver o seu.</p>
    <a class="btn btn-primary btn-sm" href="/">Começar com o meu</a>
  </div>
{/if}

{#if current.error && !route.sample && current.reportId === route.reportId}
  <div class="page">
    <ErrorBanner errorCode={current.error.errorCode}
      message={current.error.errorCode === 'REPORT_NOT_FOUND' ? 'Não encontramos este relatório na sua conta.' : current.error.message}
      details={current.error.details} onDismiss={() => history.back()} />
    <a href="/">Voltar ao início</a>
  </div>
{:else if !session.authReady && !route.sample}
  <p class="muted loading">Carregando…</p>
{:else if !report}
  <div class="page" aria-busy="true">
    <div class="skeleton head"></div>
    <div class="skeleton block"></div>
    <div class="skeleton block"></div>
  </div>
{:else}
  <div class="page">
    <div class="topline">
      <nav class="crumbs" aria-label="Você está em">
        <a href="/">{route.sample ? 'Início' : 'Relatórios'}</a> <span aria-hidden="true">/</span> <span>{title}</span>
      </nav>
      <div class="tabs" role="tablist" aria-label="Seções do relatório">
        {#each tabs as tab}
          <a role="tab" href={tabHref(tab.id)} aria-selected={route.tab === tab.id} class:on={route.tab === tab.id}>
            {tab.label}
            {#if tab.id === 'conferir' && attention.total}<span class="count num">{attention.total}</span>{/if}
          </a>
        {/each}
      </div>
    </div>

    <header class="head">
      <div class="figure">
        {#if period}<p class="kicker">{formatPeriod(period.start, period.end)}</p>{/if}
        <h1 class="num">{formatBRL(total)}</h1>
        <div class="receipt-underline" aria-hidden="true"><span></span><span></span></div>
        <p class="muted sub num">{plural(count, 'despesa', 'despesas')}{categoryCount ? ` · ${plural(categoryCount, 'categoria', 'categorias')}` : ''}{period ? ` · média de ${formatBRL(total / period.dayCount)} por dia` : ''}</p>
      </div>
      <div class="side">
        {#if quality}<TrustBadge {quality} onOpen={() => (showQuality = true)} />{/if}
        <div class="actions">
          <button type="button" class="btn" onclick={exportCsv} disabled={route.sample || exporting} title={route.sample ? 'Disponível nos seus relatórios' : undefined}>
            {exporting ? 'Exportando…' : 'Exportar CSV'}
          </button>
          <button type="button" class="btn btn-primary" onclick={() => (showReceipt = true)} disabled={!insights}>Compartilhar recibo</button>
        </div>
        {#if exportError}<p class="error" role="alert">{exportError}</p>{/if}
      </div>
    </header>

    {#if route.tab === 'despesas'}
      <ExpensesTab {report} {quality} sample={route.sample} reportId={route.reportId} />
    {:else if route.tab === 'conferir'}
      <ReviewTab {report} {attention} sample={route.sample} reportId={route.reportId} />
    {:else}
      <SummaryTab {insights} {attention} sample={route.sample} reportId={route.reportId} />
    {/if}
  </div>

  {#if quality}<QualityDialog bind:open={showQuality} {quality} />{/if}
  {#if insights}<ReceiptDialog bind:open={showReceipt} {insights} {title} />{/if}
{/if}

<style>
  .page { max-width: 1240px; margin: 0 auto; display: flex; flex-direction: column; gap: 1.4rem; }
  .loading { padding: 20vh 0; text-align: center; }
  .sample-note { max-width: 1240px; margin: 0 auto 1.2rem; display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.75rem; padding: 0.7rem 0.9rem 0.7rem 1.1rem; border-radius: var(--radius-md); background: var(--primary-soft); border: 1px solid var(--primary-line); font-size: 0.9rem; }
  .topline { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 1rem; }
  .crumbs { font-size: 0.85rem; color: var(--text-muted); min-width: 0; }
  .crumbs a { color: var(--text-muted); }
  .crumbs a:hover { color: var(--text-main); }
  .crumbs span:last-child { color: var(--text-main); }
  .tabs { display: flex; gap: 4px; padding: 4px; border-radius: 12px; background: var(--card-raised); border: 1px solid var(--line); }
  .tabs a { display: inline-flex; align-items: center; gap: 0.5rem; min-height: 36px; padding: 0 1rem; border-radius: 9px; color: var(--text-muted); font-size: 0.9rem; font-weight: 500; }
  .tabs a:hover { color: var(--text-main); }
  .tabs a.on { background: var(--surface-2); color: var(--text-main); font-weight: 600; }
  .count { min-width: 20px; height: 20px; padding: 0 6px; border-radius: 10px; background: var(--amber); color: var(--amber-ink); font-size: 0.72rem; font-weight: 700; display: inline-flex; align-items: center; justify-content: center; }
  .head { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 1.5rem; }
  .figure { display: flex; flex-direction: column; gap: 0.6rem; }
  h1 { font-size: clamp(2.6rem, 6vw, 3.6rem); font-weight: 800; letter-spacing: -0.045em; line-height: 1; }
  .figure .receipt-underline { width: min(300px, 70%); }
  .sub { margin-top: 0.2rem; }
  .side { display: flex; flex-direction: column; align-items: flex-end; gap: 0.8rem; }
  .actions { display: flex; flex-wrap: wrap; gap: 0.6rem; justify-content: flex-end; }
  .error { color: #ffb4ae; font-size: 0.85rem; }
  .skeleton { border-radius: var(--radius-lg); background: linear-gradient(90deg, var(--card) 0%, var(--card-raised) 50%, var(--card) 100%); background-size: 200% 100%; animation: shimmer 1.4s infinite linear; }
  .skeleton.head { height: 140px; }
  .skeleton.block { height: 300px; }
  @keyframes shimmer { to { background-position: -200% 0; } }
  @media (max-width: 720px) {
    .side { align-items: flex-start; }
    .actions { justify-content: flex-start; }
    .tabs { width: 100%; }
    .tabs a { flex: 1; justify-content: center; padding: 0 0.5rem; }
  }
</style>
