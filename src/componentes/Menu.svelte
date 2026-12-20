<script lang="ts" module>
  export type Accion = {
    icono: string;
    texto: string;
    hacer: () => void;
    /** Con valor, la acción es una casilla: se marca con la tilde. */
    marcada?: boolean;
    deshabilitada?: boolean;
  };
</script>

<script lang="ts">
  // El menú de tres puntos, como el de maestro: crece desde su botón y, si abajo no entra, se abre
  // encima. Se cierra al elegir, al tocar afuera, con Escape o al salir con el teclado.
  import { tick } from 'svelte';

  let { etiqueta, acciones }: { etiqueta: string; acciones: Accion[] } = $props();

  let abierto = $state(false);
  let arriba = $state(false);
  let raiz: HTMLElement | undefined = $state();
  let lista: HTMLElement | undefined = $state();
  let boton: HTMLButtonElement | undefined = $state();

  const items = () => [...(lista?.querySelectorAll<HTMLButtonElement>('button:not(:disabled)') ?? [])];

  async function alternar() {
    abierto = !abierto;
    if (!abierto) return;
    arriba = false;
    await tick();
    if (!lista || !boton) return;
    const b = boton.getBoundingClientRect();
    const piso = document.querySelector('nav')?.getBoundingClientRect().top ?? innerHeight;
    // offsetHeight y no el rectángulo: la escala de la entrada no lo achica.
    const hace = lista.offsetHeight + 8;
    arriba = piso - b.bottom < hace && b.top >= hace;
    items()[0]?.focus({ preventScroll: true });
  }

  function cerrar(devolverFoco = false) {
    abierto = false;
    if (devolverFoco) boton?.focus();
  }

  function tecla(e: KeyboardEvent) {
    if (!abierto) return;
    if (e.key === 'Escape') {
      e.preventDefault();
      cerrar(true);
    } else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const xs = items();
      const i = xs.indexOf(document.activeElement as HTMLButtonElement);
      xs[(i + (e.key === 'ArrowDown' ? 1 : -1) + xs.length) % xs.length]?.focus();
    }
  }
</script>

<svelte:window onpointerdown={(e) => abierto && !raiz?.contains(e.target as Node) && cerrar()} />

<!-- svelte-ignore a11y_no_static_element_interactions -->
<div class="menu" bind:this={raiz} onkeydown={tecla} onfocusout={(e) => e.relatedTarget && !raiz?.contains(e.relatedTarget as Node) && cerrar()}>
  <button bind:this={boton} type="button" class="icon-btn" aria-label={etiqueta} aria-haspopup="menu" aria-expanded={abierto} onclick={alternar}>
    <i>more_vert</i>
  </button>
  {#if abierto}
    <div bind:this={lista} class="flotante lista" class:arriba role="menu">
      {#each acciones as a (a.texto)}
        <button
          type="button"
          class="opcion"
          role={a.marcada === undefined ? 'menuitem' : 'menuitemcheckbox'}
          aria-checked={a.marcada}
          disabled={a.deshabilitada}
          onclick={() => {
            cerrar(true);
            a.hacer();
          }}
        >
          <i>{a.marcada ? 'check' : a.icono}</i>{a.texto}
        </button>
      {/each}
    </div>
  {/if}
</div>

<style>
  .menu {
    position: relative;
    flex: none;
  }

  .lista {
    position: absolute;
    z-index: 20;
    inset-block-start: calc(100% + var(--sp-1));
    inset-inline-end: 0;
    display: grid;
    inline-size: max-content;
    transform-origin: top right;
    animation: entrar var(--dur-m) var(--ease);
  }

  .lista.arriba {
    inset-block: auto calc(100% + var(--sp-1));
    transform-origin: bottom right;
  }

  .opcion:disabled {
    opacity: var(--a-disabled);
  }

  @keyframes entrar {
    from {
      opacity: 0;
      scale: 0.92;
    }
  }

  @media (prefers-reduced-motion: reduce) {
    .lista {
      animation: none;
    }
  }
</style>
