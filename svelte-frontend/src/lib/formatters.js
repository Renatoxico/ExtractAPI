export const FALLBACK_CATEGORY = 'Outros / Transferências';

const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
export const formatBRL = (value) => brl.format(Number(value) || 0).replace(/ /g, ' ');

/** Axis labels: "R$ 850", "R$ 1,2 mil". */
export function formatCompactBRL(value) {
  const n = Number(value) || 0;
  if (n >= 1000) {
    return `R$ ${(n / 1000).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} mil`;
  }
  return `R$ ${Math.round(n).toLocaleString('pt-BR')}`;
}

export const formatPercent = (share) =>
  `${Math.round((Number(share) || 0) * 100).toLocaleString('pt-BR')}%`;

function parseIso(isoDate) {
  if (!isoDate) return null;
  const [year, month, day] = String(isoDate).split('-').map(Number);
  if (!year || !month || !day) return null;
  return new Date(Date.UTC(year, month - 1, day));
}

export const formatDate = (isoDate) => {
  const date = parseIso(isoDate);
  if (!date) return isoDate ? String(isoDate) : '—';
  return new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC' }).format(date);
};

/** "03 out" */
export function formatShortDate(isoDate) {
  const date = parseIso(isoDate);
  if (!date) return '—';
  return new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', timeZone: 'UTC' })
    .format(date).replace('.', '').replace(' de ', ' ');
}

/** "03 out – 02 nov 2026", or "01 – 30 set 2026" within one month. */
export function formatPeriod(start, end) {
  const a = parseIso(start);
  const b = parseIso(end);
  if (!a || !b) return '';
  const year = b.getUTCFullYear();
  if (a.getTime() === b.getTime()) return `${formatShortDate(start)} ${year}`;
  if (a.getUTCFullYear() !== year) return `${formatShortDate(start)} ${a.getUTCFullYear()} – ${formatShortDate(end)} ${year}`;
  if (a.getUTCMonth() === b.getUTCMonth()) {
    return `${String(a.getUTCDate()).padStart(2, '0')} – ${formatShortDate(end)} ${year}`;
  }
  return `${formatShortDate(start)} – ${formatShortDate(end)} ${year}`;
}

/** "nov 2026", the month a report mostly belongs to (by its last day). */
export function formatMonth(isoDate) {
  const date = parseIso(isoDate);
  if (!date) return '';
  return new Intl.DateTimeFormat('pt-BR', { month: 'short', year: 'numeric', timeZone: 'UTC' })
    .format(date).replace('.', '').replace(' de ', ' ');
}

export const formatCreatedAt = (instant) => {
  if (!instant) return '—';
  const date = new Date(instant);
  if (Number.isNaN(date.getTime())) return instant;
  return new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', year: 'numeric' })
    .format(date).replace('.', '').replace(/ de /g, ' ');
};

export const formatCategory = (category) => category || FALLBACK_CATEGORY;

export const plural = (n, one, many) => `${Number(n).toLocaleString('pt-BR')} ${n === 1 ? one : many}`;

export const formatCount = (n) => plural(n, 'despesa', 'despesas');
