<script>
  import { session, refreshHistory } from '../lib/session.svelte.js'
  import { formatBRL, formatCount } from '../lib/formatters.js'
  import { reportPath } from '../lib/routes.js'
  import { historyBadge, historyPeriod, historySeal, historyTitle } from '../lib/reportLabels.js'
  import UploadPanel from '../components/UploadPanel.svelte'
  import Landing from '../components/Landing.svelte'

  let firstName = $derived((session.user?.displayName ?? '').trim().split(/\s+/)[0])
</script>

{#if !session.authReady}
  <div class="loading" aria-busy="true"><span class="muted">Carregando…</span></div>
{:else if !session.user}
  <Landing />
{:else}
  <div class="home">
    <header>
      <p class="kicker">{firstName ? `Olá, ${firstName}` : 'Olá'}</p>
      <h1>Para onde foi seu dinheiro?</h1>
      <p class="lead muted">Envie a fatura do cartão ou o extrato da conta em PDF. Antes de mostrar o relatório, conferimos os totais com o próprio documento.</p>
    </header>

    <UploadPanel />

    <section class="history" aria-labelledby="history-title">
      <div class="history-head">
        <h2 id="history-title">Seus relatórios</h2>
        {#if session.history.length}<span class="muted">{session.history.length} {session.history.length === 1 ? 'relatório' : 'relatórios'}</span>{/if}
      </div>

      {#if session.historyLoading && !session.history.length}
        <p class="muted">Carregando relatórios…</p>
      {:else if session.historyError}
        <div class="card card-pad error-row">
          <p>{session.historyError}</p>
          <button type="button" class="btn btn-sm" onclick={() => refreshHistory()}>Tentar de novo</button>
        </div>
      {:else if !session.history.length}
        <div class="card card-pad empty">
          <p>Nenhum relatório ainda. Quando você enviar um PDF, ele aparece aqui.</p>
          <a href="/exemplo">Ver um relatório de exemplo</a>
        </div>
      {:else}
        <ul>
          {#each session.history as item (item.reportId)}
            {@const seal = historySeal(item)}
            <li>
              <a class="report-row card" href={reportPath(item.reportId)}>
                <span class="badge" aria-hidden="true">{historyBadge(item)}</span>
                <span class="row-main">
                  <span class="row-title">{historyTitle(item)}</span>
                  <span class="muted num">{[historyPeriod(item), formatCount(item.countExpenses)].filter(Boolean).join(' · ')}</span>
                </span>
                <span class="seal {seal.tone}">{seal.label}</span>
                <span class="row-total num">{formatBRL(item.total)}</span>
              </a>
            </li>
          {/each}
        </ul>
      {/if}
    </section>
  </div>
{/if}

<style>
  .loading { padding: 20vh 0; text-align: center; }
  .home { max-width: 960px; margin: 1.5rem auto 0; display: flex; flex-direction: column; gap: 1.75rem; }
  h1 { margin-top: 0.4rem; font-size: clamp(1.9rem, 4vw, 2.6rem); font-weight: 800; letter-spacing: -0.035em; line-height: 1.1; }
  .lead { margin-top: 0.7rem; max-width: 40rem; font-size: 1rem; line-height: 1.6; }
  .history { display: flex; flex-direction: column; gap: 0.8rem; }
  .history-head { display: flex; justify-content: space-between; align-items: baseline; }
  .history h2 { font-size: 1.25rem; }
  ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.55rem; }
  .report-row { display: flex; flex-wrap: wrap; align-items: center; gap: 1rem; padding: 0.9rem 1.2rem; color: var(--text-main); transition: border-color var(--transition), background var(--transition); }
  .report-row:hover { color: var(--text-main); border-color: var(--line-strong); background: var(--card-raised); }
  .badge { width: 44px; height: 44px; border-radius: 12px; background: var(--surface-1); display: flex; align-items: center; justify-content: center; font-size: 0.72rem; font-weight: 800; color: var(--text-muted); flex: none; }
  .row-main { flex: 1; min-width: 12rem; display: flex; flex-direction: column; gap: 2px; font-size: 0.85rem; }
  .row-title { font-weight: 600; font-size: 0.95rem; }
  .seal { padding: 4px 10px; border-radius: 999px; font-size: 0.75rem; font-weight: 600; }
  .seal.ok { color: #6ee7b7; background: var(--primary-soft); }
  .seal.partial { color: #b8c2cf; background: rgba(255, 255, 255, 0.06); }
  .seal.warn { color: #fcd34d; background: var(--amber-soft); }
  .seal.none { color: #b8c2cf; background: rgba(255, 255, 255, 0.06); }
  .row-total { min-width: 7.5rem; text-align: right; font-size: 1.05rem; font-weight: 700; }
  .empty, .error-row { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.75rem; }
</style>
