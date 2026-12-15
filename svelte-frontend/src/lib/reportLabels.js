import { formatCreatedAt, formatMonth, formatPeriod } from './formatters.js';
import { bankAbbreviation, reportTitle } from './quality.js';

/** "Fatura Santander · nov 2026", or "Relatório de 28 ago 2026" when the bank is unknown. */
export function historyTitle(item) {
  const base = reportTitle(item);
  const month = formatMonth(item.periodEnd);
  if (base && month) return `${base} · ${month}`;
  if (base) return base;
  return `Relatório de ${formatCreatedAt(item.createdAt)}`;
}

export function historyPeriod(item) {
  return formatPeriod(item.periodStart, item.periodEnd);
}

export function historyBadge(item) {
  return (item.banks ?? []).length === 1 ? bankAbbreviation(item.banks[0]) : 'PDF';
}

/** The seal shown in the history, from the weakest document's confidence. */
export function historySeal(item) {
  switch (item.confidence) {
    case 'HIGH': return { tone: 'ok', label: 'Verificado' };
    case 'MEDIUM': return { tone: 'partial', label: 'Conferido em parte' };
    case 'LOW': return { tone: 'warn', label: 'Vale conferir' };
    default: return { tone: 'none', label: 'Sem conferência' };
  }
}
