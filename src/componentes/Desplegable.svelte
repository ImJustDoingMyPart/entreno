<script lang="ts">
  // El único desplegable de la app (lo controla desplegable.test.ts: no hay <select> suelto). Es un
  // <select> con `appearance: base-select`, así el navegador sigue manejando teclado, foco y posición,
  // y la lista se ve como el menú flotante de maestro. Donde no está soportado (Firefox) queda la
  // lista del sistema. Tres formas:
  //
  // - `titulo`: el título de la pantalla o de la tarjeta es el selector.
  // - `compacto`: una píldora tonal que elige algo al lado de un título.
  // - sin nada: un campo de formulario, a todo el ancho.
  //
  // Una opción puede llevar segunda línea (<small>) y una insignia; el botón muestra solo el nombre.
  // Para eso va <option><span>Nombre</span><small>Detalle</small></option>.
  import type { Snippet } from 'svelte';

  let {
    value = $bindable(),
    onchange,
    compacto = false,
    titulo = false,
    etiqueta,
    children,
  }: {
    value: unknown;
    onchange?: (e: Event & { currentTarget: HTMLSelectElement }) => void;
    compacto?: boolean;
    titulo?: boolean;
    /** aria-label, cuando no hay un <label> alrededor. */
    etiqueta?: string;
    children: Snippet;
  } = $props();
</script>

<span class="desplegable" class:compacto class:titulo>
  <select bind:value {onchange} aria-label={etiqueta}>
    <button>
      <selectedcontent></selectedcontent>
      <i aria-hidden="true">expand_more</i>
    </button>
    {@render children()}
  </select>
</span>

<style>
  .desplegable {
    display: block;
    min-width: 0;
  }

  .compacto,
  .titulo {
    display: inline-block;
    max-width: 100%;
  }

  .compacto {
    flex: none;
    max-width: 60%;
  }

  /* El resaltado sobresale --sp-1 para que el texto quede cerca de la línea del resto. El margen va
     en la caja de afuera: en el <select> la achicaría y recortaría el texto. */
  .titulo {
    margin-inline-start: calc(-1 * var(--sp-1));
  }

  select {
    appearance: none;
    cursor: pointer;
  }

  /* Sin base-select el botón de adentro no existe y manda el estilo del propio <select>. */
  .compacto select,
  .titulo select {
    width: auto;
    max-width: 100%;
    field-sizing: content;
  }

  @supports (appearance: base-select) {
    select,
    select::picker(select) {
      appearance: base-select;
    }

    select {
      display: flex;
      align-items: center;
      field-sizing: fixed;
    }

    select::picker-icon {
      display: none;
    }

    select > button {
      display: flex;
      flex: 1;
      align-items: center;
      justify-content: space-between;
      gap: var(--sp-2);
      min-width: 0;
      overflow: hidden;
    }

    selectedcontent {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    selectedcontent :global(:is(small, .insignia)) {
      display: none;
    }

    button > i {
      font-size: var(--icon-m);
      transition: transform var(--dur-m) var(--ease);
    }

    select:open button > i {
      transform: rotate(180deg);
    }

    /* Estos dos miden lo que la opción elegida y solo se recortan si no entran. */
    .compacto select,
    .titulo select {
      width: max-content;
      max-width: 100%;
    }

    .compacto select > button,
    .titulo select > button {
      flex: 0 1 auto;
    }

    .compacto select {
      block-size: 2.5rem;
      padding: 0 var(--sp-3) 0 var(--sp-4);
      border: 0;
      border-radius: var(--r-full);
      background: var(--secondary-container);
      color: var(--on-secondary-container);
      font: var(--type-label-l);
    }

    .titulo select {
      min-block-size: 0;
      padding: var(--sp-1) var(--sp-2);
      border: 0;
      border-radius: var(--r-m);
      font: var(--titulo-fuente, var(--type-title-l));
    }

    .compacto select:hover,
    .titulo select:hover {
      background-image: linear-gradient(
        color-mix(in srgb, currentColor var(--a-hover), transparent),
        color-mix(in srgb, currentColor var(--a-hover), transparent)
      );
    }

    .titulo select:focus,
    .compacto select:focus {
      box-shadow: none;
    }

    select:focus-visible {
      outline: 2px solid var(--primary);
    }

    /* La misma caja que .flotante (un pseudoelemento no puede compartir su regla). */
    select::picker(select) {
      min-inline-size: anchor-size(inline);
      max-block-size: min(20rem, 60dvh);
      margin-block: var(--sp-1);
      padding: var(--sp-1);
      border: 0;
      border-radius: var(--r-l);
      background: var(--surface-container-highest);
      color: var(--on-surface);
      box-shadow: var(--sombra);
      opacity: 0;
      scale: 0.92;
      transition:
        opacity var(--dur-m) var(--ease),
        scale var(--dur-m) var(--ease),
        overlay var(--dur-m) allow-discrete,
        display var(--dur-m) allow-discrete;
    }

    select:open::picker(select) {
      opacity: 1;
      scale: 1;
    }

    @starting-style {
      select:open::picker(select) {
        opacity: 0;
        scale: 0.92;
      }
    }

    /* Las opciones las escribe quien usa el componente. */
    select :global(option) {
      display: grid;
      grid-template-columns: var(--icon-m) 1fr auto;
      align-content: center;
      align-items: center;
      column-gap: var(--sp-3);
      min-block-size: 3rem;
      padding: var(--sp-1) var(--sp-3) var(--sp-1) var(--sp-2);
      border-radius: var(--r-m);
      font: var(--type-body-m);
      white-space: nowrap;
      cursor: pointer;
    }

    select :global(option::checkmark) {
      content: 'check';
      grid-column: 1;
      grid-row: 1 / span 2;
      font-family: 'Material Symbols Outlined';
      font-size: var(--icon-m);
    }

    select :global(option > :not(.insignia)) {
      grid-column: 2;
    }

    select :global(option > .insignia) {
      grid-column: 3;
      grid-row: 1 / span 2;
    }

    select :global(option > small) {
      color: var(--on-surface-variant);
      font: var(--type-caption);
    }

    /* Una opción de puro texto ocupa la columna del medio. */
    select :global(option:not(:has(*))) {
      grid-template-columns: var(--icon-m) 1fr;
    }

    select :global(option:hover),
    select :global(option:focus-visible) {
      background: color-mix(in srgb, var(--on-surface) var(--a-hover), transparent);
      outline: none;
    }

    select :global(option:checked) {
      background: var(--secondary-container);
      color: var(--on-secondary-container);
    }
  }
</style>
