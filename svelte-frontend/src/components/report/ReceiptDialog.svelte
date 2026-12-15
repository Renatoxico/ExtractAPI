<script>
  import Dialog from '../Dialog.svelte'
  import { receiptImage, receiptLines } from '../../lib/receipt.js'

  let { open = $bindable(false), insights, title } = $props()
  let busy = $state(false)
  let error = $state('')
  let lines = $derived(receiptLines(insights))

  async function file() {
    const blob = await receiptImage(insights, title)
    return new File([blob], 'somai-resumo.png', { type: 'image/png' })
  }

  async function share() {
    busy = true
    error = ''
    try {
      const image = await file()
      if (navigator.canShare?.({ files: [image] })) {
        await navigator.share({ files: [image], title: 'Resumo de gastos' })
      } else {
        download(image)
      }
    } catch (err) {
      if (err?.name !== 'AbortError') error = 'Não foi possível gerar a imagem.'
    } finally {
      busy = false
    }
  }

  async function save() {
    busy = true
    error = ''
    try {
      download(await file())
    } catch {
      error = 'Não foi possível gerar a imagem.'
    } finally {
      busy = false
    }
  }

  function download(image) {
    const url = URL.createObjectURL(image)
    const link = document.createElement('a')
    link.href = url
    link.download = image.name
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  }
</script>

<Dialog bind:open title="Compartilhar recibo">
  <p class="muted intro">Uma imagem só com as categorias e o total, sem os nomes das compras.</p>
  <div class="paper">
    <p class="paper-title">RESUMO DE GASTOS</p>
    <p class="paper-sub">{title}</p>
    {#if lines.period}<p class="paper-sub">{lines.period}</p>{/if}
    <ul>
      {#each lines.categories as row}<li><span>{row.label}</span><span class="num">{row.value}</span></li>{/each}
    </ul>
    <p class="paper-total"><span>TOTAL</span><span class="num total">{lines.total}</span></p>
    <p class="paper-foot">{lines.footer}</p>
  </div>
  {#if error}<p class="error" role="alert">{error}</p>{/if}
  {#snippet footer()}
    <button type="button" class="btn" onclick={save} disabled={busy}>Baixar imagem</button>
    <button type="button" class="btn btn-primary" onclick={share} disabled={busy}>{busy ? 'Gerando…' : 'Compartilhar'}</button>
  {/snippet}
</Dialog>

<style>
  .intro { font-size: 0.88rem; margin-bottom: 1rem; }
  .paper { max-width: 340px; margin: 0 auto; padding: 1.4rem 1.4rem 1.8rem; background: #f7f5ef; color: #16181d; border-radius: 6px 6px 0 0;
    clip-path: polygon(0 0, 100% 0, 100% calc(100% - 8px), 95% 100%, 90% calc(100% - 8px), 85% 100%, 80% calc(100% - 8px), 75% 100%, 70% calc(100% - 8px), 65% 100%, 60% calc(100% - 8px), 55% 100%, 50% calc(100% - 8px), 45% 100%, 40% calc(100% - 8px), 35% 100%, 30% calc(100% - 8px), 25% 100%, 20% calc(100% - 8px), 15% 100%, 10% calc(100% - 8px), 5% 100%, 0 calc(100% - 8px)); }
  .paper-title { text-align: center; font-weight: 800; letter-spacing: 0.04em; }
  .paper-sub { text-align: center; color: #5a6170; font-size: 0.82rem; }
  ul { list-style: none; margin: 1rem 0 0; padding: 0 0 0.6rem; border-bottom: 1px dashed #9aa0aa; }
  li { display: flex; justify-content: space-between; padding: 0.25rem 0; font-size: 0.9rem; }
  .paper-total { display: flex; justify-content: space-between; margin-top: 0.8rem; font-weight: 800; font-size: 1.05rem; }
  .total { box-shadow: 0 3px 0 #10b981, 0 7px 0 rgba(16, 185, 129, 0.6); }
  .paper-foot { margin-top: 1rem; text-align: center; color: #5a6170; font-size: 0.78rem; }
  .error { margin-top: 0.75rem; color: #ffb4ae; }
</style>
