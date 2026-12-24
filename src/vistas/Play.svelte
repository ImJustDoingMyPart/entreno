<script lang="ts">
  import { onMount, untrack } from 'svelte';
  import { app, calentadas, plano, porId, sesionEnCurso } from '../lib/estado.svelte';
  import { orden, recalcular, type Paso as PasoT } from '../lib/sesion';
  import { db, type Ejercicio, type Sesion } from '../lib/db';
  import { vezAnterior, e1rmDeSerie } from '../lib/calculos';
  import { rpeEsperado } from '../lib/rpe';
  import { interpretar, rol } from '../lib/prescripcion';
  import { carga, hecha, kg, objetivo, reloj } from '../lib/formato';
  import { mantenerPantalla, pitar, prepararAudio, vibrar } from '../lib/dispositivo';
  import { calentamientoAntes } from '../lib/calentamiento';
  import { sugerir } from '../lib/sugerencia';
  import { referencia, tieneCinturon } from '../lib/variantes';
  import Paso from '../componentes/Paso.svelte';
  import { pedirPermisoAvisos, retirar } from '../lib/aviso';

  const sesion = $derived(sesionEnCurso());
  const ejercicios = $derived(porId.ejercicios);
  const pasos = $derived(sesion ? orden(sesion) : []);

  const serieDe = (s: Sesion, p: PasoT) => s.items[p.item].series[p.serie];
  const pendiente = $derived(
    sesion ? pasos.findIndex((p) => !serieDe(sesion, p).hecho && !serieDe(sesion, p).saltada) : -1,
  );

  let cursor = $state<number | null>(null);
  const actual = $derived(cursor ?? (pendiente >= 0 ? pendiente : null));
  const paso = $derived(actual != null ? pasos[actual] : null);
  const item = $derived(sesion && paso ? sesion.items[paso.item] : null);
  const serie = $derived(sesion && paso ? serieDe(sesion, paso) : null);
  const ej = $derived(item ? (ejercicios.get(item.ejercicioId) ?? null) : null);
  /** La combinación de la serie actual: la suya, o la del ítem. */
  const suya = $derived((serie?.ejercicioId && ejercicios.get(serie.ejercicioId)) || ej);
  const presc = $derived(item ? interpretar(item.prescripcion) : null);
  const grupoActual = $derived(presc?.ok && serie ? presc.valor.grupos[serie.grupo] : null);

  // ─── Etiqueta de la serie: top, back-off 2/3, myo, drop ───
  const etiqueta = $derived.by(() => {
    if (!item || !serie || !presc?.ok || !paso) return '';
    if (serie.tipo) return serie.tipo === 'myo' ? 'myo-rep' : 'drop';
    const r = rol(presc.valor, serie.grupo);
    const delGrupo = item.series.filter((s) => s.grupo === serie.grupo && !s.tipo);
    const n = delGrupo.indexOf(serie) + 1;
    const nombre = r === 'series' ? 'serie' : r;
    return delGrupo.length > 1 ? `${nombre} ${n}/${delGrupo.length}` : nombre;
  });

  // ─── La vez anterior: las series del mismo grupo ───
  const anterior = $derived(suya && sesion && item ? vezAnterior(suya.id, app.sesiones, { plantillaId: sesion.plantillaId, slotId: item.slotId }, sesion.id) : null);
  const anteriorGrupo = $derived(
    anterior && serie ? anterior.item.series.filter((s) => s.grupo === serie.grupo && s.hecho && !s.tipo) : [],
  );

  // ─── Sugerencia de la serie pendiente: la cuenta está en lib/sugerencia.ts ───
  const sugerencia = $derived.by(() => {
    if (!sesion || !item || !serie || !ej || !presc?.ok || serie.hecho || serie.tipo) return null;
    return sugerir({
      ej: suya!,
      referencia: referencia(suya!, ejercicios),
      slotId: item.slotId,
      prescripcion: item.prescripcion,
      grupo: serie.grupo,
      g: presc.valor.grupos[serie.grupo],
      hoy: item.series.filter((s) => s.ejercicioId === serie.ejercicioId),
      sesionId: sesion.id,
      sesiones: app.sesiones,
      pesoCorporal: sesion.pesoCorporal ?? app.ajustes.pesoCorporal,
      incremento: app.ajustes.incremento,
    });
  });

  // ─── Calentamiento: antes del top de un ejercicio con barra, si todavía no se hizo ninguna serie ───
  const conCinto = $derived(!!suya && tieneCinturon(suya.variantes));
  const calent = $derived(ej && item && serie ? calentamientoAntes(ej, item, serie, app.ajustes, suya ?? ej) : []);
  // Cuántas de calentamiento se tildaron, por ítem: vive en estado.svelte.ts para que la notificación
  // sepa cuál sigue. No se guarda: no es un hecho del entrenamiento.
  function tildar(i: number) {
    if (!item) return;
    const n = calentadas[item.slotId] ?? 0;
    calentadas[item.slotId] = n === i + 1 ? i : i + 1;
  }

  // ─── Entradas ───
  let peso = $state<number | null>(null);
  let reps = $state<number | null>(null);
  let rpe = $state<number | null>(null);

  function cargarEntradas() {
    if (!item || !serie || !ej) return;
    if (serie.hecho) {
      ({ peso, reps, rpe } = serie.hecho);
      return;
    }
    const o = serie.objetivo;
    const idx = item.series.filter((s) => s.grupo === serie.grupo && !s.tipo).indexOf(serie);
    const previaHoy = item.series.slice(0, item.series.indexOf(serie)).findLast((s) => s.hecho)?.hecho;
    peso = o.peso ?? (serie.tipo ? previaHoy?.peso : null) ?? anteriorGrupo[idx]?.hecho?.peso ?? previaHoy?.peso ?? (ej.corporal ? 0 : null);
    reps = sugerencia?.reps ?? (o.reps ? (o.alMenos ? o.reps.min : o.reps.max) : o.tiempo ? null : (anteriorGrupo[idx]?.hecho?.reps ?? 10));
    rpe = o.rpe ? o.rpe.min : rpeSugerido(idx);
  }

  /**
   * Sin RPE pedido (back-off por %), en básicos y secundarios el RPE igual se registra: es el dato
   * que muestra si las back-offs pesan más de lo que dicen los porcentajes. Arranca en el de la vez
   * anterior en esa serie o, si no hay, en el que predice la tabla con el e1RM del día. Las dos con piso
   * en 7: con descansos cortos una back-off nunca se siente tan liviana como dice la tabla (casi siempre
   * 5), y en el historial quedaron guardados los 5 del default viejo.
   */
  function rpeSugerido(idx: number): number | null {
    if (!ej || !item || !serie || ej.nivel === 'accesorio' || serie.tipo) return null;
    const previo = anteriorGrupo[idx]?.hecho?.rpe;
    if (previo != null) return Math.max(7, previo);
    const bw = sesion?.pesoCorporal ?? app.ajustes.pesoCorporal;
    const e1Dia = Math.max(0, ...item.series.filter((s) => s.grupo === 0 && s.ejercicioId === serie.ejercicioId).map((s) => e1rmDeSerie(s, ej, bw) ?? 0));
    if (!e1Dia || peso == null || reps == null) return null;
    return Math.max(7, rpeEsperado(ej.corporal ? bw + peso : peso, reps, e1Dia));
  }

  $effect(() => {
    // Se recargan al cambiar de serie, no cada vez que cambia algo de la sesión.
    void actual;
    void sesion?.id;
    untrack(cargarEntradas);
  });

  const e1rmPrevisto = $derived.by(() => {
    if (!ej || !serie || peso == null || reps == null || rpe == null) return null;
    return e1rmDeSerie({ ...serie, hecho: { peso, reps, rpe, ts: 0 } }, ej, sesion?.pesoCorporal ?? app.ajustes.pesoCorporal);
  });

  // ─── Temporizador de descanso ───
  let descanso = $state<{ fin: number; total: number; avisado: boolean; motivo: string } | null>(null);
  let ahora = $state(Date.now());

  onMount(() => {
    const t = setInterval(() => (ahora = Date.now()), 250);
    const soltar = mantenerPantalla();
    return () => {
      clearInterval(t);
      soltar();
    };
  });

  $effect(() => {
    if (descanso && !descanso.avisado && ahora >= descanso.fin) {
      descanso.avisado = true;
      if (app.ajustes.sonido) pitar();
      if (app.ajustes.vibracion) vibrar();
    }
  });

  // ─── AMRAP con tiempo: cuenta regresiva propia. No se guarda: lo que queda es el total de repeticiones ───
  let cuenta = $state<{ fin: number; avisado: boolean } | null>(null);
  $effect(() => {
    void actual;
    cuenta = null;
  });
  $effect(() => {
    if (cuenta && !cuenta.avisado && ahora >= cuenta.fin) {
      cuenta.avisado = true;
      if (app.ajustes.sonido) pitar();
      if (app.ajustes.vibracion) vibrar();
    }
  });
  function arrancarCuenta(seg: number) {
    prepararAudio();
    descanso = null;
    cuenta = { fin: Date.now() + seg * 1000, avisado: false };
  }

  function bloque(s: Sesion, i: number): number[] {
    let a = i;
    while (a > 0 && s.items[a].superserie) a--;
    let b = i;
    while (s.items[b + 1]?.superserie) b++;
    return Array.from({ length: b - a + 1 }, (_, k) => a + k);
  }

  function segundosDescanso(s: Sesion, de: PasoT, a: PasoT | undefined): { seg: number; motivo: string } {
    const d = app.ajustes.descanso;
    // Una miniserie o una bajada sigue casi sin pausa: lo justo para respirar o sacarse el cinto.
    if (a && serieDe(s, a).tipo) return { seg: 20, motivo: serieDe(s, a).tipo === 'myo' ? 'pausa de myo-reps' : 'bajada: sacá peso y seguí' };
    const b = bloque(s, de.item);
    if (a && a.item !== de.item && b.includes(a.item) && a.item > de.item) return { seg: d.superserie, motivo: 'al otro ejercicio de la superserie' };
    // Fin de ronda de una superserie o serie suelta: el descanso del ejercicio más exigente del bloque.
    const niveles = b.map((i) => ejercicios.get(s.items[i].ejercicioId)?.nivel ?? 'accesorio');
    const seg = Math.max(...niveles.map((n) => d[n]));
    // Al pasar a otro ejercicio hay que desarmar y mover la barra: nunca menos que el tiempo de cambio.
    if (a && !b.includes(a.item)) return { seg: Math.max(seg, d.cambio), motivo: 'cambio de ejercicio' };
    return { seg, motivo: 'descanso' };
  }

  // ─── Acciones ───
  async function guardar(s: Sesion) {
    await db.sesiones.put(plano(s));
  }

  async function hecho() {
    const s = sesion;
    const de = paso;
    const x = serie;
    if (!s || !de || !x || !ej || reps == null) return;
    prepararAudio();
    if (app.ajustes.aviso) void pedirPermisoAvisos();
    const yaEstaba = !!x.hecho;
    x.hecho = { peso, reps, rpe, ts: Date.now() };
    x.saltada = false;
    recalcular(s, de.item, ej, app.sesiones, app.ajustes, ejercicios);
    cursor = null;
    const todos = orden(s);
    await guardar(s);
    if (yaEstaba) return;
    const siguiente = todos.find((p) => !serieDe(s, p).hecho && !serieDe(s, p).saltada);
    if (!siguiente) return;
    const { seg, motivo } = segundosDescanso(s, de, siguiente);
    descanso = { fin: Date.now() + seg * 1000, total: seg, avisado: false, motivo };
  }

  async function saltar() {
    const s = sesion;
    if (!s || !serie) return;
    serie.saltada = true;
    cursor = null;
    await guardar(s);
  }

  async function deshacer() {
    const s = sesion;
    if (!s || !serie || !paso || !ej) return;
    serie.hecho = null;
    serie.saltada = false;
    recalcular(s, paso.item, ej, app.sesiones, app.ajustes, ejercicios);
    await guardar(s);
  }

  let cerrando = $state(false);
  let descartando = $state(false);
  const sinRegistrar = $derived(sesion ? pasos.filter((p) => !serieDe(sesion, p).hecho).length : 0);

  // Ojo: `sesion` es derivada de "la que no tiene fin". Cada acción la toma una vez en una constante,
  // porque al cerrarla, la siguiente lectura ya devuelve null.
  async function terminar() {
    const s = sesion;
    if (!s) return;
    s.fin = Date.now();
    await guardar(s);
    retirar();
    app.vista = 'hoy';
  }

  async function descartar() {
    const s = sesion;
    if (!s) return;
    await db.sesiones.delete(s.id);
    retirar();
    app.vista = 'hoy';
  }

  // ─── Peso corporal del día (solo si hay corporales) ───
  const hayCorporales = $derived(!!sesion?.items.some((i) => ejercicios.get(i.ejercicioId)?.corporal));
  let pc = $state<number | null>(null);
  $effect(() => {
    pc = sesion?.pesoCorporal ?? app.ajustes.pesoCorporal;
  });
  async function cambiarPC(v: number | null) {
    const s = sesion;
    if (!s || v == null) return;
    s.pesoCorporal = v;
    s.items.forEach((it, i) => {
      const e = ejercicios.get(it.ejercicioId);
      if (e?.corporal) recalcular(s, i, e, app.sesiones, app.ajustes, ejercicios);
    });
    await guardar(s);
  }

  const hechas = $derived(sesion ? pasos.filter((p) => serieDe(sesion, p).hecho).length : 0);
  const nombreDe = (e: Ejercicio | undefined) => e?.nombre ?? '¿ejercicio borrado?';
</script>

{#if !sesion}
  <p class="tenue">No hay ninguna sesión en curso.</p>
  <button class="btn" onclick={() => (app.vista = 'hoy')}><i>today</i>Ir a Hoy</button>
{:else}
  <header class="fila">
    <button class="icon-btn" onclick={() => (app.vista = 'hoy')} aria-label="Salir del play"><i>arrow_back</i></button>
    <div class="crece">
      <h2>{sesion.nombre}</h2>
      <div class="mini tenue num">{reloj((ahora - sesion.inicio) / 1000)} · {hechas}/{pasos.length} series</div>
    </div>
    <button class="btn" onclick={() => (cerrando = true)}><i>flag</i>Terminar</button>
  </header>
  <div class="barra"><div style="width:{pasos.length ? (100 * hechas) / pasos.length : 0}%"></div></div>

  {#if cerrando}
    <div class="tarjeta aviso pila confirmar">
      {#if sinRegistrar}
        <span>Quedan {sinRegistrar} series sin registrar. Se guardan como no registradas.</span>
      {:else}
        <span>Sesión completa.</span>
      {/if}
      <div class="fila">
        <button class="btn primario" onclick={terminar}><i>check</i>Cerrar sesión</button>
        <button class="btn plano" onclick={() => (cerrando = false)}><i>arrow_back</i>Seguir</button>
        <span class="crece"></span>
        {#if descartando}
          <button class="btn peligro" onclick={descartar}><i>delete</i>Sí, borrarla</button>
        {:else}
          <button class="btn plano peligro chico" onclick={() => (descartando = true)}><i>delete</i>Descartar</button>
        {/if}
      </div>
    </div>
  {/if}

  {#if descanso}
    {@const resta = (descanso.fin - ahora) / 1000}
    <section class="tarjeta foco descanso pila">
      <div class="mini tenue">{descanso.motivo}</div>
      <div class="tiempo num" class:pasado={resta < 0}>{resta < 0 ? '+' : ''}{reloj(Math.abs(resta))}</div>
      <div class="barra"><div style="width:{Math.max(0, Math.min(100, (100 * resta) / descanso.total))}%"></div></div>
      <div class="fila">
        <button class="btn" onclick={() => descanso && (descanso.fin -= 15000)}><i>remove</i>15 s</button>
        <button class="btn" onclick={() => descanso && ((descanso.fin += 30000), (descanso.total += 30), (descanso.avisado = false))}><i class="gira">add</i>30 s</button>
        <span class="crece"></span>
        <button class="btn primario" onclick={() => (descanso = null)}><i>check</i>Listo</button>
      </div>
    </section>
  {/if}

  {#if serie && ej && item}
    <section class="tarjeta actual pila" class:foco={!descanso}>
      <div class="fila">
        <div class="crece">
          <div class="mini tenue">{etiqueta}{item.superserie || sesion.items[paso!.item + 1]?.superserie ? ' · superserie' : ''}</div>
          <h1>{suya?.nombre ?? ej.nombre}</h1>
        </div>
        <span class="insignia {ej.nivel}">{ej.nivel === 'basico' ? 'básico' : ej.nivel}</span>
      </div>

      <div class="objetivo">
        <span class="tenue chico">objetivo</span>
        <span class="acento">{objetivo(serie.objetivo, ej.corporal)}</span>
      </div>

      {#if grupoActual?.extra?.tipo === 'cluster' || (presc?.ok && presc.valor.nota)}
        <div class="chico tenue">
          {#if grupoActual?.extra?.tipo === 'cluster'}cluster: {grupoActual.extra.pausa} s de pausa dentro de la serie{/if}{#if presc?.ok && presc.valor.nota}{grupoActual?.extra?.tipo === 'cluster' ? ', ' : ''}{presc.valor.nota}{/if}
        </div>
      {/if}

      {#if serie.objetivo.tiempo && !serie.hecho}
        {#if cuenta}
          {@const resta = (cuenta.fin - ahora) / 1000}
          <div class="cuenta pila">
            <div class="tiempo num" class:pasado={resta <= 0}>{reloj(Math.max(0, resta))}</div>
            {#if resta > 0}
              <button class="btn plano chico" onclick={() => (cuenta = null)}><i>close</i>Cancelar</button>
            {:else}
              <span class="chico">Tiempo. Cargá el total de repeticiones.</span>
            {/if}
          </div>
        {:else}
          <button class="btn primario" onclick={() => arrancarCuenta(serie!.objetivo.tiempo!)}><i>play_arrow</i>Arrancar {reloj(serie.objetivo.tiempo)}</button>
        {/if}
      {/if}

      {#if sugerencia}
        <div class="sugerencia chico">
          <span class="tenue">sugerencia</span>
          {#if sugerencia.peso != null || sugerencia.reps != null}
            <span class="num">{sugerencia.peso != null ? carga(sugerencia.peso, ej.corporal) : ''}{sugerencia.peso != null && sugerencia.reps != null ? ' × ' : ''}{sugerencia.reps ?? ''}</span>
          {/if}
          <span class="mini tenue">{sugerencia.motivo}</span>
        </div>
      {/if}

      {#if calent.length}
        {@const n = calentadas[item.slotId] ?? 0}
        <div class="calentamiento pila">
          <span class="tenue chico">calentamiento{conCinto && !calent.some((c) => c.cinto) ? ' · cinturón en la primera de trabajo' : ''}</span>
          <div class="series">
            {#each calent as c, i}
              <button class="serie chico num" class:hecha={i < n} class:cinto={c.cinto} onclick={() => tildar(i)}>
                {c.porLado ? kg(c.peso) : 'barra'} × {c.reps}{#if c.porLado}{' '}<span class="mini tenue">· {c.porLado}×{kg(app.ajustes.discoCalentamiento)}/lado</span>{/if}{#if c.cinto}{' '}<span class="mini">· cinturón</span>{/if}
              </button>
            {/each}
          </div>
        </div>
      {/if}

      {#if anteriorGrupo.length}
        <div class="chico tenue">
          la vez anterior: {anteriorGrupo.map((s) => hecha(s.hecho!, ej.corporal, !!s.objetivo.segundos)).join(' · ')}
        </div>
      {/if}

      <div class="entradas" class:sin-rpe={ej.nivel === 'accesorio' && rpe == null}>
        <Paso
          bind:valor={peso}
          paso={app.ajustes.incremento}
          min={ej.corporal ? -200 : 0}
          etiqueta={ej.corporal ? 'lastre' : 'kg'}
          formato={(n) => (ej.corporal ? (n > 0 ? '+' : '') + kg(n) : kg(n))}
        />
        <Paso bind:valor={reps} paso={serie.objetivo.segundos ? 5 : 1} min={0} etiqueta={serie.objetivo.segundos ? 'segundos' : serie.objetivo.tiempo ? 'reps totales' : 'reps'} />
        <Paso bind:valor={rpe} paso={0.5} min={5} max={10} inicio={7} etiqueta="RPE" opcional />
      </div>

      {#if e1rmPrevisto}
        <div class="mini tenue num">e1RM de esta serie: {kg(Math.round(e1rmPrevisto * 2) / 2)} kg{ej.corporal ? ' (total)' : ''}</div>
      {/if}

      <div class="fila acciones">
        {#if serie.hecho}
          <button class="btn plano chico" onclick={deshacer}><i>undo</i>Deshacer</button>
        {:else}
          <button class="btn plano chico" onclick={saltar}><i>skip_next</i>Saltar</button>
        {/if}
        <button class="btn primario crece grande" onclick={hecho} disabled={reps == null}>
          <i>check</i>{serie.hecho ? 'Corregir' : 'Hecho'}
        </button>
      </div>
    </section>
  {:else if !cerrando}
    <section class="tarjeta foco pila">
      <h2>Listo por hoy.</h2>
      <button class="btn primario grande" onclick={() => (cerrando = true)}><i>flag</i>Terminar sesión</button>
    </section>
  {/if}

  {#if hayCorporales}
    <div class="tarjeta fila chico pc">
      <span class="crece tenue">Peso corporal de hoy (para dominadas y fondos)</span>
      <div class="pc-paso">
        <Paso bind:valor={pc} paso={0.5} min={30} etiqueta="kg" />
      </div>
      <button class="btn chico" disabled={pc === sesion.pesoCorporal} onclick={() => cambiarPC(pc)}><i>check</i>Usar</button>
    </div>
  {/if}

  <section class="pila lista">
    {#each sesion.items as it, i (it.slotId)}
      {@const e = ejercicios.get(it.ejercicioId)}
      <div class="tarjeta" class:super={it.superserie}>
        <div class="fila chico">
          <span class="crece">{nombreDe(e)}</span>
          <span class="tenue mini">{it.prescripcion}</span>
        </div>
        <div class="series">
          {#each it.series as s, j}
            {@const k = pasos.findIndex((p) => p.item === i && p.serie === j)}
            <button
              class="serie chico num"
              class:hecha={!!s.hecho}
              class:saltada={s.saltada}
              class:actual={k === actual}
              onclick={() => ((cursor = k), (descanso = null))}
            >
              {s.hecho ? hecha(s.hecho, !!e?.corporal, !!s.objetivo.segundos) : s.objetivo.peso != null ? carga(s.objetivo.peso, !!e?.corporal) : '·'}
            </button>
          {/each}
        </div>
      </div>
    {/each}
  </section>
{/if}

<style>
  header {
    min-height: var(--sp-16);
    margin-bottom: var(--sp-2);
  }

  .confirmar,
  .descanso,
  .actual {
    margin-top: var(--sp-4);
  }

  .descanso {
    text-align: center;
    justify-items: center;
  }

  .descanso .barra,
  .descanso .fila {
    width: 100%;
  }

  .tiempo {
    font: var(--type-display);
    color: var(--on-surface);
  }

  .cuenta {
    justify-items: center;
    text-align: center;
  }

  .tiempo.pasado {
    color: var(--status-warn);
  }

  .actual {
    gap: var(--sp-3);
  }

  .confirmar .fila {
    flex-wrap: wrap;
  }

  .objetivo {
    display: grid;
    gap: var(--sp-hair);
  }

  .objetivo .acento {
    font: var(--type-headline-s);
  }

  .sugerencia {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    gap: var(--sp-hair) var(--sp-2);
    padding: var(--sp-2) var(--sp-3);
    border-radius: var(--r-m);
    background: var(--surface-container-highest);
  }

  .entradas {
    display: grid;
    grid-template-columns: 1.3fr 1fr 1fr;
    gap: var(--sp-2);
  }

  .acciones {
    margin-top: var(--sp-1);
  }

  .pc {
    margin-top: var(--sp-3);
  }

  .pc-paso {
    width: 11rem;
  }

  .lista {
    margin-top: var(--sp-4);
  }

  .lista .tarjeta.super {
    margin-top: calc(-1 * var(--sp-1));
    box-shadow: inset 2px 0 0 var(--primary);
  }

  .series {
    display: flex;
    flex-wrap: wrap;
    gap: var(--sp-1);
    margin-top: var(--sp-2);
  }

  /* Cada serie es un chip: tonal si está hecha, con borde primario la que toca. */
  .serie {
    block-size: 2rem;
    padding: 0 var(--sp-3);
    border-radius: var(--r-m);
    box-shadow: inset 0 0 0 1px var(--outline-variant);
    color: var(--on-surface-variant);
  }

  .serie::after {
    content: '';
    position: absolute;
    inset: 0;
    background: currentColor;
    opacity: 0;
    transition: opacity var(--dur-s) var(--ease);
  }

  .serie:hover::after {
    opacity: var(--a-hover);
  }

  .serie:active::after {
    opacity: var(--a-press);
  }

  .serie.hecha {
    box-shadow: none;
    background: var(--secondary-container);
    color: var(--on-secondary-container);
  }

  .serie.saltada {
    text-decoration: line-through;
    opacity: var(--a-faded);
  }

  .calentamiento {
    gap: var(--sp-1);
  }

  .calentamiento .series {
    margin-top: 0;
  }

  .serie.cinto {
    box-shadow: inset 0 0 0 1px var(--tertiary);
  }

  .serie.actual {
    box-shadow: inset 0 0 0 2px var(--primary);
    color: var(--on-surface);
  }

  @media (max-width: 380px) {
    .entradas {
      grid-template-columns: 1fr 1fr;
    }
  }
</style>
