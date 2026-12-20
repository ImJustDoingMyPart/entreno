<script lang="ts">
  import { onMount } from 'svelte';
  import { app, calentadas, iniciar, porId, sesionEnCurso, type Vista } from './lib/estado.svelte';
  import { avisar, prepararAvisos, textoPendiente } from './lib/aviso';
  import Hoy from './vistas/Hoy.svelte';
  import Play from './vistas/Play.svelte';
  import Programa from './vistas/Programa.svelte';
  import Progreso from './vistas/Progreso.svelte';
  import Carreras from './vistas/Carreras.svelte';
  import Ajustes from './vistas/Ajustes.svelte';

  // El muestrario de piezas se abre con #muestrario; se carga recién ahí y no toca los datos.
  let hash = $state(location.hash);
  const enMuestrario = $derived(hash === '#muestrario');

  onMount(iniciar);

  // Recordatorio de la serie pendiente al dejar la app con una sesión abierta (lib/aviso.ts).
  onMount(() => {
    prepararAvisos();
    const alCambiar = () => {
      if (document.visibilityState === 'visible') return;
      const s = sesionEnCurso();
      if (!s || !app.ajustes.aviso) return;
      const ejs = porId.ejercicios;
      const t = textoPendiente(s, { ejercicio: (id) => ejs.get(id), ajustes: app.ajustes, calentadas });
      if (t) avisar(t);
    };
    const alMensaje = (e: MessageEvent) => {
      if (e.data?.ir === 'play' && sesionEnCurso()) app.vista = 'play';
    };
    document.addEventListener('visibilitychange', alCambiar);
    navigator.serviceWorker?.addEventListener('message', alMensaje);
    return () => {
      document.removeEventListener('visibilitychange', alCambiar);
      navigator.serviceWorker?.removeEventListener('message', alMensaje);
    };
  });

  const NAV: { id: Vista; nombre: string; icono: string }[] = [
    { id: 'hoy', nombre: 'Hoy', icono: 'today' },
    { id: 'programa', nombre: 'Programa', icono: 'event_note' },
    { id: 'progreso', nombre: 'Progreso', icono: 'monitoring' },
    { id: 'carreras', nombre: 'Correr', icono: 'directions_run' },
    { id: 'ajustes', nombre: 'Ajustes', icono: 'settings' },
  ];

  const enCurso = $derived(sesionEnCurso());
</script>

<svelte:window onhashchange={() => (hash = location.hash)} />

{#if enMuestrario}
  {#await import('./vistas/Muestrario.svelte') then m}
    <m.default />
  {/await}
{:else if app.listo}
  <main class:play={app.vista === 'play'}>
    {#if app.vista === 'hoy'}<Hoy />
    {:else if app.vista === 'play'}<Play />
    {:else if app.vista === 'programa'}<Programa />
    {:else if app.vista === 'progreso'}<Progreso />
    {:else if app.vista === 'carreras'}<Carreras />
    {:else if app.vista === 'ajustes'}<Ajustes />
    {/if}
  </main>

  {#if app.vista !== 'play'}
    <nav>
      {#if enCurso}
        <button class="btn primario volver" onclick={() => (app.vista = 'play')}>
          <i>play_arrow</i><span>Volver a la sesión · {enCurso.nombre}</span>
        </button>
      {/if}
      <div class="destinos">
        {#each NAV as n (n.id)}
          <button class="destino" class:activa={app.vista === n.id} aria-current={app.vista === n.id ? 'page' : undefined} onclick={() => (app.vista = n.id)}>
            <span class="indicador"><i class:lleno={app.vista === n.id}>{n.icono}</i></span>
            <span>{n.nombre}</span>
          </button>
        {/each}
      </div>
    </nav>
  {/if}
{/if}

<style>
  main {
    max-width: 40rem;
    margin: 0 auto;
    padding: var(--sp-4) var(--sp-4) calc(var(--alto-nav) + var(--sp-6) + env(safe-area-inset-bottom));
  }

  main.play {
    padding-bottom: calc(var(--sp-6) + env(safe-area-inset-bottom));
  }

  /* La barra de navegación de M3: superficie del contenedor, el destino activo con su indicador
   * en píldora (secondary-container) y el ícono relleno. */
  nav {
    position: fixed;
    inset: auto 0 0 0;
    z-index: 10;
    background: var(--surface-container);
    padding: 0 var(--sp-2) env(safe-area-inset-bottom);
  }

  .volver {
    display: flex;
    width: calc(100% - 2 * var(--sp-2));
    max-width: 39rem;
    margin: var(--sp-3) auto 0;
  }

  .volver > span {
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .destinos {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    max-width: 40rem;
    height: var(--alto-nav);
    margin: 0 auto;
  }

  .destino {
    display: grid;
    align-content: center;
    justify-items: center;
    gap: var(--sp-1);
    color: var(--on-surface-variant);
    font: var(--type-label-m);
    overflow: visible;
  }

  .indicador {
    display: grid;
    place-items: center;
    width: var(--sp-16);
    height: var(--sp-8);
    border-radius: var(--r-full);
    position: relative;
    overflow: hidden;
    transition: background-color var(--dur-m) var(--ease);
  }

  /* La capa de estado va en el indicador, no en todo el destino. */
  .indicador::after {
    content: '';
    position: absolute;
    inset: 0;
    background: currentColor;
    opacity: 0;
    transition: opacity var(--dur-s) var(--ease);
  }

  .destino:hover .indicador::after {
    opacity: var(--a-hover);
  }

  .destino:active .indicador::after {
    opacity: var(--a-press);
  }

  .destino.activa {
    color: var(--on-surface);
  }

  .destino.activa .indicador {
    background: var(--secondary-container);
    color: var(--on-secondary-container);
  }
</style>
