import { categoryShortName } from './categoryColors.js';
import { formatBRL, formatPeriod, plural } from './formatters.js';

/** The receipt's lines, shared by the on-screen preview and the image. */
export function receiptLines(insights) {
  const categories = (insights?.categories ?? []).map(c => ({ label: categoryShortName(c.category), value: formatBRL(c.total) }));
  return {
    period: insights?.period ? formatPeriod(insights.period.start, insights.period.end) : '',
    categories,
    total: formatBRL(insights?.total ?? 0),
    footer: `${plural(insights?.count ?? 0, 'despesa', 'despesas')} · ${plural(categories.length, 'categoria', 'categorias')}`
  };
}

/**
 * Draws the receipt as a PNG: paper with a torn bottom edge, one line per category, a dashed
 * rule and the total with the green double underline. Same look as the iOS share image.
 */
export async function receiptImage(insights, title, scale = 2) {
  const lines = receiptLines(insights);
  const width = 420;
  const rowH = 30;
  const height = 230 + lines.categories.length * rowH + 120;
  const canvas = document.createElement('canvas');
  canvas.width = width * scale;
  canvas.height = height * scale;
  const ctx = canvas.getContext('2d');
  ctx.scale(scale, scale);
  await document.fonts?.ready;
  const font = (weight, size) => `${weight} ${size}px Inter, -apple-system, 'Segoe UI', sans-serif`;

  ctx.fillStyle = '#0b0d11';
  ctx.fillRect(0, 0, width, height);
  const x0 = 24, x1 = width - 24, paperBottom = height - 30;
  ctx.fillStyle = '#f7f5ef';
  ctx.beginPath();
  ctx.moveTo(x0, 24);
  ctx.lineTo(x1, 24);
  ctx.lineTo(x1, paperBottom);
  for (let x = x1, up = true; x > x0; x -= 9, up = !up) ctx.lineTo(Math.max(x - 9, x0), up ? paperBottom + 8 : paperBottom);
  ctx.closePath();
  ctx.fill();

  ctx.fillStyle = '#16181d';
  ctx.textAlign = 'center';
  ctx.font = font(800, 14);
  ctx.fillText('RESUMO DE GASTOS', width / 2, 66);
  ctx.font = font(500, 13);
  ctx.fillStyle = '#5a6170';
  if (title) ctx.fillText(title, width / 2, 88);
  if (lines.period) ctx.fillText(lines.period, width / 2, 106);

  let y = 150;
  ctx.font = font(500, 15);
  for (const row of lines.categories) {
    ctx.textAlign = 'left';
    ctx.fillStyle = '#16181d';
    ctx.fillText(row.label, x0 + 24, y);
    ctx.textAlign = 'right';
    ctx.fillText(row.value, x1 - 24, y);
    y += rowH;
  }
  ctx.strokeStyle = '#9aa0aa';
  ctx.setLineDash([5, 5]);
  ctx.beginPath();
  ctx.moveTo(x0 + 24, y - 8);
  ctx.lineTo(x1 - 24, y - 8);
  ctx.stroke();
  ctx.setLineDash([]);

  y += 30;
  ctx.font = font(800, 18);
  ctx.fillStyle = '#16181d';
  ctx.textAlign = 'left';
  ctx.fillText('TOTAL', x0 + 24, y);
  ctx.textAlign = 'right';
  ctx.fillText(lines.total, x1 - 24, y);
  const w = ctx.measureText(lines.total).width;
  ctx.fillStyle = '#10b981';
  ctx.fillRect(x1 - 24 - w, y + 8, w, 3);
  ctx.globalAlpha = 0.6;
  ctx.fillRect(x1 - 24 - w, y + 14, w, 3);
  ctx.globalAlpha = 1;

  ctx.textAlign = 'center';
  ctx.font = font(500, 12);
  ctx.fillStyle = '#5a6170';
  ctx.fillText(lines.footer, width / 2, y + 48);
  ctx.fillText('Obrigado por cuidar do seu dinheiro. · Somaí', width / 2, y + 68);

  return new Promise(resolve => canvas.toBlob(resolve, 'image/png'));
}
