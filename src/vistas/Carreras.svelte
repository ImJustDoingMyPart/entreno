<script lang="ts">
  import { app, plano, porId } from '../lib/estado.svelte';
  import { db, nuevoId, type Carrera, type Vuelta } from '../lib/db';
  import { evaluar, hoyStr } from '../lib/estres';
  import { aSegundos, fecha, kg, reloj, ritmo } from '../lib/formato';
  import { avisos as avisosChequeo } from '../lib/chequeo';
  import Paso from '../componentes/Paso.svelte';
  import { deshacerSaltoCarrera, ESCALONES, estadoRotacion, EXIGENTE, propuestas, saltearCarrera, type TipoRot } from '../lib/plancarrera';
  import { leerFit } from '../lib/reloj';

  const TIPOS: { id: Carrera['tipo']; nombre: string }[] = [
    { id: 'larga', nombre: 'larga' },
    { id: 'especifica', nombre: 'específica' },
    { id: 'facil', nombre: 'fácil' },
    { id: 'umbral', nombre: 'umbral' },
    { id: 'test', nombre: 'test 2.400 m' },
    { id: 'libre', nombre: 'libre' },
  ];
  // `calidad` solo aparece en carreras del plan anterior.
  const NOMBRES: Record<Carrera['tipo'], string> = { ...Object.fromEntries(TIPOS.map((t) => [t.id, t.nombre])), calidad: 'calidad' } as Record<Carrera['tipo'], string>;
  const exigente = (t: Carrera['tipo']) => t === 'especifica' || t === 'umbral' || t === 'test';
  const TRAMOS_INICIALES = { metros: ESCALONES[0].metros, reps: ESCALONES[0].meta, pausa: ESCALONES[0].pausa };

  const estado = $derived(evaluar(app.estres, app.sesiones));
  const chequeo = $derived(avisosChequeo(app.chequeos));
  const sinCalidad = $derived(estado.sinCalidad || chequeo.sinCalidad);

  let abierta = $state(false);
  const sinReloj = { fc: null as Carrera['fc'], vueltas: [] as Vuelta[], kmSinGps: null as number | null, tramos: null as Carrera['tramos'] };
  let f = $state({ fecha: hoyStr(), tipo: 'facil' as Carrera['tipo'], km: 5 as number | null, tiempo: '', intervalos: '', nota: '', rpe: null as number | null, ...sinReloj });
  const seg = $derived(aSegundos(f.tiempo));

  function elegirTipo(t: Carrera['tipo']) {
    f.tipo = t;
    if (t === 'test') f.km = 2.4;
    if (t === 'especifica' && !f.tramos) f.tramos = { ...TRAMOS_INICIALES };
  }

  async function guardar() {
    if (!f.km || seg == null) return;
    await db.carreras.add(
      plano({
        id: nuevoId(), fecha: f.fecha, tipo: f.tipo, distancia: f.km * 1000, tiempo: seg, intervalos: f.intervalos, nota: f.nota, rpe: f.rpe, fc: f.fc, vueltas: f.vueltas,
        tramos: f.tipo === 'especifica' ? f.tramos : null,
      }),
    );
    abierta = false;
    f = { ...f, tiempo: '', intervalos: '', nota: '', rpe: null, ...sinReloj };
  }

  // ─── Importar del reloj ───
  let archivo: HTMLInputElement | undefined = $state();
  let errorReloj = $state('');

  async function importar(e: Event) {
    const input = e.currentTarget as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    errorReloj = '';
    try {
      const r = await leerFit(new Uint8Array(await file.arrayBuffer()));
      const km = Math.round(r.distancia / 10) / 100;
      // Sin GPS (cinta) el reloj estima con el acelerómetro: manda el número de la cinta.
      f = { ...f, fecha: r.fecha, tiempo: reloj(r.tiempo), km: r.gps ? km : f.km, fc: r.fc, vueltas: r.vueltas, kmSinGps: r.gps ? null : km, tramos: f.tramos };
      abierta = true;
    } catch (err) {
      errorReloj = err instanceof Error ? err.message : String(err);
    }
  }

  // La vuelta de cierre de unos pocos metros (el reloj se para después del último km) no informa nada.
  const vueltasUtiles = (v: Vuelta[] | undefined) => (v ?? []).filter((x) => x.distancia >= 50);

  const tests = $derived(app.carreras.filter((c) => c.tipo === 'test').sort((a, b) => a.fecha.localeCompare(b.fecha)));
  const mejorTest = $derived(tests.length ? Math.min(...tests.map((t) => t.tiempo)) : null);
  let borrando = $state<string | null>(null);

  // ─── Rotación (Programa de running) ───
  const rot = $derived(
    estadoRotacion(app.carreras, app.saltosCarrera, {
      sinExigentePorGuardia: estado.sinCalidad,
      sinExigentePorAgujetas: chequeo.sinCalidad,
      noSeEntrena: estado.noSeEntrena,
    }),
  );
  const plan = $derived(propuestas(app.carreras, estado.sinCalidad));
  const iSugerida = $derived(rot.sugerida ? rot.cola.indexOf(rot.sugerida) : -1);

  function registrar(t: TipoRot) {
    const p = plan[t];
    f = { ...f, fecha: hoyStr(), tipo: p.tipo, km: p.km, intervalos: p.intervalos, tiempo: '', nota: '', rpe: null, ...sinReloj, tramos: p.tramos ? { ...p.tramos } : null };
    abierta = true;
  }
</script>

<header class="fila">
  <h1 class="crece">Correr</h1>
  <button class="btn plano" onclick={() => archivo?.click()}><i>upload_file</i>.fit</button>
  <button class="btn primario" onclick={() => (abierta = !abierta)}><i class="gira">add</i>Carrera</button>
  <input bind:this={archivo} type="file" hidden onchange={importar} />
</header>

{#if errorReloj}
  <div class="tarjeta aviso alto chico">{errorReloj}</div>
{/if}

{#each chequeo.avisos as a (a.texto)}
  <div class="tarjeta aviso {a.nivel} chico">{a.texto}</div>
{/each}

<section class="pila bloque">
  <div class="fila">
    <h3 class="crece tenue">Rotación</h3>
    <span class="mini tenue">{rot.enLaSemana}/2 esta semana</span>
  </div>
  {#if rot.ultimoSalto}
    <div class="fila mini tenue">
      <span class="crece">Salteaste {plan[rot.ultimoSalto.tipo].nombre.toLowerCase()}.</span>
      <button class="btn plano chico" onclick={() => deshacerSaltoCarrera(rot.ultimoSalto!, plano(app.saltosCarrera))}><i>undo</i>Deshacer</button>
    </div>
  {/if}
  {#each rot.cola as t, i (i)}
    {@const p = plan[t]}
    {@const abiertaTarjeta = i === 0 || i === iSugerida}
    <div class="tarjeta pila plan" class:foco={i === iSugerida} class:listo={!abiertaTarjeta}>
      <div class="fila">
        <span class="crece">
          {p.nombre}
          <span class="mini tenue">· {p.donde}</span>
        </span>
        {#if EXIGENTE[t] && rot.bloqueo && i < iSugerida}
          <span class="mini error">hoy no: {rot.bloqueo}</span>
        {:else if i === iSugerida}
          <span class="mini acento">toca hoy</span>
        {:else if i > 0}
          <span class="mini tenue">después</span>
        {/if}
      </div>
      {#if abiertaTarjeta}
        <div class="chico">{p.contenido}</div>
        <div class="mini tenue">{p.progresion}</div>
        <div class="fila">
          <button class="btn" class:primario={i === iSugerida} onclick={() => registrar(t)}><i class="gira">add</i>Registrar {p.nombre.toLowerCase()}</button>
          {#if i === 0}
            <button class="btn plano chico" onclick={() => saltearCarrera(t, plano(app.saltosCarrera))}><i>skip_next</i>Saltear</button>
          {/if}
        </div>
      {/if}
    </div>
  {/each}
</section>

{#if mejorTest}
  <section class="tarjeta fila bloque">
    <div class="crece">
      <div class="mini tenue">mejor 2.400 m</div>
      <div class="grande acento num">{reloj(mejorTest)}</div>
    </div>
    <div class="chico tenue num">{ritmo(2400, mejorTest)} · {tests.length} test{tests.length > 1 ? 's' : ''}</div>
  </section>
{/if}

{#if abierta}
  <section class="tarjeta foco pila bloque">
    <div class="tipos">
      {#each TIPOS as t (t.id)}
        <button class="chip" class:elegido={f.tipo === t.id} aria-pressed={f.tipo === t.id} onclick={() => elegirTipo(t.id)}>{#if f.tipo === t.id}<i>check</i>{/if}{t.nombre}</button>
      {/each}
    </div>
    {#if exigente(f.tipo) && sinCalidad}
      <div class="mini error">Hoy las sesiones exigentes estaban postergadas (guardia reciente o agujetas).</div>
    {/if}
    <div class="tres">
      <label class="campo">Fecha<input type="date" bind:value={f.fecha} /></label>
      <label class="campo">Km<input type="number" inputmode="decimal" step="0.1" bind:value={f.km} /></label>
      <label class="campo">Tiempo<input inputmode="numeric" placeholder="35:10" bind:value={f.tiempo} /></label>
    </div>
    {#if f.km && seg}<div class="chico tenue num">ritmo {ritmo(f.km * 1000, seg)}{f.fc ? ` · FC ${f.fc.media} media, ${f.fc.max} máx.` : ''}</div>{/if}
    {#if f.kmSinGps != null}
      <div class="mini tenue">El reloj midió {kg(f.kmSinGps)} km sin GPS, una estimación. Poné los de la cinta.</div>
    {/if}
    {#if vueltasUtiles(f.vueltas).length > 1}
      {@render tablaVueltas(f.vueltas)}
    {:else if !f.fc}
      <button class="btn plano chico" onclick={() => archivo?.click()}><i>watch</i>Completar desde el reloj (.fit)</button>
    {/if}
    {#if f.tipo === 'especifica' && f.tramos}
      <div class="tres">
        <label class="campo">Tramo (m)<input type="number" inputmode="numeric" step="200" bind:value={f.tramos.metros} /></label>
        <label class="campo">Salieron<input type="number" inputmode="numeric" bind:value={f.tramos.reps} /></label>
        <label class="campo">Pausa (s)<input type="number" inputmode="numeric" step="15" bind:value={f.tramos.pausa} /></label>
      </div>
      <div class="mini tenue">Cuántos tramos salieron a ritmo antes de que uno costara RPE 9. Con eso se decide el escalón siguiente.</div>
    {/if}
    {#if f.tipo === 'especifica' || f.tipo === 'umbral'}
      <label class="campo">Intervalos<input placeholder={f.tipo === 'umbral' ? '2 × 8 min @ RPE 7' : '400 m a 5:50/km, 2:00 de pausa'} bind:value={f.intervalos} /></label>
    {/if}
    <div class="rpe">
      <Paso bind:valor={f.rpe} paso={1} min={0} max={10} etiqueta="RPE de la sesión (0–10)" opcional formato={String} />
      <span class="mini tenue">Qué tan dura fue la carrera entera, de 0 (reposo) a 10 (lo máximo). Opcional.</span>
    </div>
    <label class="campo">Nota<input bind:value={f.nota} /></label>
    <div class="fila">
      <button class="btn primario" disabled={!f.km || seg == null} onclick={guardar}><i>check</i>Guardar</button>
      <button class="btn plano" onclick={() => (abierta = false)}><i>close</i>Cancelar</button>
    </div>
  </section>
{/if}

<section class="pila bloque">
  {#each app.carreras as c (c.id)}
    <div class="tarjeta chico carrera">
      <div class="fila">
        <span class="insignia" class:fuerte={exigente(c.tipo) || c.tipo === 'calidad'}>{NOMBRES[c.tipo]}</span>
        <span class="crece tenue">{fecha(c.fecha)}</span>
        <span class="num">{kg(c.distancia / 1000)} km · {reloj(c.tiempo)}</span>
      </div>
      <div class="fila tenue">
        <span class="crece">{[c.rpe != null ? `RPE ${c.rpe}` : '', c.fc ? `FC ${c.fc.media}/${c.fc.max}` : '', c.tramos ? `${c.tramos.reps} × ${c.tramos.metros} m` : '', c.intervalos, c.nota].filter(Boolean).join(' · ')}</span>
        <span class="num">{ritmo(c.distancia, c.tiempo)}</span>
        {#if borrando === c.id}
          <button class="btn peligro chico" onclick={() => db.carreras.delete(c.id)}><i>delete</i>Borrar</button>
        {:else}
          <button class="icon-btn chico" onclick={() => (borrando = c.id)} aria-label="borrar"><i>delete</i></button>
        {/if}
      </div>
      {#if vueltasUtiles(c.vueltas).length > 1}
        <details>
          <summary class="mini tenue">vueltas</summary>
          {@render tablaVueltas(c.vueltas)}
        </details>
      {/if}
    </div>
  {:else}
    <p class="chico tenue">Sin carreras registradas.</p>
  {/each}
</section>

{#snippet tablaVueltas(vueltas: Vuelta[] | undefined)}
  <div class="vueltas mini num">
    {#each vueltasUtiles(vueltas) as v, i (i)}
      <span class="tenue">{i + 1}</span>
      <span>{kg(v.distancia / 1000)} km</span>
      <span>{ritmo(v.distancia, v.tiempo)}</span>
      <span>{v.fc ?? '—'}</span>
    {/each}
  </div>
{/snippet}

<style>
  header {
    min-height: var(--sp-16);
    margin-bottom: var(--sp-2);
  }

  .bloque {
    margin-top: var(--sp-3);
  }

  .grande {
    font: var(--type-headline);
  }

  .plan.listo {
    opacity: var(--a-soft);
  }

  .tipos {
    display: flex;
    flex-wrap: wrap;
    gap: var(--sp-2);
  }

  .rpe {
    display: grid;
    grid-template-columns: 12.5rem 1fr;
    gap: var(--sp-3);
    align-items: center;
  }

  .tres {
    display: grid;
    grid-template-columns: 1.4fr 1fr 1fr;
    gap: var(--sp-2);
  }

  .vueltas {
    display: grid;
    grid-template-columns: auto 1fr 1fr auto;
    gap: var(--sp-hair) var(--sp-3);
    padding-top: var(--sp-1);
  }

  .carrera {
    display: grid;
    gap: var(--sp-hair);
  }

  summary {
    cursor: pointer;
  }
</style>
