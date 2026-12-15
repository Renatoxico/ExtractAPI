<script>
  import Dialog from '../Dialog.svelte'
  import CategoryPicker from '../CategoryPicker.svelte'
  import { plural } from '../../lib/formatters.js'

  /** names: the merchant names to move; rowCount: how many rows carry those names. */
  let { open = $bindable(false), names = [], rowCount = 0, initial = '', onSave } = $props()

  let value = $state('')
  let saving = $state(false)
  let error = $state('')

  $effect(() => { if (open) { value = initial; error = '' } })

  async function save() {
    if (!value || saving) return
    saving = true
    error = ''
    try {
      await onSave(value)
      open = false
    } catch (err) {
      error = err.message ?? 'Não foi possível mudar a categoria.'
    } finally {
      saving = false
    }
  }
</script>

<Dialog bind:open title="Mudar categoria">
  <p class="what">
    {#if names.length === 1}
      <strong>{names[0]}</strong>
    {:else}
      <strong>{plural(names.length, 'estabelecimento', 'estabelecimentos')}</strong>
    {/if}
    <span class="muted">· vale para {plural(rowCount, 'despesa', 'despesas')} com {names.length === 1 ? 'esse nome' : 'esses nomes'} neste relatório</span>
  </p>
  <CategoryPicker bind:value disabled={saving} legend="Nova categoria" />
  {#if error}<p class="error" role="alert">{error}</p>{/if}
  {#snippet footer()}
    <button type="button" class="btn btn-ghost" onclick={() => (open = false)} disabled={saving}>Cancelar</button>
    <button type="button" class="btn btn-primary" onclick={save} disabled={!value || saving}>{saving ? 'Salvando…' : 'Salvar'}</button>
  {/snippet}
</Dialog>

<style>
  .what { margin-bottom: 1rem; font-size: 0.92rem; }
  .error { margin-top: 0.75rem; color: #ffb4ae; font-size: 0.85rem; }
</style>
