// Squarified treemap layout (Bruls, Huizing and van Wijk), the same layout as the iOS category
// page: one rectangle per weight, in the given order, with aspect ratios close to 1.

/** Smallest share of the layout any block gets, so tiny categories stay visible and clickable. */
export const MINIMUM_SHARE = 0.035;

function worst(row, side) {
  const sum = row.reduce((a, b) => a + b, 0);
  if (sum <= 0 || !row.length) return Infinity;
  const max = Math.max(...row);
  const min = Math.min(...row);
  if (min <= 0) return Infinity;
  return Math.max((side * side * max) / (sum * sum), (sum * sum) / (side * side * min));
}

/** Returns one {x, y, w, h} per weight, filling a width × height box. */
export function squarify(weights, width, height) {
  const result = weights.map(() => ({ x: 0, y: 0, w: 0, h: 0 }));
  const total = weights.reduce((a, b) => a + b, 0);
  if (total <= 0 || width <= 0 || height <= 0) return result;
  const scale = (width * height) / total;
  const areas = weights.map(w => w * scale);
  let rx = 0, ry = 0, rw = width, rh = height;
  let start = 0;
  while (start < areas.length) {
    const side = Math.min(rw, rh);
    let end = start + 1;
    while (end < areas.length && worst(areas.slice(start, end + 1), side) <= worst(areas.slice(start, end), side)) end++;
    const row = areas.slice(start, end);
    const rowArea = row.reduce((a, b) => a + b, 0);
    const isLast = end === areas.length;
    if (rw >= rh) {
      const w = isLast ? rw : rowArea / rh;
      let y = ry;
      row.forEach((area, k) => {
        const h = area / w;
        result[start + k] = { x: rx, y, w, h };
        y += h;
      });
      rx += w; rw -= w;
    } else {
      const h = isLast ? rh : rowArea / rw;
      let x = rx;
      row.forEach((area, k) => {
        const w = area / h;
        result[start + k] = { x, y: ry, w, h };
        x += w;
      });
      ry += h; rh -= h;
    }
    start = end;
  }
  return result;
}

/** Layout weights for category shares, with the minimum area applied. */
export function treemapWeights(categories, total) {
  const t = Math.max(Number(total) || 0, 0.01);
  return categories.map(c => Math.max(Number(c.total) / t, MINIMUM_SHARE));
}
