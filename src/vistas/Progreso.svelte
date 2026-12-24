<script lang="ts">
  import { app, porId } from '../lib/estado.svelte';
  import { apariciones, desvios, e1rmUltimo, semanaDe, senalesFatiga, serieE1rm, volumenSemanal } from '../lib/calculos';
  import { db } from '../lib/db';
  import { fecha, hecha, kg, signo } from '../lib/formato';
  import LineaE1rm from '../componentes/LineaE1rm.svelte';
  import Desplegable from '../componentes/Desplegable.svelte';

  const ejercicios = $derived(porId.ejercicios);
  // Los que tienen e1RM: básicos y secundarios, y los accesorios que tengan referencia o series con RPE.
  const conRpe = $derived(
    app.ejercicios.filter(
      (e) => !e.archivado && (e.nivel !== 'accesorio' || e.e1rmRef != null || apariciones(e.id, app.sesiones).length > 0),
    ),
  );
  const bw = $derived(app.ajustes.pesoCorporal);

  // ─── Tabla de e1RM ───
  const ORDEN = { basico: 0, secundario: 1, accesorio: 2 } as const;
  const tabla = $derived(
    [...conRpe]
      .sort((a, b) => ORDEN[a.nivel] - ORDEN[b.nivel] || a.nombre.localeCompare(b.nombre))
      .map((e) => {
        const ap = apariciones(e.id, app.sesiones)[0];
        return { e, ultimo: e1rmUltimo(e, app.sesiones, bw), fecha: ap?.sesion.inicio ?? null };
      }),
  );

  let elegido = $state<string | null>(null);
  // Por defecto, el último ejercicio entrenado que lleve RPE.
  const reciente = $derived.by(() => {
    for (const s of app.sesiones) for (const it of s.items) if (conRpe.some((e) => e.id === it.ejercicioId) && it.series.some((x) => x.hecho)) return it.ejercicioId;
    return null;
  });
  const ej = $derived(ejercicios.get(elegido ?? reciente ?? '') ?? tabla[0]?.e ?? null);

  const puntos = $derived(ej ? serieE1rm(ej, app.sesiones, bw) : []);
  const dv = $derived(ej ? desvios(ej, app.sesiones, bw) : null);
  const fatiga = $derived(ej ? senalesFatiga(ej, app.sesiones, bw) : []);
  const historial = $derived(ej ? apariciones(ej.id, app.sesiones).slice(0, 8) : []);

  // ─── Volumen por músculo, esta semana y la anterior ───
  const estaSemana = semanaDe(Date.now());
  const pasada = semanaDe(Date.now() - 7 * 86_400_000);
  let semana = $state(estaSemana);
  const volumen = $derived(volumenSemanal(app.sesiones, ejercicios, semana));
  const filas = $derived(Object.entries(volumen).filter(([, v]) => v > 0).sort((a, b) => b[1] - a[1]));
  const maxVol = $derived(Math.max(1, ...filas.map((f) => f[1])));

  const corporalTxt = $derived(ej?.corporal ? ' (total con el cuerpo)' : '');

  async function guardarRef(id: string, txt: string) {
    const v = Number(txt.replace(',', '.'));
    await db.ejercicios.update(id, { e1rmRef: txt.trim() && v > 0 ? v : null });
  }
</script>

<h1>Progreso</h1>

<section class="tarjeta pila bloque">
  <h2>Tus e1RM</h2>
  <p class="mini tenue">
    La <b>referencia</b> la cargás vos (un test, o el número de la planilla); el <b>último</b> sale solo de la
    última sesión con RPE. Para sugerir cargas la app usa el último y, si todavía no hay, la referencia. Las
    back-offs con % van contra el e1RM del día, y las escritas con <code>%ref</code>, contra la referencia.
  </p>
  <table class="e1rms chico num">
    <thead>
      <tr><th>ejercicio</th><th>último</th><th>referencia</th></tr>
    </thead>
    <tbody>
      {#each tabla as { e, ultimo, fecha: f } (e.id)}
        <tr class:elegida={e.id === ej?.id}>
          <td>
            <button class="nombre" onclick={() => (elegido = e.id)}>
              {e.nombre}{#if e.corporal}<span class="tenue mini">&nbsp;· total</span>{/if}
            </button>
          </td>
          <td>
            {#if ultimo != null}
              <span class="acento">{kg(Math.round(ultimo * 2) / 2)}</span>
              <div class="mini tenue">{f ? fecha(f) : ''}</div>
            {:else}<span class="tenue">—</span>{/if}
          </td>
          <td>
            <input
              class="ref"
              inputmode="decimal"
              placeholder="—"
              value={e.e1rmRef == null ? '' : kg(e.e1rmRef)}
              onchange={(ev) => guardarRef(e.id, ev.currentTarget.value)}
              onkeydown={(ev) => ev.key === 'Enter' && ev.currentTarget.blur()}
              aria-label="e1RM de referencia de {e.nombre}"
            />
          </td>
        </tr>
      {/each}
    </tbody>
  </table>
</section>

<section class="tarjeta pila bloque">
  <div class="fila">
    <h2 class="crece">e1RM{corporalTxt}</h2>
    <Desplegable compacto etiqueta="ejercicio" value={ej?.id} onchange={(e) => (elegido = e.currentTarget.value)}>
      {#each conRpe as e (e.id)}
        <option value={e.id}>{e.nombre}</option>
      {/each}
    </Desplegable>
  </div>

  {#if puntos.length}
    <div class="fila cifras">
      <div>
        <div class="mini tenue">última</div>
        <div class="grande acento num">{kg(Math.round(puntos.at(-1)!.e1rm * 2) / 2)}</div>
      </div>
      {#if puntos.length > 1}
        <div>
          <div class="mini tenue">contra la primera</div>
          <div class="num">{signo(puntos.at(-1)!.e1rm - puntos[0].e1rm)} kg</div>
        </div>
      {/if}
      {#if ej?.e1rmRef}
        <div>
          <div class="mini tenue">referencia</div>
          <div class="num">{kg(ej.e1rmRef)}</div>
        </div>
      {/if}
    </div>
    <LineaE1rm {puntos} referencia={ej?.e1rmRef ?? null} />
  {:else}
    <p class="chico tenue">
      Todavía no hay series registradas con RPE de este ejercicio.
      {#if ej?.e1rmRef}La referencia cargada es {kg(ej.e1rmRef)} kg.{/if}
    </p>
  {/if}

  {#each fatiga as f}
    <div class="tarjeta aviso chico">Señal de fatiga: {f}.</div>
  {/each}
</section>

{#if dv && (dv.top.n || dv.backoff.n)}
  <section class="tarjeta pila bloque">
    <h2>Prescrito contra hecho</h2>
    <p class="mini tenue">Promedio de las últimas 6 sesiones. Positivo: más duro (o más reps) de lo pedido.</p>
    <table class="chico num">
      <thead>
        <tr><th></th><th>RPE</th><th>reps</th><th>RPE vs. tabla</th></tr>
      </thead>
      <tbody>
        {#if dv.top.n}
          <tr><td>top</td><td>{signo(dv.top.rpe)}</td><td>{signo(dv.top.reps)}</td><td class="tenue">—</td></tr>
        {/if}
        {#if dv.backoff.n}
          <tr>
            <td>back-off</td><td>{signo(dv.backoff.rpe)}</td><td>{signo(dv.backoff.reps)}</td>
            <td class:alerta={(dv.backoff.contraTabla ?? 0) >= 1.5}>{signo(dv.backoff.contraTabla)}</td>
          </tr>
        {/if}
      </tbody>
    </table>
    {#if (dv.backoff.contraTabla ?? 0) >= 1.5}
      <p class="mini tenue">
        Las back-offs se sienten {signo(dv.backoff.contraTabla)} puntos de RPE más duras de lo que predice la
        tabla con el e1RM del día: fatiga acumulada dentro de la sesión, o el RPE técnico que se dispara en series
        largas.
      </p>
    {/if}
  </section>
{/if}

{#if historial.length && ej}
  <section class="pila bloque">
    <h3 class="tenue">Últimas veces</h3>
    {#each historial as { sesion, item } (sesion.id)}
      <div class="tarjeta chico">
        <div class="fila"><span class="crece">{fecha(sesion.inicio)} · {sesion.nombre}</span><span class="mini tenue">{item.prescripcion}</span></div>
        <div class="tenue">{item.series.filter((s) => s.hecho).map((s) => hecha(s.hecho!, ej.corporal, !!s.objetivo.segundos)).join(' · ')}</div>
      </div>
    {/each}
  </section>
{/if}

<section class="tarjeta pila bloque">
  <div class="fila">
    <h2 class="crece">Series por músculo</h2>
    <Desplegable compacto etiqueta="semana" bind:value={semana}>
      <option value={estaSemana}>esta semana</option>
      <option value={pasada}>la anterior</option>
    </Desplegable>
  </div>
  <p class="mini tenue">Conteo fraccional: 1 para el músculo objetivo, 0,5 para el que trabaja indirecto.</p>
  {#if filas.length}
    {#each filas as [m, v] (m)}
      <div class="vol chico">
        <span>{m}</span>
        <div class="barra"><div style="width:{(100 * v) / maxVol}%"></div></div>
        <span class="num">{kg(v)}</span>
      </div>
    {/each}
  {:else}
    <p class="chico tenue">Sin sesiones cerradas en esa semana.</p>
  {/if}
</section>

<style>
  .bloque {
    margin-top: var(--sp-4);
  }

  .cifras {
    gap: var(--sp-6);
    align-items: end;
  }

  .grande {
    font: var(--type-headline);
  }

  table {
    border-collapse: collapse;
    width: 100%;
  }

  th {
    color: var(--on-surface-variant);
    font: var(--type-label-s);
    text-align: right;
  }

  td {
    text-align: right;
    padding: var(--sp-1) 0;
  }

  td:first-child,
  th:first-child {
    text-align: left;
  }

  .e1rms td {
    vertical-align: middle;
    border-top: 1px solid var(--outline-variant);
  }

  .e1rms tr.elegida .nombre {
    color: var(--primary);
  }

  .nombre {
    padding: var(--sp-2) 0;
    text-align: left;
  }

  .ref {
    width: 5.5em;
    min-block-size: 2rem;
    text-align: right;
    padding: var(--sp-1) var(--sp-2);
    font: var(--type-body-m);
  }

  .alerta {
    color: var(--status-warn);
  }

  .vol {
    display: grid;
    grid-template-columns: 9.5em 1fr 3em;
    align-items: center;
    gap: var(--sp-2);
  }

  .vol .num {
    text-align: right;
  }
</style>
