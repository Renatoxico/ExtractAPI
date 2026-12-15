import { isUncategorized } from './categoryColors.js';

/**
 * What still needs the user in a report: rows without a category, and rows the parser could not
 * verify (the quality endpoint already leaves out the ones confirmed with "Está certo").
 */
export function attention(report, quality) {
  const expenses = report?.expenses ?? [];
  const reviewIds = new Set((quality?.reportId === report?.reportId ? quality?.reviewExpenseIds : null) ?? []);
  const uncategorized = expenses.filter(e => isUncategorized(e.category));
  const toReview = expenses.filter(e => reviewIds.has(e.expenseId) && !isUncategorized(e.category));
  // One line per merchant name: a new category applies to every row with that name.
  const names = new Map();
  for (const expense of uncategorized) {
    const entry = names.get(expense.expenseName) ?? { name: expense.expenseName, expenses: [], total: 0 };
    entry.expenses.push(expense);
    entry.total += Number(expense.amount);
    names.set(expense.expenseName, entry);
  }
  return {
    uncategorized: uncategorized.length,
    toReview: toReview.length,
    total: uncategorized.length + toReview.length,
    uncategorizedNames: [...names.values()].sort((a, b) => b.total - a.total),
    reviewExpenses: toReview
  };
}

export function attentionSummary({ uncategorized, toReview }) {
  const parts = [];
  if (uncategorized) parts.push(`${uncategorized} ${uncategorized === 1 ? 'despesa sem categoria' : 'despesas sem categoria'}`);
  if (toReview) parts.push(`${toReview} ${toReview === 1 ? 'valor para conferir' : 'valores para conferir'}`);
  return parts.join(' · ');
}
