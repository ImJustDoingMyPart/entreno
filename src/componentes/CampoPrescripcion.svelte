<script lang="ts">
  // La ficha de la prescripción: arriba la línea que se escribe, coloreada, y abajo lo que la app
  // entendió, con los kilos. El color va en una capa debajo del campo, que tiene la letra
  // transparente; las dos comparten fuente y relleno para que cada carácter caiga en su lugar. Por
  // eso la línea no cambia de peso según el tramo.
  import type { vistaPrevia } from '../lib/carga';
  import { describir, rol } from '../lib/prescripcion';
  import { resaltar } from '../lib/resaltar';
  import { carga } from '../lib/formato';

  let {
    valor = $bindable(),
    previa,
    corporal = false,
    oninput,
  }: {
    valor: string;
    previa: ReturnType<typeof vistaPrevia> | null;
    corporal?: boolean;
    oninput?: () => void;
  } = $props();

  let capa: HTMLElement | undefined = $state();
  const mal = $derived(!!previa && !previa.ok);

  // Si la línea no entra, el campo se desplaza solo: la capa lo sigue.
  function seguir(e: Event) {
    if (capa) capa.scrollLeft = (e.currentTarget as HTMLInputElement).scrollLeft;
  }
</script>

<div class="ficha" class:mal>
  <div class="edicion">
    <div class="capa" bind:this={capa} aria-hidden="true">{#each resaltar(valor) as t, i (i)}<span class={t.tipo}>{t.texto}</span>{/each}</div>
    <input
      bind:value={valor}
      oninput={(e) => (seguir(e), oninput?.())}
      onscroll={seguir}
      onkeyup={seguir}
      onselect={seguir}
      aria-label="prescripción"
      aria-invalid={mal}
      placeholder="6-8@7, 2x8@65%"
      spellcheck="false"
      autocomplete="off"
      autocapitalize="off"
    />
  </div>
  {#if previa}
    <div class="lectura">
      {#if !previa.ok}
        <span>{previa.error}</span>
      {:else}
        {#each previa.valor.grupos as g, gi}
          {@const primera = previa.series.find((x) => x.grupo === gi)}
          <span>{previa.valor.grupos.length > 1 ? `${rol(previa.valor, gi)}: ` : ''}{describir(g)}</span>
          <span class="kilos num">{primera?.objetivo.peso != null ? `≈ ${carga(primera.objetivo.peso, corporal)}` : ''}</span>
        {/each}
      {/if}
    </div>
  {/if}
</div>

<style>
  .ficha {
    overflow: hidden;
    border-radius: var(--r-l);
    background: var(--surface);
    transition: box-shadow var(--dur-s) var(--ease);
  }

  .ficha:focus-within {
    box-shadow: inset 0 0 0 2px var(--primary);
  }

  .ficha.mal {
    box-shadow: inset 0 0 0 2px var(--error);
  }

  .edicion {
    position: relative;
  }

  .capa,
  input {
    display: block;
    inline-size: 100%;
    margin: 0;
    padding: var(--sp-3) var(--sp-3) var(--sp-2);
    border: 0;
    font: var(--type-prescripcion);
    font-variant-ligatures: none;
    letter-spacing: 0;
    white-space: pre;
  }

  .capa {
    position: absolute;
    inset: 0;
    overflow: hidden;
  }

  input {
    position: relative;
    background: transparent;
    color: transparent;
    caret-color: var(--on-surface);
  }

  input:focus {
    box-shadow: none;
  }

  input::placeholder {
    color: var(--outline);
  }

  .series {
    color: var(--on-surface);
  }

  .reps {
    color: var(--primary);
  }

  .intensidad {
    color: var(--tertiary);
  }

  .signo,
  .nota {
    color: var(--on-surface-variant);
  }

  .lectura {
    display: grid;
    grid-template-columns: 1fr auto;
    gap: var(--sp-hair) var(--sp-3);
    padding: var(--sp-2) var(--sp-3) var(--sp-3);
    border-block-start: 1px solid var(--outline-variant);
    color: var(--on-surface-variant);
    font: var(--type-body-s);
  }

  .kilos {
    color: var(--primary);
  }

  .mal .lectura {
    display: block;
    color: var(--error);
  }
</style>
