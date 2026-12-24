<script lang="ts">
  import { app, plano, porId, programaActivo, sesionEnCurso } from '../lib/estado.svelte';
  import { armarSesion, combinacionesNuevas, deshacerSalto, saltear, siguientePlantilla, sinOpcionales, ultimoPaso } from '../lib/sesion';
  import { evaluar, hoyStr } from '../lib/estres';
  import { cerradas, vezAnterior } from '../lib/calculos';
  import { db } from '../lib/db';
  import { carga, fecha, hecha } from '../lib/formato';
  import { interpretar, rol } from '../lib/prescripcion';
  import { avisos as avisosChequeo, toca } from '../lib/chequeo';
  import Chequeo from '../componentes/Chequeo.svelte';
  import Desplegable from '../componentes/Desplegable.svelte';
  import { estadoRotacion, propuestas } from '../lib/plancarrera';

  const programa = $derived(programaActivo());
  const sugerida = $derived(programa ? siguientePlantilla(programa, app.sesiones, app.saltos) : null);
  let elegidaId = $state<string | null>(null);
  const plantilla = $derived(programa?.plantillas.find((p) => p.id === elegidaId) ?? sugerida);
  // El salto más reciente, si es lo último que corrió la rotación: se puede deshacer.
  const salto = $derived(programa ? ultimoPaso(programa, app.sesiones, app.saltos)?.salto ?? null : null);
  const salteada = $derived(salto && programa?.plantillas.find((p) => p.id === salto.plantillaId));

  let conOpcionales = $state(true);
  const tieneOpcionales = $derived(!!plantilla?.slots.some((s) => s.opcional));
  const plantillaHoy = $derived(plantilla && !conOpcionales ? sinOpcionales(plantilla) : plantilla);

  async function saltearDia() {
    if (!programa || !plantilla) return;
    await saltear(programa, plantilla, plano(app.saltos));
    elegidaId = null;
  }
  const estado = $derived(evaluar(app.estres, app.sesiones));
  const preguntar = $derived(toca(app.chequeos, app.sesiones, app.carreras));
  const chequeo = $derived(avisosChequeo(app.chequeos));
  const avisos = $derived([...estado.avisos, ...chequeo.avisos]);
  const carrera = $derived.by(() => {
    const s = estadoRotacion(app.carreras, app.saltosCarrera, {
      sinExigentePorGuardia: estado.sinCalidad,
      sinExigentePorAgujetas: chequeo.sinCalidad,
      noSeEntrena: estado.noSeEntrena,
    });
    return s.sugerida ? propuestas(app.carreras, estado.sinCalidad)[s.sugerida] : null;
  });
  const ejercicios = $derived(porId.ejercicios);

  // La vista previa se arma con la misma función que el play, sin guardarla.
  const previa = $derived(
    programa && plantillaHoy
      ? armarSesion(programa, plantillaHoy, ejercicios, app.sesiones, app.ajustes, estado.recortarBackoff)
      : null,
  );

  async function empezar() {
    if (!previa || !plantillaHoy || sesionEnCurso()) return;
    await db.ejercicios.bulkPut(plano(combinacionesNuevas(plantillaHoy, ejercicios)));
    await db.sesiones.add(plano({ ...previa, inicio: Date.now() }));
    app.vista = 'play';
  }

  // Día estresante
  let marcando = $state(false);
  let dia = $state({ fecha: hoyStr(), horas: 24, sueno: null as number | null, nota: '' });
  async function guardarDia() {
    await db.estres.put(plano(dia));
    marcando = false;
  }

  const recientes = $derived(cerradas(app.sesiones).slice(0, 6));

  function resumenItem(i: number) {
    const it = previa!.items[i];
    const ej = ejercicios.get(it.ejercicioId)!;
    const r = interpretar(it.prescripcion);
    const grupos = r.ok ? r.valor.grupos.length : 1;
    const porGrupo = Array.from({ length: grupos }, (_, g) => it.series.filter((s) => s.grupo === g && !s.tipo));
    return { ej, porGrupo, r };
  }
</script>

<header class="pila">
  <div class="fila">
    <h1 class="crece">Hoy <span class="tenue chico">{fecha(Date.now())}</span></h1>
    <button class="btn plano chico" onclick={() => (marcando = !marcando)}><i>bedtime</i>Día estresante</button>
  </div>

  {#if marcando}
    <div class="tarjeta pila">
      <p class="chico tenue" style="margin:0">
        Horas de estrés sostenido (guardia: 20 o más; jornada larga: 10 a 20). El sueño es opcional.
      </p>
      <div class="dia">
        <label class="campo">Fecha<input type="date" bind:value={dia.fecha} /></label>
        <label class="campo">Horas<input type="number" inputmode="numeric" bind:value={dia.horas} /></label>
        <label class="campo">Sueño (h)<input type="number" inputmode="decimal" bind:value={dia.sueno} /></label>
      </div>
      <div class="fila">
        <button class="btn primario" onclick={guardarDia}><i>check</i>Guardar</button>
        <button class="btn plano" onclick={() => (marcando = false)}><i>close</i>Cancelar</button>
      </div>
    </div>
  {/if}

  {#if preguntar}<Chequeo />{/if}

  {#each avisos as a (a.texto)}
    <div class="tarjeta aviso {a.nivel} chico">{a.texto}</div>
  {/each}

  {#if carrera}
    <button class="tarjeta correr" onclick={() => (app.vista = 'carreras')}>
      <i class="acento">directions_run</i>
      <div class="crece">
        <div class="mini tenue">correr · si hoy hay hueco</div>
        <div><span class="acento">{carrera.nombre}</span> <span class="chico">· {carrera.contenido}</span></div>
      </div>
    </button>
  {/if}
</header>

{#if !programa || !plantilla}
  <p class="tenue">No hay programa activo. Armalo en Programa.</p>
{:else}
  <section class="tarjeta foco proxima pila">
    <div class="fila">
      <div class="crece">
        <div class="mini tenue">{programa.nombre}</div>
        <h2>{plantilla.nombre}</h2>
      </div>
      <Desplegable compacto etiqueta="día" value={plantilla.id} onchange={(e) => (elegidaId = e.currentTarget.value)}>
        {#each programa.plantillas as p (p.id)}
          <option value={p.id}>{p.nombre}{p.id === sugerida?.id ? ' (toca)' : ''}</option>
        {/each}
      </Desplegable>
    </div>

    {#if !sesionEnCurso()}
      <div class="fila mini">
        {#if salto && salteada}
          <span class="tenue crece">Salteaste {salteada.nombre}.</span>
          <button class="btn plano chico" onclick={() => deshacerSalto(salto, plano(app.saltos))}><i>undo</i>Deshacer</button>
        {:else}
          <span class="crece"></span>
        {/if}
        <button class="btn plano chico" onclick={saltearDia}><i>skip_next</i>Saltear {plantilla.nombre}</button>
      </div>
    {/if}

    {#if tieneOpcionales}
      <label class="fila mini tenue">
        <input type="checkbox" bind:checked={conOpcionales} />
        con los opcionales
      </label>
    {/if}

    {#if previa}
      {#each previa.items as it, i (it.slotId)}
        {@const { ej, porGrupo, r } = resumenItem(i)}
        {@const ant = vezAnterior(ej.id, app.sesiones, { plantillaId: previa!.plantillaId, slotId: it.slotId })}
        <div class="item" class:super={it.superserie}>
          <div class="fila">
            <span class="crece">{ej.nombre}{#if plantillaHoy?.slots.find((s) => s.id === it.slotId)?.opcional}{' '}<span class="tenue mini">· opcional</span>{/if}</span>
            <span class="insignia {ej.nivel}">{ej.nivel === 'basico' ? 'básico' : ej.nivel}</span>
          </div>
          <div class="chico">
            {#each porGrupo as series, g}
              {#if series.length}
                <span class="grupo">
                  {#if r.ok && r.valor.grupos.length > 1}<span class="tenue">{rol(r.valor, g)}</span>{/if}
                  {series.length > 1 ? `${series.length} × ` : ''}{r.ok ? r.valor.grupos[g].texto.replace(/^\d+\s*x\s*/i, '') : ''}
                  {#if series[0].objetivo.peso != null}
                    <span class="peso">→ {carga(series[0].objetivo.peso, ej.corporal)}</span>
                  {/if}
                </span>
              {/if}
            {/each}
          </div>
          {#if ant}
            <div class="mini tenue">
              la vez anterior ({fecha(ant.sesion.inicio)}):
              {ant.item.series.filter((s) => s.hecho && !s.tipo).map((s) => hecha(s.hecho!, ej.corporal, !!s.objetivo.segundos)).join(' · ')}
            </div>
          {/if}
        </div>
      {/each}
    {/if}

    {#if sesionEnCurso()}
      <button class="btn primario grande" onclick={() => (app.vista = 'play')}><i>play_arrow</i>Volver a la sesión en curso</button>
    {:else}
      <button class="btn primario grande" onclick={empezar}><i>play_arrow</i>Empezar</button>
    {/if}
  </section>
{/if}

{#if recientes.length}
  <section class="pila recientes">
    <h3 class="tenue">Últimas sesiones</h3>
    {#each recientes as s (s.id)}
      {@const hechas = s.items.flatMap((i) => i.series).filter((x) => x.hecho).length}
      {@const total = s.items.flatMap((i) => i.series).length}
      <div class="tarjeta fila chico">
        <span class="crece">{s.nombre}</span>
        <span class="tenue">{fecha(s.inicio)}</span>
        <span class="num" class:error={hechas < total}>{hechas}/{total}</span>
      </div>
    {/each}
  </section>
{/if}

<style>
  header {
    margin-bottom: var(--sp-4);
  }

  header > .fila:first-child {
    min-height: var(--sp-16);
  }

  .dia {
    display: grid;
    grid-template-columns: 1.4fr 1fr 1fr;
    gap: var(--sp-2);
  }

  .correr {
    grid-template-columns: auto 1fr;
    align-items: center;
    gap: var(--sp-4);
  }

  .proxima {
    gap: var(--sp-3);
    margin: var(--sp-1) 0 var(--sp-5);
  }

  .item {
    display: grid;
    gap: var(--sp-hair);
    padding: var(--sp-3) 0 0;
    border-top: 1px solid var(--outline-variant);
  }

  /* La superserie se marca con una sangría y el riel primario a la izquierda. */
  .item.super {
    border-top: none;
    margin-left: var(--sp-2);
    padding-left: var(--sp-3);
    border-left: 2px solid var(--primary);
  }

  .grupo + .grupo::before {
    content: ' · ';
    color: var(--on-surface-variant);
  }

  .peso {
    color: var(--primary);
  }

  .recientes h3 {
    margin-top: var(--sp-1);
  }
</style>
