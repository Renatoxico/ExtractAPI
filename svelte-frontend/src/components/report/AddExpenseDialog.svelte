<script>
  import Dialog from '../Dialog.svelte'
  import CategoryPicker from '../CategoryPicker.svelte'
  import { EXPENSE_NAME_MAX, manualExpenseError, parseExpenseAmount } from '../../lib/expenseEditing.js'

  let { open = $bindable(false), defaultDate = '', onSave } = $props()

  let name = $state('')
  let amount = $state('')
  let date = $state('')
  let category = $state('')
  let saving = $state(false)
  let error = $state('')

  $effect(() => {
    if (open) { name = ''; amount = ''; date = defaultDate || new Date().toISOString().slice(0, 10); category = ''; error = '' }
  })

  async function save(event) {
    event?.preventDefault()
    error = manualExpenseError({ name, amount, date }) || (category ? '' : 'Escolha uma categoria.')
    if (error || saving) return
    saving = true
    try {
      await onSave({ name: name.trim(), amount: parseExpenseAmount(amount), date, category })
      open = false
    } catch (err) {
      error = err.message ?? 'Não foi possível adicionar a despesa.'
    } finally {
      saving = false
    }
  }
</script>

<Dialog bind:open title="Adicionar despesa" wide>
  <form id="add-expense" class="form" onsubmit={save}>
    <label class="field wide">
      <span>Descrição</span>
      <input class="input" bind:value={name} maxlength={EXPENSE_NAME_MAX} required placeholder="Ex.: Feira de domingo" />
    </label>
    <label class="field">
      <span>Valor (R$)</span>
      <input class="input num" bind:value={amount} inputmode="decimal" required placeholder="0,00" />
    </label>
    <label class="field">
      <span>Data</span>
      <input class="input" type="date" bind:value={date} required />
    </label>
    <div class="wide"><CategoryPicker bind:value={category} disabled={saving} /></div>
    {#if error}<p class="error wide" role="alert">{error}</p>{/if}
  </form>
  {#snippet footer()}
    <button type="button" class="btn btn-ghost" onclick={() => (open = false)} disabled={saving}>Cancelar</button>
    <button type="submit" form="add-expense" class="btn btn-primary" disabled={saving}>{saving ? 'Salvando…' : 'Adicionar'}</button>
  {/snippet}
</Dialog>

<style>
  .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0.9rem; }
  .wide { grid-column: 1 / -1; }
  .field { display: flex; flex-direction: column; gap: 0.35rem; font-size: 0.85rem; font-weight: 600; }
  .error { color: #ffb4ae; font-size: 0.85rem; }
  @media (max-width: 520px) { .form { grid-template-columns: 1fr; } }
</style>
