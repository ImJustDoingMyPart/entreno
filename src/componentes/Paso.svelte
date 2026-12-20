<script lang="ts">
  // Un número que se ajusta con − y +, sin teclado (especificación, 5.2). Tocar el valor permite
  // escribirlo igual, para el salto grande.
  import { kg } from '../lib/formato';

  let {
    valor = $bindable(),
    paso,
    min = 0,
    max = Infinity,
    etiqueta,
    opcional = false,
    formato = kg,
    inicio,
    compacto = false,
  }: {
    valor: number | null;
    paso: number;
    min?: number;
    max?: number;
    etiqueta: string;
    opcional?: boolean;
    formato?: (n: number) => string;
    /** Desde dónde arranca el + cuando está vacío (si no, desde min). */
    inicio?: number;
    /** En una sola fila, para un ajuste que se cambia poco: nombre a la izquierda y − valor + chicos. */
    compacto?: boolean;
  } = $props();

  let editando = $state(false);
  // El número va arriba con todo el ancho y − + abajo: con tres campos por fila y los botones al
  // costado, a "102,5" o "7,5" le quedaban ~30px y se metía debajo del +. La letra igual se achica
  // si no entra.
  const texto = $derived(valor == null ? '—' : formato(valor));

  function mover(d: number) {
    if (valor == null) {
      valor = d > 0 ? (inicio ?? min) : null;
      return;
    }
    const n = Math.round((valor + d * paso) * 1000) / 1000;
    if (opcional && n < min) valor = null;
    else valor = Math.min(max, Math.max(min, n));
  }
</script>

<div class="paso" class:compacto style="--chars:{Math.max(3, texto.length)}">
  <span class="mini tenue">{etiqueta}</span>
  {#if editando}
    <!-- svelte-ignore a11y_autofocus -->
    <input
      type="number"
      inputmode="decimal"
      step={paso}
      autofocus
      value={valor ?? ''}
      onblur={(e) => {
        const v = e.currentTarget.value;
        valor = v === '' ? (opcional ? null : valor) : Number(v);
        editando = false;
      }}
      onkeydown={(e) => e.key === 'Enter' && e.currentTarget.blur()}
    />
  {:else}
    <button class="valor num" onclick={() => (editando = true)}>{texto}</button>
  {/if}
  <div class="control">
    <button class="btn solo" aria-label="menos {etiqueta}" onclick={() => mover(-1)}><i>remove</i></button>
    <button class="btn solo" aria-label="más {etiqueta}" onclick={() => mover(1)}><i class="gira">add</i></button>
  </div>
</div>

<style>
  /* Compacto: el orden pasa a nombre, −, valor, +. */
  .compacto.paso {
    container-type: normal;
    grid-template-columns: 1fr auto 4.5rem auto;
    grid-template-areas: 'nombre menos valor mas';
    align-items: center;
    gap: var(--sp-1);
    min-block-size: 3rem;
    text-align: left;
  }

  .compacto > span {
    grid-area: nombre;
    font: var(--type-body-m);
    color: var(--on-surface);
  }

  .compacto > :is(.valor, input) {
    grid-area: valor;
    font: var(--type-title-m);
  }

  .compacto .control {
    display: contents;
  }

  /* El .btn.solo es para ganarles a las puntas del grupo grande, de más abajo. */
  .compacto .control > .btn.solo {
    inline-size: 2rem;
    block-size: 2rem;
    border-radius: var(--r-full);
  }

  .compacto .control > .btn:first-child {
    grid-area: menos;
  }

  .compacto .control > .btn:last-child {
    grid-area: mas;
  }

  .compacto .control > .btn > i {
    font-size: var(--icon-m);
  }

  .paso {
    container-type: inline-size;
    display: grid;
    gap: var(--sp-1);
    justify-items: stretch;
    text-align: center;
  }

  /* − y + son botones tonales unidos, como un segmentado: puntas redondas, unión chica. */
  .control {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--sp-hair);
  }

  .control > .btn {
    padding: 0;
  }

  .control > .btn:first-child {
    border-start-end-radius: var(--r-s);
    border-end-end-radius: var(--r-s);
  }

  .control > .btn:last-child {
    border-start-start-radius: var(--r-s);
    border-end-start-radius: var(--r-s);
  }

  .control > .btn > i {
    font-size: var(--icon-xl);
  }

  /* El número: grande y en el lugar; la letra se achica si no entra. */
  .valor,
  input {
    font-weight: 400;
    font-size: clamp(0.6875rem, calc(100cqi / (var(--chars) * 0.55)), 1.5rem);
    line-height: 2rem;
    text-align: center;
    white-space: nowrap;
    overflow: hidden;
    min-width: 0;
    width: 100%;
  }

  .valor {
    padding: var(--sp-1) 0;
    border-radius: var(--r-s);
  }

  input {
    min-block-size: 0;
    padding: var(--sp-1) 0;
  }
</style>
