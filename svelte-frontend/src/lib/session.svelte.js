import { onAuthStateChanged } from 'firebase/auth';
import { auth } from './firebase.js';
import { fetchReportHistory } from './api.js';

/** Who is signed in, and their report history. */
export const session = $state({
  user: null,
  authReady: false,
  history: [],
  historyLoading: false,
  historyError: ''
});

export function startSession(onSignedOut) {
  return onAuthStateChanged(auth, (user) => {
    session.user = user;
    session.authReady = true;
    if (user) {
      refreshHistory(user.uid);
    } else {
      session.history = [];
      session.historyError = '';
      onSignedOut?.();
    }
  });
}

export async function refreshHistory(expectedUid = auth.currentUser?.uid) {
  if (!expectedUid) return;
  session.historyLoading = true;
  session.historyError = '';
  try {
    const reports = await fetchReportHistory();
    if (auth.currentUser?.uid === expectedUid) session.history = reports;
  } catch (err) {
    if (auth.currentUser?.uid === expectedUid) {
      session.historyError = err.message ?? 'Não foi possível carregar o histórico.';
    }
  } finally {
    if (auth.currentUser?.uid === expectedUid) session.historyLoading = false;
  }
}
