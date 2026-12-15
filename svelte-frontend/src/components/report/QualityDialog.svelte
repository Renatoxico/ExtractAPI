<script>
  import Dialog from '../Dialog.svelte'
  import { documentTitle, trustHeadline, trustState, warningNotes } from '../../lib/quality.js'
  import { formatBRL } from '../../lib/formatters.js'

  let { open = $bindable(false), quality } = $props()

  const STATUS = {
    MATCH: 'Bateu ao centavo',
    MISMATCH: 'Não bateu',
    UNAVAILABLE: 'Sem total para conferir'
  }
  let state = $derived(trustState(quality))
</script>

<Dialog bind:open title="Como conferimos">
  <p class="lead">{trustHeadline(quality)}.</p>
  {#if state === 'unknown'}
    <p class="muted">Este relatório foi lido antes da conferência automática, ou o banco ainda não é reconhecido pelo leitor. Os valores aparecem como vieram do PDF; vale dar uma olhada nas despesas.</p>
  {:else}
    <p class="muted">Somamos as despesas que lemos de cada documento e comparamos com o total que o próprio banco imprime (fatura) ou com o saldo (extrato).</p>
    <ul class="docs">
      {#each quality.documents as doc}
        <li class="doc">
          <div class="doc-head">
            <strong>{documentTitle(doc)}</strong>
            <span class="status" class:ok={doc.reconciliationStatus === 'MATCH'} class:bad={doc.reconciliationStatus === 'MISMATCH'}>{STATUS[doc.reconciliationStatus] ?? doc.reconciliationStatus}</span>
          </div>
          <dl>
            {#if doc.statedTotal != null}<div><dt>Total do documento</dt><dd class="num">{formatBRL(doc.statedTotal)}</dd></div>{/if}
            <div><dt>Total que lemos</dt><dd class="num">{formatBRL(doc.extractedTotal)}</dd></div>
            <div><dt>Lançamentos</dt><dd class="num">{doc.transactionCount}</dd></div>
            {#if doc.reviewCount}<div><dt>Para conferir</dt><dd class="num">{doc.reviewCount}</dd></div>{/if}
          </dl>
          {#each warningNotes(doc.warnings) as note}
            <p class="note">{note}</p>
          {/each}
        </li>
      {/each}
    </ul>
  {/if}
</Dialog>

<style>
  .lead { font-size: 1.05rem; font-weight: 600; margin-bottom: 0.5rem; }
  .docs { list-style: none; margin: 1rem 0 0; padding: 0; display: flex; flex-direction: column; gap: 0.75rem; }
  .doc { padding: 0.9rem 1rem; border-radius: var(--radius-md); background: var(--card); border: 1px solid var(--line); display: flex; flex-direction: column; gap: 0.6rem; }
  .doc-head { display: flex; justify-content: space-between; gap: 0.75rem; align-items: center; }
  .status { font-size: 0.78rem; font-weight: 600; padding: 3px 9px; border-radius: 999px; background: rgba(255, 255, 255, 0.06); color: #c6cfda; white-space: nowrap; }
  .status.ok { background: var(--primary-soft); color: #6ee7b7; }
  .status.bad { background: var(--amber-soft); color: #fcd34d; }
  dl { margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: 0.5rem; }
  dt { font-size: 0.72rem; color: var(--text-muted); }
  dd { margin: 0; font-weight: 600; }
  .note { font-size: 0.82rem; color: var(--text-muted); padding-left: 0.9rem; position: relative; }
  .note::before { content: ''; position: absolute; left: 0; top: 0.55em; width: 5px; height: 5px; border-radius: 50%; background: var(--text-muted); }
</style>
