<script>
  import { onMount } from 'svelte'
  import { router, startRouter, navigate } from './lib/router.svelte.js'
  import { session, startSession } from './lib/session.svelte.js'
  import { clearReport } from './lib/reportStore.svelte.js'
  import Rail from './components/Rail.svelte'
  import Home from './routes/Home.svelte'
  import ReportPage from './routes/ReportPage.svelte'
  import Account from './routes/Account.svelte'

  onMount(() => {
    const stopRouter = startRouter()
    const stopSession = startSession(() => {
      clearReport()
      // A signed-out visitor can still look at the example report.
      if (router.route.name === 'report' && !router.route.sample) navigate('/', { replace: true })
    })
    return () => { stopRouter(); stopSession() }
  })

  let route = $derived(router.route)

  $effect(() => {
    const titles = { home: 'Somaí · Para onde foi seu dinheiro', account: 'Somaí · Conta', notFound: 'Somaí' }
    if (route.name !== 'report') document.title = titles[route.name] ?? 'Somaí'
  })
</script>

<div class="shell">
  <Rail {route} user={session.user} />
  <main class="main" id="conteudo">
    {#if route.name === 'report'}
      <ReportPage {route} />
    {:else if route.name === 'account'}
      <Account />
    {:else if route.name === 'notFound'}
      <section class="not-found">
        <h1>Página não encontrada</h1>
        <p class="muted">Este endereço não existe no Somaí.</p>
        <a class="btn btn-primary" href="/">Voltar ao início</a>
      </section>
    {:else}
      <Home />
    {/if}
  </main>
</div>

<style>
  .shell { min-height: 100vh; display: flex; }
  .main { flex: 1; min-width: 0; padding: 1.75rem clamp(1rem, 3vw, 2.5rem) 4rem; }
  .not-found { max-width: 520px; margin: 18vh auto 0; display: flex; flex-direction: column; align-items: flex-start; gap: 0.9rem; }
  .not-found h1 { font-size: 2rem; letter-spacing: -0.03em; }
  @media (max-width: 720px) {
    .shell { flex-direction: column; }
    .main { padding: 1rem 1rem calc(5rem + env(safe-area-inset-bottom)); }
  }
</style>
