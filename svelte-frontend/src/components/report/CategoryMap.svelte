<script>
  import { squarify, treemapWeights } from '../../lib/treemap.js'
  import { categoryColor, categoryInk, categoryShortName } from '../../lib/categoryColors.js'
  import { formatBRL, formatPercent } from '../../lib/formatters.js'

  /** categories: [{ category, total, count, share }] biggest first, as the insights endpoint returns them. */
  let { categories = [], total = 0, hrefFor = null, compact = false, showList = true } = $props()

  let width = $state(0)
  let height = $state(0)
  let hovered = $state('')

  let rects = $derived(squarify(treemapWeights(categories, total), width, height))
  let maxTotal = $derived(Math.max(...categories.map(c => Number(c.total)), 1))
</script>

<div class="map" class:compact class:with-list={showList}>
  <div class="treemap" bind:clientWidth={width} bind:clientHeight={height} role="list" aria-label="Gastos por categoria">
    {#each categories as item, i (item.category)}
      {@const r = rects[i]}
      {#if r && r.w > 0}
        {@const big = r.w >= 96 && r.h >= 64}
        {@const mid = r.w >= 40 && r.h >= 28}
        <svelte:element this={hrefFor ? 'a' : 'div'} role="listitem"
          href={hrefFor ? hrefFor(item.category) : undefined}
          class="block" class:dim={hovered && hovered !== item.category} class:lit={hovered === item.category}
          style={`left:${r.x + 3}px;top:${r.y + 3}px;width:${Math.max(r.w - 6, 0)}px;height:${Math.max(r.h - 6, 0)}px;--c:${categoryColor(item.category)};--ink:${categoryInk(item.category)};animation-delay:${i * 35}ms`}
          aria-label={`${item.category}: ${formatBRL(item.total)}, ${formatPercent(item.share)}`}
          onmouseenter={() => (hovered = item.category)} onmouseleave={() => (hovered = '')}
          onfocus={() => (hovered = item.category)} onblur={() => (hovered = '')}>
          {#if mid}
            <span class="block-text" aria-hidden="true">
              {#if big}<span class="block-name">{categoryShortName(item.category)}</span>{/if}
              <span class="block-share num" class:large={big}>{formatPercent(item.share)}</span>
              {#if big && !compact && r.h >= 100}<span class="block-value num">{formatBRL(item.total)}</span>{/if}
            </span>
          {/if}
        </svelte:element>
      {/if}
    {/each}
  </div>

  {#if showList}
    <ul class="list">
      {#each categories as item (item.category)}
        <li onmouseenter={() => (hovered = item.category)} onmouseleave={() => (hovered = '')}
          onfocusin={() => (hovered = item.category)} onfocusout={() => (hovered = '')}>
          <svelte:element this={hrefFor ? 'a' : 'div'} href={hrefFor ? hrefFor(item.category) : undefined}
            class="row" class:lit={hovered === item.category}
            style={`--c:${categoryColor(item.category)}`}>
            <span class="swatch" aria-hidden="true"></span>
            <span class="row-main">
              <span class="row-top">
                <span class="row-name">{item.category}</span>
                <span class="row-value num">{formatBRL(item.total)} <span class="muted">· {formatPercent(item.share)}</span></span>
              </span>
              <span class="bar" aria-hidden="true"><span style={`width:${(Number(item.total) / maxTotal) * 100}%`}></span></span>
            </span>
          </svelte:element>
        </li>
      {/each}
    </ul>
  {/if}
</div>

<style>
  .map { display: grid; gap: 1.25rem; }
  .map > * { min-width: 0; }
  .map.with-list { grid-template-columns: minmax(0, 1.25fr) minmax(260px, 1fr); }
  .treemap { position: relative; height: 340px; }
  .compact .treemap { height: 220px; }
  .block {
    position: absolute; border-radius: 14px; overflow: hidden; color: var(--ink);
    background: linear-gradient(color-mix(in srgb, var(--c) 72%, transparent), color-mix(in srgb, var(--c) 38%, #000 20%));
    border: 1px solid color-mix(in srgb, var(--c) 60%, white 25%);
    transition: opacity var(--transition), box-shadow var(--transition), transform var(--transition);
    animation: grow 420ms cubic-bezier(.2, .8, .2, 1) both;
  }
  a.block:hover { color: var(--ink); }
  .block.dim { opacity: 0.35; }
  .block.lit { box-shadow: 0 0 22px color-mix(in srgb, var(--c) 55%, transparent); }
  @keyframes grow { from { opacity: 0; transform: scale(0.9); } }
  .block-text { position: absolute; left: 0; top: 0; right: 0; padding: 0.55rem 0.65rem; display: flex; flex-direction: column; gap: 1px; }
  .block-name { font-size: 0.8rem; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .block-share { font-size: 0.75rem; font-weight: 800; }
  .block-share.large { font-size: 1.35rem; letter-spacing: -0.02em; }
  .block-value { font-size: 0.78rem; font-weight: 600; opacity: 0.85; }
  .list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
  .row { display: flex; align-items: center; gap: 0.75rem; padding: 0.5rem 0.4rem; border-radius: 10px; color: var(--text-main); }
  a.row:hover, .row.lit { background: var(--surface-1); color: var(--text-main); }
  .swatch { width: 28px; height: 28px; border-radius: 8px; background: linear-gradient(var(--c), color-mix(in srgb, var(--c) 65%, black)); flex: none; }
  .row-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 5px; }
  .row-top { display: flex; justify-content: space-between; gap: 0.6rem; font-size: 0.86rem; }
  .row-name { font-weight: 500; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .row-value { font-weight: 600; white-space: nowrap; }
  .bar { height: 4px; border-radius: 2px; background: rgba(255, 255, 255, 0.06); }
  .bar span { display: block; height: 100%; border-radius: 2px; background: var(--c); }
  @media (max-width: 860px) {
    .map.with-list { grid-template-columns: minmax(0, 1fr); }
    .treemap { height: 260px; }
  }
</style>
