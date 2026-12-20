<script lang="ts">
  // Casillas de variantes (pausa, pines, cinturón, tempo…). Tempo marcado pide su valor, que viaja
  // en el mismo texto ("tempo 0-0-2"). Con `libre`, un campo para sumar una que no esté en la lista.
  import { alternar, casilla } from '../lib/variantes';

  let {
    variantes,
    opciones,
    libre = false,
    cambiar,
  }: { variantes: string[]; opciones: string[]; libre?: boolean; cambiar: (vs: string[]) => void } = $props();

  const marcada = (c: string) => variantes.some((v) => casilla(v) === c);
  const tempo = $derived(variantes.find((v) => casilla(v) === 'tempo')?.replace(/^tempo\s*/i, '') ?? '');
  const todas = $derived([...opciones, ...variantes.map(casilla).filter((c) => !opciones.includes(c))]);

  let otra = $state('');
  function sumar() {
    const c = otra.trim().toLowerCase();
    if (c && !marcada(c)) cambiar(alternar(variantes, c));
    otra = '';
  }
</script>

<div class="variantes">
  {#each todas as c (c)}
    <button type="button" class="chip" class:elegido={marcada(c)} aria-pressed={marcada(c)} onclick={() => cambiar(alternar(variantes, c, c === 'tempo' ? tempo || '0-0-2' : ''))}>
      {#if marcada(c)}<i>check</i>{/if}{c}
    </button>
    {#if c === 'tempo' && marcada(c)}
      <input
        class="tempo num"
        value={tempo}
        onchange={(e) => cambiar(variantes.map((v) => (casilla(v) === 'tempo' ? `tempo ${e.currentTarget.value.trim()}`.trim() : v)))}
        placeholder="0-0-2"
        aria-label="tempo"
        spellcheck="false"
      />
    {/if}
  {/each}
  {#if libre}
    <input class="otra" bind:value={otra} onkeydown={(e) => e.key === 'Enter' && (e.preventDefault(), sumar())} onblur={sumar} placeholder="+ otra" />
  {/if}
</div>

<style>
  .variantes {
    display: flex;
    flex-wrap: wrap;
    gap: var(--sp-2);
    align-items: center;
  }

  .tempo,
  .otra {
    width: 6.5em;
    min-block-size: 2rem;
    padding: 0 var(--sp-2);
    font: var(--type-body-m);
  }

  .otra {
    width: 7em;
    border-style: dashed;
  }
</style>
