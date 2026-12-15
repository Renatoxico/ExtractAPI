import { FALLBACK_CATEGORY } from './formatters.js';

// Same colors as the iOS app (Apple system palette), so a category looks the same everywhere.
export const CATEGORY_COLORS = {
  'Restaurante / Lanches':                        '#FF9500',
  'Supermercado':                                 '#34C759',
  'Moradia / Contas':                             '#00C7BE',
  'Transporte / Auto':                            '#8E8E93',
  'E-commerce / Compras online':                  '#5856D6',
  'Saúde / Farmácia / Bem-estar':                 '#FF3B30',
  'Lazer / Entretenimento / Pets':                '#FFCC00',
  'Roupas / Acessórios':                          '#AF52DE',
  'Investimentos / Assinaturas profissionais':    '#007AFF',
  'Outros / Transferências':                      '#A2845E',
};

export const DEFAULT_COLOR = '#4B5563';

export function categoryColor(category) {
  return CATEGORY_COLORS[categoryKey(category)] ?? DEFAULT_COLOR;
}

/** Light category colors need dark text on top of them. */
export function categoryInk(category) {
  const key = categoryKey(category);
  return key === 'Lazer / Entretenimento / Pets' || key === 'Moradia / Contas' ? '#14110a' : '#ffffff';
}

/** Same rule as the API and the iOS app: trimmed, blank folded into "Outros / Transferências". */
export function categoryKey(category) {
  const trimmed = String(category ?? '').trim();
  return trimmed || FALLBACK_CATEGORY;
}

/** True for a row the classifier has not categorized yet (blank or "?"). */
export function isUncategorized(category) {
  const trimmed = String(category ?? '').trim();
  return !trimmed || trimmed === '?';
}

/** "Transporte / Auto" -> "Transporte". */
export function categoryShortName(category) {
  if (isUncategorized(category)) return 'Sem categoria';
  return String(category).split(' / ')[0].trim();
}
