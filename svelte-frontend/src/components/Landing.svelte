<script>
  import AuthControls from './AuthControls.svelte'
  import CategoryMap from './report/CategoryMap.svelte'
  import { session } from '../lib/session.svelte.js'
  import { SAMPLE_INSIGHTS } from '../lib/sampleReport.js'
  import { categoryShortName } from '../lib/categoryColors.js'
  import { formatBRL, formatPercent, formatPeriod } from '../lib/formatters.js'

  const sample = SAMPLE_INSIGHTS
  const top = sample.topCategory
  const small = sample.smallPurchases
  const regular = sample.regulars[0]
  const WEEKDAYS = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado']
</script>

<div class="landing">
  <section class="hero">
    <div class="hero-text">
      <img class="logo" src="/somai-logo.png" alt="Somaí" width="220" />
      <h1>Para onde foi seu dinheiro, em um minuto.</h1>
      <p class="lead muted">Envie a fatura do cartão ou o extrato da conta em PDF. O Somaí lê os lançamentos, confere com o total que o próprio banco imprime e mostra para onde foi cada real.</p>
      <div class="signin">
        <AuthControls user={session.user} authReady={session.authReady} />
        <p class="consent">Ao entrar, você concorda com os <a href="/terms" data-native>Termos</a> e a <a href="/privacy" data-native>Política de Privacidade</a>.</p>
      </div>
    </div>

    <a class="preview card" href="/exemplo" aria-label="Abrir o relatório de exemplo">
      <div class="preview-head">
        <p class="kicker">Exemplo · {formatPeriod(sample.period.start, sample.period.end)}</p>
        <span class="seal">Bateu com a fatura ao centavo</span>
      </div>
      <p class="preview-total num">{formatBRL(sample.total)}</p>
      <div class="receipt-underline" aria-hidden="true"><span></span><span></span></div>
      <CategoryMap categories={sample.categories} total={sample.total} compact showList={false} />
      <span class="preview-cta">Ver o relatório de exemplo completo →</span>
    </a>
  </section>

  <section class="examples" aria-labelledby="examples-title">
    <h2 id="examples-title">O tipo de coisa que você descobre</h2>
    <div class="cards">
      <article class="card card-pad">
        <p class="eyebrow">Para onde foi a maior parte</p>
        <p><strong>{categoryShortName(top.category)}</strong> levou {formatPercent(top.share)} do mês: {formatBRL(top.total)}.</p>
      </article>
      <article class="card card-pad">
        <p class="eyebrow">Compras pequenas</p>
        <p>{small.count} compras abaixo de {formatBRL(small.threshold)} somaram <strong>{formatBRL(small.total)}</strong>.</p>
      </article>
      <article class="card card-pad">
        <p class="eyebrow">Lugares a que você voltou</p>
        <p><strong>{regular.name}</strong>: {regular.visits} vezes, {formatBRL(regular.total)} no total.</p>
      </article>
      <article class="card card-pad">
        <p class="eyebrow">Ritmo da semana</p>
        <p>O dia mais caro foi <strong>{WEEKDAYS[sample.weekRhythm.peak]}</strong>, com média de {formatBRL(sample.weekRhythm.averages[sample.weekRhythm.peak])}.</p>
      </article>
    </div>
    <p class="muted small">Valores do relatório de exemplo, que é fictício.</p>
  </section>

  <section class="how" aria-labelledby="how-title">
    <h2 id="how-title">Como funciona</h2>
    <ol>
      <li><strong>Baixe o PDF</strong> da fatura ou do extrato no app ou no site do seu banco.</li>
      <li><strong>Envie aqui</strong> (até 6 arquivos). Pelo iPhone, dá para compartilhar direto do app do banco.</li>
      <li><strong>Confira e ajuste.</strong> Se algo não bater com o documento, avisamos. Você muda categorias com um clique.</li>
    </ol>
    <p class="muted small">O PDF não fica guardado: guardamos só os lançamentos lidos. Você pode excluir sua conta e tudo o que ela tem quando quiser.</p>
  </section>
</div>

<style>
  .landing { max-width: 1180px; margin: 2rem auto 0; display: flex; flex-direction: column; gap: 3.5rem; }
  .hero { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.05fr); gap: 2.5rem; align-items: center; }
  .hero-text { display: flex; flex-direction: column; gap: 1.1rem; }
  .logo { height: auto; max-width: 220px; }
  h1 { font-size: clamp(2.1rem, 4.5vw, 3.2rem); font-weight: 800; letter-spacing: -0.04em; line-height: 1.05; }
  .lead { font-size: 1.05rem; line-height: 1.6; max-width: 34rem; }
  .signin { max-width: 22rem; display: flex; flex-direction: column; gap: 0.6rem; margin-top: 0.4rem; }
  .consent { font-size: 0.78rem; color: var(--text-muted); }
  .preview { display: flex; flex-direction: column; gap: 0.6rem; padding: 1.4rem; color: var(--text-main); transition: border-color var(--transition), transform var(--transition); }
  .preview:hover { color: var(--text-main); border-color: var(--primary-line); transform: translateY(-2px); }
  .preview-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 0.5rem; }
  .seal { padding: 4px 10px; border-radius: 999px; background: var(--primary-soft); color: #6ee7b7; font-size: 0.75rem; font-weight: 600; }
  .preview-total { font-size: 2.5rem; font-weight: 800; letter-spacing: -0.04em; line-height: 1; }
  .preview .receipt-underline { width: 200px; margin-bottom: 0.6rem; }
  .preview-cta { margin-top: 0.4rem; color: var(--primary); font-weight: 600; font-size: 0.9rem; }
  h2 { font-size: 1.4rem; margin-bottom: 1rem; }
  .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 1rem; }
  .cards .card { display: flex; flex-direction: column; gap: 0.5rem; font-size: 1rem; line-height: 1.45; }
  .small { margin-top: 0.75rem; font-size: 0.8rem; }
  ol { margin: 0; padding-left: 1.3rem; display: flex; flex-direction: column; gap: 0.7rem; max-width: 46rem; line-height: 1.55; }
  @media (max-width: 900px) { .hero { grid-template-columns: 1fr; } }
</style>
