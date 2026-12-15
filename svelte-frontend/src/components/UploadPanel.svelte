<script>
  import { onMount } from 'svelte'
  import { processFiles } from '../lib/api.js'
  import { openReport } from '../lib/reportStore.svelte.js'
  import { refreshHistory } from '../lib/session.svelte.js'
  import { navigate } from '../lib/router.svelte.js'
  import { reportPath } from '../lib/routes.js'
  import ErrorBanner from './ErrorBanner.svelte'

  const MAX_FILES = 6
  const MAX_SIZE = 1024 * 1024
  // The API reads everything in one request; these lines only tell the user what is going on.
  const STAGES = ['Lendo os lançamentos', 'Conferindo com o total do documento', 'Separando por categoria']

  let files = $state([])
  let dragging = $state(false)
  let busy = $state(false)
  let stage = $state(0)
  let error = $state(null)
  let notice = $state('')
  let input = $state()

  let oversized = $derived(files.filter(f => f.size > MAX_SIZE))
  let canSubmit = $derived(files.length > 0 && !oversized.length && !busy)

  function add(list) {
    const all = Array.from(list ?? [])
    const pdfs = all.filter(f => f.type === 'application/pdf' || f.name.toLowerCase().endsWith('.pdf'))
    notice = pdfs.length < all.length ? 'Só arquivos PDF são aceitos; os outros ficaram de fora.' : ''
    const seen = new Set()
    const merged = [...files, ...pdfs].filter(f => {
      const key = `${f.name}:${f.size}`
      if (seen.has(key)) return false
      seen.add(key)
      return true
    })
    if (merged.length > MAX_FILES) notice = `Até ${MAX_FILES} arquivos por envio.`
    files = merged.slice(0, MAX_FILES)
  }

  function remove(index) {
    files = files.filter((_, i) => i !== index)
  }

  async function submit() {
    if (!canSubmit) return
    busy = true
    error = null
    stage = 0
    const timer = setInterval(() => { stage = Math.min(stage + 1, STAGES.length - 1) }, 2600)
    try {
      const result = await processFiles(files)
      files = []
      refreshHistory()
      openReport(result.reportId, result)
      navigate(reportPath(result.reportId))
    } catch (err) {
      error = { errorCode: err.errorCode, message: err.message, details: err.details }
    } finally {
      clearInterval(timer)
      busy = false
    }
  }

  // Dropping anywhere on the page counts.
  onMount(() => {
    let depth = 0
    const hasFiles = (e) => Array.from(e.dataTransfer?.types ?? []).includes('Files')
    const enter = (e) => { if (hasFiles(e)) { depth++; dragging = true } }
    const leave = (e) => { if (hasFiles(e)) { depth = Math.max(0, depth - 1); if (!depth) dragging = false } }
    const over = (e) => { if (hasFiles(e)) e.preventDefault() }
    const drop = (e) => {
      if (!hasFiles(e)) return
      e.preventDefault()
      depth = 0
      dragging = false
      if (!busy) add(e.dataTransfer.files)
    }
    window.addEventListener('dragenter', enter)
    window.addEventListener('dragleave', leave)
    window.addEventListener('dragover', over)
    window.addEventListener('drop', drop)
    return () => {
      window.removeEventListener('dragenter', enter)
      window.removeEventListener('dragleave', leave)
      window.removeEventListener('dragover', over)
      window.removeEventListener('drop', drop)
    }
  })

  const size = (bytes) => bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`
</script>

<section class="upload" aria-label="Enviar extratos">
  {#if error}
    <ErrorBanner errorCode={error.errorCode} message={error.message} details={error.details} onDismiss={() => (error = null)} />
  {/if}

  {#if busy}
    <div class="card card-pad progress" role="status" aria-live="polite">
      <div class="spinner" aria-hidden="true"></div>
      <div>
        <p class="progress-title">{STAGES[stage]}…</p>
        <p class="muted">{files.length === 1 ? files[0].name : `${files.length} arquivos`} · costuma levar menos de um minuto</p>
      </div>
    </div>
  {:else}
    <button type="button" class="zone" class:dragging onclick={() => input.click()}>
      <span class="zone-icon" aria-hidden="true">
        <svg viewBox="0 0 24 24"><path d="M12 16V4M7 9l5-5 5 5" /><path d="M4 16v4h16v-4" /></svg>
      </span>
      <span class="zone-title">{dragging ? 'Solte para adicionar' : 'Arraste a fatura ou o extrato em PDF para qualquer lugar da página'}</span>
      <span class="muted">ou <u>escolha os arquivos</u> · até {MAX_FILES} PDFs de 1 MB</span>
    </button>
    <input bind:this={input} class="sr-only" type="file" accept=".pdf,application/pdf" multiple tabindex="-1"
      onchange={(e) => { add(e.target.files); e.target.value = '' }} />

    {#if notice}<p class="notice" role="status">{notice}</p>{/if}

    {#if files.length}
      <ul class="files">
        {#each files as file, i (file.name + file.size)}
          <li class:too-big={file.size > MAX_SIZE}>
            <span class="file-name">{file.name}</span>
            <span class="muted num">{file.size > MAX_SIZE ? 'maior que 1 MB' : size(file.size)}</span>
            <button type="button" class="btn btn-ghost btn-sm" aria-label={`Remover ${file.name}`} onclick={() => remove(i)}>Remover</button>
          </li>
        {/each}
      </ul>
      <div class="actions">
        <span class="muted">{files.length} de {MAX_FILES} arquivos</span>
        <button type="button" class="btn btn-primary" disabled={!canSubmit} onclick={submit}>Ver para onde foi →</button>
      </div>
    {/if}
  {/if}
</section>

{#if dragging && !busy}
  <div class="drop-overlay" aria-hidden="true"><p>Solte os PDFs para adicionar</p></div>
{/if}

<style>
  .upload { display: flex; flex-direction: column; gap: 0.85rem; }
  .zone {
    width: 100%; padding: 2rem 1.5rem; border-radius: 22px; border: 2px dashed var(--primary-line);
    background: rgba(16, 185, 129, 0.05); display: flex; flex-direction: column; align-items: center; gap: 0.6rem;
    text-align: center; cursor: pointer; transition: background var(--transition), border-color var(--transition);
  }
  .zone:hover, .zone.dragging { background: rgba(16, 185, 129, 0.1); border-color: var(--primary); }
  .zone-icon { width: 54px; height: 54px; border-radius: 16px; background: linear-gradient(#34d399, #059669); display: flex; align-items: center; justify-content: center; }
  .zone-icon svg { width: 26px; height: 26px; fill: none; stroke: var(--primary-ink); stroke-width: 2.2; stroke-linecap: round; stroke-linejoin: round; }
  .zone-title { font-size: 1.05rem; font-weight: 600; max-width: 30rem; }
  .zone u { color: var(--primary); text-decoration: none; font-weight: 600; }
  .notice { color: #fcd9a0; font-size: 0.85rem; }
  .files { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.4rem; }
  .files li { display: flex; align-items: center; gap: 0.75rem; padding: 0.4rem 0.4rem 0.4rem 0.9rem; border-radius: var(--radius-sm); background: var(--card); border: 1px solid var(--line); }
  .files li.too-big { border-color: rgba(255, 90, 80, 0.45); }
  .files li.too-big .muted { color: #ffb4ae; }
  .file-name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .actions { display: flex; align-items: center; justify-content: space-between; gap: 1rem; }
  .progress { display: flex; align-items: center; gap: 1rem; }
  .progress-title { font-weight: 600; }
  .spinner { width: 28px; height: 28px; border-radius: 50%; border: 3px solid var(--primary-soft); border-top-color: var(--primary); animation: spin 0.9s linear infinite; flex: none; }
  @keyframes spin { to { transform: rotate(360deg); } }
  .drop-overlay {
    position: fixed; inset: 0; z-index: 50; pointer-events: none; display: flex; align-items: center; justify-content: center;
    background: rgba(4, 20, 13, 0.6); border: 3px dashed var(--primary); backdrop-filter: blur(2px);
  }
  .drop-overlay p { font-size: 1.4rem; font-weight: 700; }
</style>
