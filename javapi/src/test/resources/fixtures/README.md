# Synthetic statement corpus

Every name, amount and identifier here is invented. There are no customer names, tax IDs or
card/account numbers from real people. Bank CNPJ roots and product names are public and are
used on purpose, because they are how the parser recognizes the issuer.

Each folder is one document type for one bank. Its layout follows what the bank publicly
shows of its PDFs (column order, date style, credit/debit markers, section titles, summary
labels). These are not copies of real statements:

| Fixture | What it exercises |
| --- | --- |
| nubank-fatura | "07 FEV" dates, masked card prefix, `−R$` credits, USD row converted on a later line, IOF, payment row |
| nubank-extrato | "Total de entradas / saídas" groups, header summary with opening and closing balance, RDB investment |
| itau-fatura | two transactions per line, wrapped description, international US$/R$ columns, "próximas faturas" skipped |
| itau-extrato | unsigned credits fixed by "SALDO DO DIA", future entries skipped, automatic investment income |
| bradesco-extrato | Crédito/Débito columns flattened into unsigned values, running balance, rows without a date, REM:/DES: lines |
| bb-fatura | R$ and US$ columns (R$ first), payment row, column choice settled by the bill total |
| bb-extrato | `D`/`C` markers, `+` prefix, time-stamped second lines, "S A L D O" closing balance |
| santander-fatura | "Pagamento e Demais Créditos" section, Parcelamentos, exterior US$/R$ columns |
| inter-extrato | "1 de Janeiro de 2025" day headers, `-R$` debits, running balance per row |
| caixa-extrato | document numbers, `D`/`C` on value and balance |
| c6-fatura | "02 fev" dates, USD row with "Cotação" and "Valor em R$" lines |

`expected.json` is the golden output: issuer, document type, reconciliation status,
confidence, ignored income and the ordered spending rows. Tests also render every
statement into a PDF in memory and parse the PDFBox text again.

When a beta user reports a wrong extraction, add a new fixture that reproduces the
layout with invented data rather than committing anything from the real document.
