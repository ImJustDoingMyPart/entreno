<script lang="ts">
  // La pregunta del día siguiente: una tarjeta en Hoy que se contesta o se descarta con un toque.
  import { app, plano } from '../lib/estado.svelte';
  import { db, ZONAS, type Chequeo } from '../lib/db';
  import { actividadDeAyer } from '../lib/chequeo';
  import { hoyStr } from '../lib/estres';
  import Paso from './Paso.svelte';

  const ayer = $derived(actividadDeAyer(app.sesiones, app.carreras));
  let c = $state<Chequeo>({ fecha: hoyStr(), recuperacion: 7, agujetas: 0, zonas: [], nota: '' });

  function zona(z: string) {
    c.zonas = c.zonas.includes(z) ? c.zonas.filter((x) => x !== z) : [...c.zonas, z];
  }

  async function guardar() {
    await db.chequeos.put(plano({ ...c, zonas: c.agujetas ? c.zonas : [] }));
  }

  async function descartar() {
    await db.chequeos.put({ fecha: hoyStr(), recuperacion: null, agujetas: null, zonas: [], nota: '', descartado: true });
  }
</script>

<section class="tarjeta foco pila chequeo">
  <div>
    <h2>¿Cómo amaneciste?</h2>
    <div class="mini tenue">ayer: {ayer.join(' · ')}</div>
  </div>

  <div class="dos">
    <Paso bind:valor={c.recuperacion} paso={1} min={0} max={10} etiqueta="recuperación (0–10)" formato={String} />
    <Paso bind:valor={c.agujetas} paso={1} min={0} max={10} etiqueta="agujetas (0–10)" formato={String} />
  </div>

  {#if c.agujetas}
    <div class="zonas">
      {#each ZONAS as z (z)}
        <button class="chip" class:elegido={c.zonas.includes(z)} aria-pressed={c.zonas.includes(z)} onclick={() => zona(z)}>{#if c.zonas.includes(z)}<i>check</i>{/if}{z}</button>
      {/each}
    </div>
  {/if}

  <div class="fila">
    <button class="btn primario crece" onclick={guardar}><i>check</i>Listo</button>
    <button class="btn plano chico" onclick={descartar}><i>close</i>Hoy no</button>
  </div>
</section>

<style>
  .chequeo {
    margin-bottom: var(--sp-4);
  }

  .dos {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--sp-3);
  }

  .zonas {
    display: flex;
    flex-wrap: wrap;
    gap: var(--sp-2);
  }
</style>
