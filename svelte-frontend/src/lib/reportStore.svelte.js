import {
  acknowledgeReview, addManualExpense, changeExpenseCategories, changeExpenseCategory, deleteExpense,
  fetchInsights, fetchQuality, fetchSummary, undoReviewAck
} from './api.js';
import { refreshHistory } from './session.svelte.js';
import { SAMPLE_INSIGHTS, SAMPLE_QUALITY, SAMPLE_REPORT } from './sampleReport.js';

/**
 * The report on screen: its rows, how it was checked (quality) and its highlights (insights).
 * Every edit returns the updated report from the API; highlights and quality are then reloaded,
 * because a new category or a deleted row changes them too.
 */
export const current = $state({
  reportId: '',
  sample: false,
  report: null,
  quality: null,
  insights: null,
  loading: false,
  error: null,
  /** Set while an edit is in flight, so buttons can wait. */
  saving: false
});

let generation = 0;

export function clearReport() {
  generation++;
  Object.assign(current, { reportId: '', sample: false, report: null, quality: null, insights: null, loading: false, error: null, saving: false });
}

export function showSample() {
  generation++;
  Object.assign(current, {
    reportId: SAMPLE_REPORT.reportId, sample: true, report: SAMPLE_REPORT, quality: SAMPLE_QUALITY,
    insights: SAMPLE_INSIGHTS, loading: false, error: null, saving: false
  });
}

/** Opens a report; `preloaded` is the response of an upload, which already holds the rows. */
export async function openReport(reportId, preloaded = null) {
  if (current.reportId === reportId && !current.sample && (current.report || current.loading)) return;
  const mine = ++generation;
  Object.assign(current, { reportId, sample: false, report: preloaded, quality: null, insights: null, loading: !preloaded, error: null });
  const [report, quality, insights] = await Promise.allSettled([
    preloaded ? Promise.resolve(preloaded) : fetchSummary(reportId),
    fetchQuality(reportId),
    fetchInsights(reportId)
  ]);
  if (mine !== generation) return;
  current.loading = false;
  if (report.status === 'rejected') {
    current.error = toUiError(report.reason);
    return;
  }
  current.report = report.value;
  // A report still opens when its quality or highlights fail; those parts just stay hidden.
  current.quality = quality.status === 'fulfilled' ? quality.value : null;
  current.insights = insights.status === 'fulfilled' ? insights.value : null;
}

async function refreshDerived(reportId, mine) {
  const [quality, insights] = await Promise.allSettled([fetchQuality(reportId), fetchInsights(reportId)]);
  if (mine !== generation) return;
  if (quality.status === 'fulfilled') current.quality = quality.value;
  if (insights.status === 'fulfilled') current.insights = insights.value;
}

async function edit(run) {
  if (current.sample || !current.report || current.saving) return false;
  const reportId = current.reportId;
  const mine = generation;
  current.saving = true;
  try {
    const updated = await run(reportId);
    if (mine !== generation) return false;
    current.report = updated;
    refreshHistory();
    await refreshDerived(reportId, mine);
    return true;
  } finally {
    if (mine === generation) current.saving = false;
  }
}

export const recategorize = (expenseName, category) =>
  edit(id => changeExpenseCategory(id, expenseName, category));

export const recategorizeMany = (expenseNames, category) =>
  edit(id => expenseNames.length === 1
    ? changeExpenseCategory(id, expenseNames[0], category)
    : changeExpenseCategories(id, expenseNames, category));

export const removeExpense = (expenseId) => edit(id => deleteExpense(id, expenseId));

export const addExpense = (expense) => edit(id => addManualExpense(id, expense));

/** "Está certo" (or its undo). Only the quality changes, so the rows are not reloaded. */
export async function setReviewed(expenseId, reviewed) {
  if (current.sample || !current.report) return false;
  const reportId = current.reportId;
  const mine = generation;
  const quality = await (reviewed ? acknowledgeReview(reportId, expenseId) : undoReviewAck(reportId, expenseId));
  if (mine === generation) current.quality = quality;
  return true;
}

function toUiError(err) {
  return { errorCode: err?.errorCode ?? 'UNKNOWN', message: err?.message ?? 'Erro desconhecido', details: err?.details ?? null };
}
