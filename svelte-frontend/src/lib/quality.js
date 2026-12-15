// How far a report's reading can be trusted, from GET /v2/extract/summary/{id}/quality.
// Same wording as the iOS trust seal.

const BANKS = {
  NUBANK: 'Nubank', ITAU: 'Itaú', BRADESCO: 'Bradesco', BANCO_DO_BRASIL: 'Banco do Brasil',
  CAIXA: 'Caixa', SANTANDER: 'Santander', INTER: 'Inter', C6: 'C6 Bank'
};

export const bankName = (code) => BANKS[code] ?? null;

export function documentTypeName(code, { short = false } = {}) {
  if (code === 'FATURA') return short ? 'Fatura' : 'Fatura do cartão';
  if (code === 'EXTRATO') return short ? 'Extrato' : 'Extrato da conta';
  return 'Documento';
}

export function bankAbbreviation(code) {
  return { NUBANK: 'NU', ITAU: 'ITA', BRADESCO: 'BRA', BANCO_DO_BRASIL: 'BB', CAIXA: 'CEF', SANTANDER: 'SAN', INTER: 'INT', C6: 'C6' }[code] ?? 'PDF';
}

const WARNING_NOTES = {
  CREDITS_IGNORED: 'Entradas como salário e PIX recebido não contam como gasto.',
  INVESTMENT_MOVES_IGNORED: 'Aplicações e resgates de investimento ficaram de fora.',
  FUTURE_INSTALLMENTS_SKIPPED: 'Parcelas e lançamentos futuros entram só quando forem cobrados.',
  FUTURE_ENTRIES_SKIPPED: 'Parcelas e lançamentos futuros entram só quando forem cobrados.',
  FOREIGN_WITHOUT_BRL_VALUE: 'Alguma compra em moeda estrangeira veio sem o valor em reais.',
  TOTAL_NOT_FOUND: 'Não encontramos o total da fatura para conferir.',
  BALANCE_NOT_FOUND: 'Só deu para conferir parte do extrato pelo saldo.',
  BALANCE_PARTIALLY_CHECKED: 'Só deu para conferir parte do extrato pelo saldo.',
  YEAR_NOT_FOUND: 'O ano das compras foi deduzido pela data do documento.'
};

export function warningNotes(warnings) {
  return [...new Set((warnings ?? []).map(code => WARNING_NOTES[code]).filter(Boolean))];
}

export function documentTitle(doc) {
  return [bankName(doc.bank), documentTypeName(doc.documentType)].filter(Boolean).join(' · ');
}

/**
 * One state for the seal: "verified" (every document matched to the cent), "mismatch" (a total or
 * balance did not match), "partial" (checked in part) or "unknown" (older report or unknown bank).
 */
export function trustState(quality) {
  const docs = quality?.documents ?? [];
  // Older reports, and banks the reader does not know yet: shown as read, without a check.
  if (!docs.length || quality.confidence === 'UNKNOWN') return 'unknown';
  if (docs.every(doc => doc.reconciliationStatus === 'UNAVAILABLE')) return 'unknown';
  if (docs.some(doc => doc.reconciliationStatus === 'MISMATCH')) return 'mismatch';
  if (quality.confidence === 'HIGH' && docs.every(doc => doc.reconciliationStatus === 'MATCH')) return 'verified';
  return 'partial';
}

export function trustHeadline(quality) {
  const docs = quality?.documents ?? [];
  switch (trustState(quality)) {
    case 'verified':
      if (docs.every(doc => doc.documentType === 'FATURA')) return 'Bateu com a fatura ao centavo';
      if (docs.every(doc => doc.documentType === 'EXTRATO')) return 'Bateu com o saldo ao centavo';
      return 'Bateu com os documentos ao centavo';
    case 'mismatch':
      return docs.length === 1 && docs[0].documentType === 'EXTRATO'
        ? 'O saldo não bateu, vale conferir'
        : 'O total não bateu, vale conferir';
    case 'partial':
      return 'Leitura conferida em parte';
    default:
      return 'Sem conferência';
  }
}

/** "Santander" or "Nubank + Itaú"; null when no bank was recognized. */
export function banksLabel(codes) {
  const names = [...new Set((codes ?? []).map(bankName).filter(Boolean))];
  return names.length ? names.join(' + ') : null;
}

/** "Fatura Santander", "Extrato Nubank", "Fatura + Extrato Santander", or null. */
export function reportTitle({ banks, documentTypes }) {
  const bank = banksLabel(banks);
  const types = [...new Set(documentTypes ?? [])].map(type => documentTypeName(type, { short: true }));
  if (!bank && !types.length) return null;
  return [types.join(' + ') || 'Relatório', bank].filter(Boolean).join(' ');
}
