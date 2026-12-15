// Statement spellings of the same merchant, grouped the same way as the API's insights and the
// iOS app: "UBER UBER TRIP 123" and "UBER TRIP" both key as "UBER TRIP".

const CONNECTORS = new Set(['DE', 'DO', 'DA', 'DOS', 'DAS', 'E']);

/**
 * Letters only (accents removed), repeated words collapsed, cut after two meaningful words
 * (connectors are kept but not counted: "PAO DE ACUCAR"). A name with no letters keys as itself.
 */
export function merchantKey(name) {
  const source = String(name ?? '');
  const folded = source.toLocaleUpperCase('pt-BR').normalize('NFD').replace(/\p{M}+/gu, '');
  const words = [];
  let meaningful = 0;
  for (const word of folded.split(/[^\p{L}]+/u)) {
    if ([...word].length <= 1) continue;
    if (words.length && words[words.length - 1] === word) continue;
    words.push(word);
    if (!CONNECTORS.has(word)) meaningful++;
    if (meaningful === 2) break;
  }
  while (words.length && CONNECTORS.has(words[words.length - 1])) words.pop();
  return words.length ? words.join(' ') : source;
}

/**
 * Groups expenses by merchant. Each group takes the spelling with the most rows as its name
 * and the category of that spelling; groups come biggest total first.
 */
export function groupByMerchant(expenses) {
  const buckets = new Map();
  for (const expense of expenses ?? []) {
    const key = merchantKey(expense.expenseName);
    if (!buckets.has(key)) buckets.set(key, []);
    buckets.get(key).push(expense);
  }
  const groups = [];
  for (const [key, rows] of buckets) {
    const spellings = new Map();
    for (const row of rows) spellings.set(row.expenseName, (spellings.get(row.expenseName) ?? 0) + 1);
    let lead = rows[0].expenseName;
    for (const [name, count] of spellings) if (count > spellings.get(lead)) lead = name;
    const leadRow = rows.find(row => row.expenseName === lead);
    groups.push({
      key,
      name: lead,
      names: [...spellings.keys()],
      category: leadRow.category,
      total: rows.reduce((sum, row) => sum + Number(row.amount), 0),
      count: rows.length,
      expenses: rows
    });
  }
  return groups.sort((a, b) => b.total - a.total || b.count - a.count || a.key.localeCompare(b.key));
}
