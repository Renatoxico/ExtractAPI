<script>
  import { EXPENSE_CATEGORIES } from '../lib/expenseEditing.js';
  import { categoryColor, categoryInk } from '../lib/categoryColors.js';
  import { categoryIcon } from '../lib/categoryIcons.js';

  let { value = $bindable(''), disabled = false, legend = 'Categoria' } = $props();
</script>

<fieldset {disabled}>
  <legend>{legend}</legend>
  <div class="categories">
    {#each EXPENSE_CATEGORIES as category}
      <label class:selected={value === category} style={`--category-color: ${categoryColor(category)}; --ink: ${categoryInk(category)}`}>
        <input type="radio" name="expense-category" bind:group={value} value={category} required />
        <span class="icon" aria-hidden="true">{@html categoryIcon(category)}</span>
        <span>{category}</span>
      </label>
    {/each}
  </div>
</fieldset>

<style>
  fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
  legend { margin-bottom: 0.6rem; font-size: 0.85rem; font-weight: 600; }
  .categories { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0.4rem; }
  label { display: flex; align-items: center; gap: 0.55rem; min-height: 48px; padding: 0.55rem 0.7rem; border: 1px solid var(--line-strong); border-radius: var(--radius-sm); font-size: 0.8rem; line-height: 1.3; cursor: pointer; }
  label:hover { background: var(--surface-1); }
  label.selected { background: var(--surface-2); border-color: var(--category-color); }
  label:focus-within { outline: 2px solid var(--primary); outline-offset: 2px; }
  input { position: absolute; opacity: 0; pointer-events: none; }
  .icon { display: flex; flex-shrink: 0; width: 28px; height: 28px; border-radius: 8px; align-items: center; justify-content: center; color: var(--ink); background: var(--category-color); }
  fieldset:disabled { opacity: 0.5; }
  @media (max-width: 480px) { .categories { grid-template-columns: 1fr; } }
</style>
