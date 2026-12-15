import { categoryKey, isUncategorized } from './categoryColors.js';
import { merchantKey } from './merchant.js';

const fold = (text) => String(text ?? '').toLocaleLowerCase('pt-BR').normalize('NFD').replace(/\p{M}+/gu, '');

/**
 * Filters and sorts a report's rows for the expenses table.
 * query matches the name (accents ignored) or the merchant key from the highlights' links.
 */
export function filterExpenses(expenses, { query = '', category = '', onlyUncategorized = false, onlyReview = false, reviewIds = [], sort = 'date' } = {}) {
  const q = fold(query).trim();
  const review = new Set(reviewIds);
  const rows = (expenses ?? []).filter(e => {
    if (q && !fold(e.expenseName).includes(q) && fold(merchantKey(e.expenseName)) !== q) return false;
    if (category && categoryKey(e.category) !== category) return false;
    if (onlyUncategorized && !isUncategorized(e.category)) return false;
    if (onlyReview && !review.has(e.expenseId) && !isUncategorized(e.category)) return false;
    return true;
  });
  const byDate = (a, b) => String(b.date).localeCompare(String(a.date)) || Number(b.amount) - Number(a.amount);
  const byAmount = (a, b) => Number(b.amount) - Number(a.amount) || String(b.date).localeCompare(String(a.date));
  const byName = (a, b) => String(a.expenseName).localeCompare(String(b.expenseName), 'pt-BR');
  return rows.sort(sort === 'amount' ? byAmount : sort === 'name' ? byName : byDate);
}

export function sumAmounts(expenses) {
  return (expenses ?? []).reduce((sum, e) => sum + Number(e.amount), 0);
}
