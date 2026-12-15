import test from 'node:test';
import assert from 'node:assert/strict';

import { merchantKey, groupByMerchant } from './merchant.js';
import { squarify, treemapWeights, MINIMUM_SHARE } from './treemap.js';
import { matchRoute, reportPath, isServerPath } from './routes.js';
import { trustState, trustHeadline, reportTitle, warningNotes } from './quality.js';
import { attention, attentionSummary } from './review.js';
import { filterExpenses, sumAmounts } from './expenseFilters.js';
import { categoryKey, categoryShortName, isUncategorized, categoryColor } from './categoryColors.js';
import { formatBRL, formatPeriod, formatShortDate, formatMonth, formatCompactBRL } from './formatters.js';
import { historyTitle, historySeal } from './reportLabels.js';
import { SAMPLE_INSIGHTS, SAMPLE_REPORT } from './sampleReport.js';

test('merchantKey follows the same rule as the API and the iOS app', () => {
  assert.equal(merchantKey('UBER UBER TRIP 123'), 'UBER TRIP');
  assert.equal(merchantKey('UBER TRIP'), 'UBER TRIP');
  assert.equal(merchantKey('Pão de Açúcar 1234'), 'PAO DE ACUCAR');
  assert.equal(merchantKey('IFOOD *RESTAURANTE SABOR'), 'IFOOD RESTAURANTE');
  assert.equal(merchantKey('Posto de'), 'POSTO');
  assert.equal(merchantKey('12345'), '12345');
});

test('groupByMerchant merges spellings and names the group after the most frequent one', () => {
  const groups = groupByMerchant([
    { expenseId: 1, expenseName: 'UBER TRIP', amount: 10, category: 'Transporte / Auto' },
    { expenseId: 2, expenseName: 'UBER UBER TRIP', amount: 20, category: 'Transporte / Auto' },
    { expenseId: 3, expenseName: 'UBER UBER TRIP', amount: 5, category: null },
    { expenseId: 4, expenseName: 'NETFLIX.COM', amount: 50, category: 'Lazer / Entretenimento / Pets' }
  ]);
  assert.equal(groups[0].key, 'NETFLIX COM');
  const uber = groups.find(g => g.key === 'UBER TRIP');
  assert.equal(uber.name, 'UBER UBER TRIP');
  assert.equal(uber.count, 3);
  assert.equal(uber.total, 35);
  assert.deepEqual(uber.names.sort(), ['UBER TRIP', 'UBER UBER TRIP']);
});

test('squarify fills the box with areas proportional to the weights', () => {
  const weights = [6, 6, 4, 3, 2, 2, 1];
  const rects = squarify(weights, 600, 400);
  const total = weights.reduce((a, b) => a + b, 0);
  rects.forEach((r, i) => {
    assert.ok(Math.abs(r.w * r.h - (weights[i] / total) * 600 * 400) < 1e-6);
    assert.ok(r.x >= -1e-9 && r.y >= -1e-9 && r.x + r.w <= 600 + 1e-6 && r.y + r.h <= 400 + 1e-6);
  });
  assert.deepEqual(squarify([1, 2], 0, 100), [{ x: 0, y: 0, w: 0, h: 0 }, { x: 0, y: 0, w: 0, h: 0 }]);
});

test('tiny categories get a minimum area in the treemap', () => {
  const weights = treemapWeights([{ total: 990 }, { total: 10 }], 1000);
  assert.equal(weights[0], 0.99);
  assert.equal(weights[1], MINIMUM_SHARE);
});

test('routes map addresses to screens and back', () => {
  assert.deepEqual(matchRoute('/'), { name: 'home' });
  assert.deepEqual(matchRoute('/conta/'), { name: 'account' });
  assert.deepEqual(matchRoute('/r/ab-c_1'), { name: 'report', sample: false, reportId: 'ab-c_1', tab: 'resumo' });
  assert.deepEqual(matchRoute('/r/abc/despesas'), { name: 'report', sample: false, reportId: 'abc', tab: 'despesas' });
  assert.deepEqual(matchRoute('/exemplo/conferir'), { name: 'report', sample: true, reportId: 'exemplo', tab: 'conferir' });
  assert.equal(matchRoute('/r/abc/outra').name, 'notFound');
  assert.equal(matchRoute('/r/a.b').name, 'notFound');
  assert.equal(reportPath('abc'), '/r/abc');
  assert.equal(reportPath('abc', 'conferir'), '/r/abc/conferir');
  assert.equal(reportPath('x', 'despesas', { sample: true }), '/exemplo/despesas');
  assert.ok(isServerPath('/terms'));
  assert.ok(!isServerPath('/termsx'));
  assert.ok(!isServerPath('/r/abc'));
});

test('trust seal states and headlines match the iOS wording', () => {
  const doc = (documentType, reconciliationStatus) => ({ bank: 'SANTANDER', documentType, reconciliationStatus, warnings: [] });
  const verified = { confidence: 'HIGH', documents: [doc('FATURA', 'MATCH')] };
  assert.equal(trustState(verified), 'verified');
  assert.equal(trustHeadline(verified), 'Bateu com a fatura ao centavo');
  assert.equal(trustHeadline({ confidence: 'HIGH', documents: [doc('EXTRATO', 'MATCH')] }), 'Bateu com o saldo ao centavo');
  assert.equal(trustHeadline({ confidence: 'LOW', documents: [doc('EXTRATO', 'MISMATCH')] }), 'O saldo não bateu, vale conferir');
  assert.equal(trustHeadline({ confidence: 'LOW', documents: [doc('FATURA', 'MISMATCH')] }), 'O total não bateu, vale conferir');
  assert.equal(trustState({ confidence: 'MEDIUM', documents: [doc('FATURA', 'MATCH'), doc('EXTRATO', 'UNAVAILABLE')] }), 'partial');
  // Unknown banks and older reports are shown as read, not rejected.
  assert.equal(trustState({ confidence: 'LOW', documents: [{ bank: 'UNKNOWN', documentType: 'UNKNOWN', reconciliationStatus: 'UNAVAILABLE' }] }), 'unknown');
  assert.equal(trustHeadline({ confidence: 'UNKNOWN', documents: [] }), 'Sem conferência');
  assert.deepEqual(warningNotes(['FUTURE_INSTALLMENTS_SKIPPED', 'FUTURE_ENTRIES_SKIPPED', 'NOPE']).length, 1);
});

test('report titles come from the banks and document types', () => {
  assert.equal(reportTitle({ banks: ['SANTANDER'], documentTypes: ['FATURA'] }), 'Fatura Santander');
  assert.equal(reportTitle({ banks: ['NUBANK', 'ITAU'], documentTypes: ['EXTRATO'] }), 'Extrato Nubank + Itaú');
  assert.equal(reportTitle({ banks: ['UNKNOWN'], documentTypes: [] }), null);
  assert.equal(historyTitle({ banks: ['SANTANDER'], documentTypes: ['FATURA'], periodEnd: '2026-11-02' }), 'Fatura Santander · nov 2026');
  assert.match(historyTitle({ banks: [], documentTypes: [], createdAt: '2026-08-28T12:00:00Z' }), /^Relatório de 28 ago 2026$/);
  assert.equal(historySeal({ confidence: 'HIGH' }).label, 'Verificado');
  assert.equal(historySeal({}).label, 'Sem conferência');
});

test('attention counts uncategorized rows once per name, and rows to review', () => {
  const report = {
    reportId: 'r',
    expenses: [
      { expenseId: 1, expenseName: 'PIX', amount: 10, category: null },
      { expenseId: 2, expenseName: 'PIX', amount: 5, category: ' ' },
      { expenseId: 3, expenseName: 'X', amount: 7, category: '?' },
      { expenseId: 4, expenseName: 'LOJA', amount: 99, category: 'Supermercado' },
      { expenseId: 5, expenseName: 'BAR', amount: 1, category: 'Supermercado' }
    ]
  };
  const result = attention(report, { reportId: 'r', reviewExpenseIds: [4, 1] });
  assert.equal(result.uncategorized, 3);
  assert.equal(result.toReview, 1);
  assert.equal(result.total, 4);
  assert.deepEqual(result.uncategorizedNames.map(n => n.name), ['PIX', 'X']);
  assert.equal(attentionSummary(result), '3 despesas sem categoria · 1 valor para conferir');
  // Quality of another report is ignored.
  assert.equal(attention(report, { reportId: 'other', reviewExpenseIds: [4] }).toReview, 0);
});

test('expense filters search names and merchant keys, ignore accents and sort', () => {
  const rows = [
    { expenseId: 1, expenseName: 'Pão de Açúcar 12', amount: 30, date: '2026-10-02', category: 'Supermercado' },
    { expenseId: 2, expenseName: 'UBER UBER TRIP', amount: 12, date: '2026-10-05', category: 'Transporte / Auto' },
    { expenseId: 3, expenseName: 'PIX', amount: 50, date: '2026-10-01', category: null }
  ];
  assert.deepEqual(filterExpenses(rows, { query: 'acucar' }).map(e => e.expenseId), [1]);
  assert.deepEqual(filterExpenses(rows, { query: 'UBER TRIP' }).map(e => e.expenseId), [2]);
  assert.deepEqual(filterExpenses(rows, { category: 'Outros / Transferências' }).map(e => e.expenseId), [3]);
  assert.deepEqual(filterExpenses(rows, { onlyReview: true, reviewIds: [1] }).map(e => e.expenseId), [1, 3]);
  assert.deepEqual(filterExpenses(rows).map(e => e.expenseId), [2, 1, 3]);
  assert.deepEqual(filterExpenses(rows, { sort: 'amount' }).map(e => e.expenseId), [3, 1, 2]);
  assert.equal(sumAmounts(rows), 92);
});

test('category helpers fold blanks like the API', () => {
  assert.equal(categoryKey('  '), 'Outros / Transferências');
  assert.equal(categoryShortName('Transporte / Auto'), 'Transporte');
  assert.equal(categoryShortName(null), 'Sem categoria');
  assert.ok(isUncategorized('?'));
  assert.equal(categoryColor('Moradia / Contas'), '#00C7BE');
});

test('money and dates read the Brazilian way', () => {
  assert.equal(formatBRL(1154.8), 'R$ 1.154,80');
  assert.equal(formatCompactBRL(1250), 'R$ 1,3 mil');
  assert.equal(formatCompactBRL(850.4), 'R$ 850');
  assert.equal(formatShortDate('2026-10-03'), '03 out');
  assert.equal(formatPeriod('2026-10-03', '2026-11-02'), '03 out – 02 nov 2026');
  assert.equal(formatPeriod('2026-09-01', '2026-09-30'), '01 – 30 set 2026');
  assert.equal(formatPeriod('2025-12-20', '2026-01-10'), '20 dez 2025 – 10 jan 2026');
  assert.equal(formatMonth('2026-11-02'), 'nov 2026');
});

test('the sample report and its insights agree', () => {
  const total = SAMPLE_REPORT.expenses.reduce((s, e) => s + e.amount, 0);
  assert.equal(Math.round(total * 100), Math.round(SAMPLE_INSIGHTS.total * 100));
  assert.equal(SAMPLE_REPORT.expenses.length, SAMPLE_INSIGHTS.count);
  const ids = new Set(SAMPLE_REPORT.expenses.map(e => e.expenseId));
  for (const r of SAMPLE_INSIGHTS.regulars) for (const id of r.expenseIds) assert.ok(ids.has(id));
});
