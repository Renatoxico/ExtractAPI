<script>
  import AuthControls from '../components/AuthControls.svelte'
  import { session } from '../lib/session.svelte.js'
</script>

<div class="account">
  <h1>Conta</h1>
  <section class="card card-pad">
    {#if session.user}
      <p class="muted intro">Você entrou como {session.user.email ?? session.user.displayName}.</p>
    {:else if session.authReady}
      <p class="muted intro">Entre para guardar seus relatórios e abrir de qualquer lugar.</p>
    {/if}
    <AuthControls user={session.user} authReady={session.authReady} />
  </section>
  <section class="card card-pad legal">
    <h2 class="card-title">Seus dados</h2>
    <p class="muted">Guardamos os lançamentos lidos dos seus PDFs, não os arquivos. Excluir a conta apaga relatórios, despesas e o cadastro na hora.</p>
    <nav aria-label="Documentos legais"><a href="/terms" data-native>Termos de uso</a> · <a href="/privacy" data-native>Política de privacidade</a></nav>
  </section>
</div>

<style>
  .account { max-width: 560px; margin: 1.5rem auto 0; display: flex; flex-direction: column; gap: 1.1rem; }
  h1 { font-size: 2rem; letter-spacing: -0.03em; }
  .intro { margin-bottom: 1rem; }
  .legal { display: flex; flex-direction: column; gap: 0.6rem; }
</style>
