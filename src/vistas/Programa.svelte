<script lang="ts">
  import { app, plano, porId, programaActivo } from '../lib/estado.svelte';
  import { db, nuevoId, type Ejercicio, type Nivel, type Programa, type Slot } from '../lib/db';
  import { describir, rol } from '../lib/prescripcion';
  import { vistaPrevia } from '../lib/carga';
  import { e1rmsBase } from '../lib/calculos';
  import { carga, kg } from '../lib/formato';
  import { casillas, derivar, familia, raiz, resolver } from '../lib/variantes';
  import Variantes from '../componentes/Variantes.svelte';
  import Desplegable from '../componentes/Desplegable.svelte';

  let pestaña = $state<'rotacion' | 'ejercicios' | 'ayuda'>('rotacion');

  // ─── Rotación: se edita una copia y se guarda sola (con un respiro de medio segundo) ───
  const original = $derived(programaActivo());
  let borrador = $state<Programa | null>(null);
  let cargadoId: string | null = null;
  $effect(() => {
    if (original && original.id !== cargadoId) {
      borrador = plano(original);
      cargadoId = original.id;
    }
  });

  let temporizador: ReturnType<typeof setTimeout> | undefined;
  let guardado = $state(true);
  function cambio() {
    guardado = false;
    clearTimeout(temporizador);
    temporizador = setTimeout(async () => {
      if (borrador) await db.programas.put(plano(borrador));
      guardado = true;
    }, 500);
  }

  const ejercicios = $derived(porId.ejercicios);
  const ordenados = $derived(
    [...app.ejercicios].filter((e) => !e.archivado).sort((a, b) => nivelOrden[a.nivel] - nivelOrden[b.nivel] || a.nombre.localeCompare(b.nombre)),
  );
  const nivelOrden: Record<Nivel, number> = { basico: 0, secundario: 1, accesorio: 2 };

  function previa(ejId: string, linea: string) {
    const ej = ejercicios.get(ejId);
    if (!ej) return null;
    return vistaPrevia(linea, {
      ...e1rmsBase(ej, app.sesiones, app.ajustes.pesoCorporal),
      corporal: ej.corporal,
      pesoCorporal: app.ajustes.pesoCorporal,
      incremento: app.ajustes.incremento,
    });
  }

  function mover<T>(xs: T[], i: number, d: number) {
    const j = i + d;
    if (j < 0 || j >= xs.length) return;
    [xs[i], xs[j]] = [xs[j], xs[i]];
    cambio();
  }

  function agregarDia() {
    borrador?.plantillas.push({ id: nuevoId(), nombre: `Día ${(borrador?.plantillas.length ?? 0) + 1}`, slots: [] });
    cambio();
  }

  let borrandoDia = $state<string | null>(null);

  // ─── Variantes en la rotación: las casillas llevan al ejercicio de la familia con esa combinación ───
  // Una combinación que todavía no existe queda elegida acá hasta que se crea (o se vuelve atrás),
  // para no sembrar ejercicios a medio marcar.
  let elegidas = $state<Record<string, string[]>>({});

  function marcar(s: Slot, r: Ejercicio, vs: string[]) {
    const ej = resolver(r, vs, app.ejercicios);
    if (!ej) {
      elegidas[s.id] = vs;
      return;
    }
    delete elegidas[s.id];
    if (ej.id !== s.ejercicioId) {
      s.ejercicioId = ej.id;
      cambio();
    }
  }

  async function crearVariante(s: Slot, r: Ejercicio) {
    const nuevo = derivar(r, elegidas[s.id], nuevoId());
    await db.ejercicios.put(plano(nuevo));
    delete elegidas[s.id];
    s.ejercicioId = nuevo.id;
    cambio();
  }

  // ─── Ejercicios ───
  let editando = $state<(Ejercicio & { musculosTxt: string }) | null>(null);

  function editar(e: Ejercicio | null) {
    const base: Ejercicio = e ?? {
      id: nuevoId(),
      nombre: '',
      nivel: 'accesorio',
      padreId: null,
      variantes: [],
      corporal: false,
      musculos: {},
      e1rmRef: null,
    };
    editando = {
      ...plano(base),
      musculosTxt: Object.entries(base.musculos).map(([m, f]) => `${m} ${String(f).replace('.', ',')}`).join(', '),
    };
  }

  /** "pecho 1, tríceps 0,5" → { pecho: 1, tríceps: 0.5 } */
  function leerMusculos(txt: string): Record<string, number> {
    const out: Record<string, number> = {};
    for (const parte of txt.split(/[;\n]|,(?!\d)/)) {
      const m = parte.trim().match(/^(.+?)\s+(\d+(?:[.,]\d+)?)$/);
      if (m) out[m[1].trim().toLowerCase()] = Number(m[2].replace(',', '.'));
      else if (parte.trim()) out[parte.trim().toLowerCase()] = 1;
    }
    return out;
  }

  async function guardarEjercicio() {
    if (!editando || !editando.nombre.trim()) return;
    const { musculosTxt, ...e } = editando;
    await db.ejercicios.put(
      plano({
        ...e,
        nombre: e.nombre.trim(),
        musculos: leerMusculos(musculosTxt),
        e1rmRef: e.e1rmRef || null,
        calentarDesde: e.calentarDesde || null,
      }),
    );
    editando = null;
  }

  const usado = (id: string) => app.programas.some((p) => p.plantillas.some((t) => t.slots.some((s) => s.ejercicioId === id)));
  const nivelNombre: Record<Nivel, string> = { basico: 'básico', secundario: 'secundario', accesorio: 'accesorio' };
</script>

<header class="fila">
  <h1 class="crece">Programa</h1>
  {#if pestaña === 'rotacion'}<span class="mini tenue">{guardado ? 'guardado' : 'guardando…'}</span>{/if}
</header>

<div class="segmentado pestañas" role="group" aria-label="sección">
  <button class:activa={pestaña === 'rotacion'} onclick={() => (pestaña = 'rotacion')}>Rotación</button>
  <button class:activa={pestaña === 'ejercicios'} onclick={() => (pestaña = 'ejercicios')}>Ejercicios</button>
  <button class:activa={pestaña === 'ayuda'} onclick={() => (pestaña = 'ayuda')}>Notación</button>
</div>

{#if pestaña === 'rotacion' && borrador}
  <label class="campo">
    Nombre del bloque
    <input bind:value={borrador.nombre} oninput={cambio} />
  </label>
  <p class="chico tenue">
    Secuencia, no calendario: se hace el día que sigue al último registrado, cuando se pueda.
  </p>

  {#each borrador.plantillas as t, ti (t.id)}
    <section class="tarjeta pila dia">
      <div class="fila">
        <input class="nombre-dia" bind:value={t.nombre} oninput={cambio} />
        <button class="icon-btn" onclick={() => mover(borrador!.plantillas, ti, -1)} aria-label="subir día"><i>arrow_upward</i></button>
        <button class="icon-btn" onclick={() => mover(borrador!.plantillas, ti, 1)} aria-label="bajar día"><i>arrow_downward</i></button>
        {#if borrandoDia === t.id}
          <button class="btn peligro" onclick={() => (borrador!.plantillas.splice(ti, 1), cambio(), (borrandoDia = null))}><i>delete</i>Borrar</button>
        {:else}
          <button class="icon-btn" onclick={() => (borrandoDia = t.id)} aria-label="borrar día"><i>delete</i></button>
        {/if}
      </div>

      {#each t.slots as s, si (s.id)}
        {@const pv = previa(s.ejercicioId, s.prescripcion)}
        {@const ej = ejercicios.get(s.ejercicioId)}
        <div class="slot pila" class:super={s.superserie}>
          <div class="fila">
            <div class="crece"><Desplegable etiqueta="ejercicio" bind:value={s.ejercicioId} onchange={() => (delete elegidas[s.id], cambio())}>
              {#each ordenados as e (e.id)}
                <option value={e.id}>{e.nombre}</option>
              {/each}
            </Desplegable></div>
            <button class="icon-btn" onclick={() => mover(t.slots, si, -1)} aria-label="subir"><i>arrow_upward</i></button>
            <button class="icon-btn" onclick={() => mover(t.slots, si, 1)} aria-label="bajar"><i>arrow_downward</i></button>
            <button class="icon-btn" onclick={() => (t.slots.splice(si, 1), cambio())} aria-label="quitar"><i>close</i></button>
          </div>
          {#if ej && raiz(ej, ejercicios).nivel !== 'accesorio'}
            {@const r = raiz(ej, ejercicios)}
            <Variantes
              variantes={elegidas[s.id] ?? ej.variantes}
              opciones={casillas(familia(r, app.ejercicios))}
              cambiar={(vs) => marcar(s, r, vs)}
            />
            {#if elegidas[s.id]}
              <div class="fila mini">
                <span class="tenue crece">Esa combinación todavía no existe.</span>
                <button class="btn chico" onclick={() => crearVariante(s, r)}><i class="gira">add</i>Crear «{derivar(r, elegidas[s.id], '').nombre}»</button>
                <button class="btn plano chico" onclick={() => delete elegidas[s.id]}><i>undo</i>Volver</button>
              </div>
            {/if}
          {/if}
          <input
            class="presc"
            class:mal={pv && !pv.ok}
            bind:value={s.prescripcion}
            oninput={cambio}
            placeholder="6-8@7, 2x8@65%"
            spellcheck="false"
            autocapitalize="off"
          />
          {#if pv && !pv.ok}
            <div class="mini error">{pv.error}</div>
          {:else if pv && pv.ok && ej}
            <div class="mini tenue previa">
              {#each pv.valor.grupos as g, gi}
                {@const primera = pv.series.find((x) => x.grupo === gi)}
                <span>
                  {#if pv.valor.grupos.length > 1}{rol(pv.valor, gi)}:{/if}
                  {describir(g)}{#if primera?.objetivo.peso != null}{' '}<span class="peso">≈ {carga(primera.objetivo.peso, ej.corporal)}</span>{/if}
                </span>
              {/each}
            </div>
          {/if}
          {#if si > 0}
            <label class="fila mini tenue">
              <input type="checkbox" bind:checked={s.superserie} onchange={cambio} />
              en superserie con el anterior
            </label>
          {/if}
          <label class="fila mini tenue">
            <input type="checkbox" bind:checked={s.opcional} onchange={cambio} />
            opcional (se puede dejar afuera desde Hoy)
          </label>
        </div>
      {/each}

      <button
        class="btn plano chico agregar"
        onclick={() => {
          t.slots.push({ id: nuevoId(), ejercicioId: ordenados[0]?.id ?? '', prescripcion: '3x8@8', superserie: false });
          cambio();
        }}><i class="gira">add</i>Ejercicio</button>
    </section>
  {/each}

  <button class="btn" onclick={agregarDia}><i class="gira">add</i>Día</button>
{:else if pestaña === 'ejercicios'}
  {#if editando}
    <section class="tarjeta foco pila">
      <label class="campo">Nombre<input bind:value={editando.nombre} /></label>
      <div class="dos">
        <label class="campo">
          Nivel
          <Desplegable bind:value={editando.nivel}>
            <option value="basico">básico</option>
            <option value="secundario">secundario</option>
            <option value="accesorio">accesorio</option>
          </Desplegable>
        </label>
        <label class="campo">
          Cuelga de
          <Desplegable bind:value={editando.padreId}>
            <option value={null}>—</option>
            {#each app.ejercicios.filter((e) => e.nivel === 'basico' && e.id !== editando?.id) as b (b.id)}
              <option value={b.id}>{b.nombre}</option>
            {/each}
          </Desplegable>
        </label>
      </div>
      <div class="campo">
        Variantes
        <Variantes
          variantes={editando.variantes}
          opciones={casillas([editando])}
          libre
          cambiar={(vs) => (editando!.variantes = vs)}
        />
      </div>
      <label class="campo">
        Músculos, con su fracción (1 directo, 0,5 indirecto)
        <input bind:value={editando.musculosTxt} placeholder="pecho 1, tríceps 0,5" />
      </label>
      <div class="dos">
        <label class="campo">
          e1RM de referencia (kg{editando.corporal ? ', total con el cuerpo' : ''})
          <input type="number" inputmode="decimal" bind:value={editando.e1rmRef} />
        </label>
        {#if !editando.corporal && editando.nivel !== 'accesorio'}
          <label class="campo">
            Calentar desde (kg; vacío = barra)
            <input type="number" inputmode="decimal" bind:value={editando.calentarDesde} placeholder="p. ej. 60 en peso muerto" />
          </label>
        {/if}
        <label class="fila chico corporal">
          <input type="checkbox" bind:checked={editando.corporal} />
          con peso corporal (se registra el lastre)
        </label>
      </div>
      <div class="fila">
        <button class="btn primario" onclick={guardarEjercicio}><i>check</i>Guardar</button>
        <button class="btn plano" onclick={() => (editando = null)}><i>close</i>Cancelar</button>
        <span class="crece"></span>
        {#if app.ejercicios.some((e) => e.id === editando?.id)}
          <button
            class="btn plano chico"
            onclick={async () => {
              await db.ejercicios.update(editando!.id, { archivado: !editando!.archivado });
              editando = null;
            }}><i>archive</i>{editando.archivado ? 'Desarchivar' : 'Archivar'}</button>
        {/if}
      </div>
    </section>
  {:else}
    <button class="btn nuevo" onclick={() => editar(null)}><i class="gira">add</i>Ejercicio</button>
  {/if}

  {#each ['basico', 'secundario', 'accesorio'] as const as n}
    <h3 class="tenue nivel-titulo">{nivelNombre[n]}</h3>
    {#each app.ejercicios.filter((e) => e.nivel === n) as e (e.id)}
      <button class="tarjeta ejercicio" class:archivado={e.archivado} onclick={() => editar(e)}>
        <div class="fila">
          <span class="crece">{e.nombre}</span>
          {#if e.e1rmRef}<span class="mini tenue num">ref {kg(e.e1rmRef)}</span>{/if}
        </div>
        <div class="mini tenue">
          {#if e.padreId}↳ {ejercicios.get(e.padreId)?.nombre} · {/if}
          {Object.entries(e.musculos).map(([m, f]) => (f === 1 ? m : `${m} ½`)).join(', ')}
          {#if e.corporal} · corporal{/if}
          {#if !usado(e.id)} · sin usar{/if}
        </div>
      </button>
    {/each}
  {/each}
{:else if pestaña === 'ayuda'}
  <section class="tarjeta pila ayuda chico">
    <p>Cada ejercicio se prescribe en una línea. Los grupos van separados por coma; el primero es el top y los siguientes, las back-offs.</p>
    <table>
      <tbody>
        <tr><td><code>8@7</code></td><td>una serie de 8 a RPE 7</td></tr>
        <tr><td><code>1x6-8@9</code></td><td>rango de reps</td></tr>
        <tr><td><code>3x12@8-10</code></td><td>rango de RPE</td></tr>
        <tr><td><code>62.5% x8</code></td><td>% del e1RM del día (sale del top de hoy)</td></tr>
        <tr><td><code>3x8@70%</code></td><td>lo mismo, con la carga después del @</td></tr>
        <tr><td><code>3x5@80%ref</code></td><td>% del e1RM de referencia, no del día</td></tr>
        <tr><td><code>-10% 2x8</code></td><td>10 % menos que el peso del top de hoy</td></tr>
        <tr><td><code>3x8 @100kg</code></td><td>kilos fijos (en un corporal, el lastre)</td></tr>
        <tr><td><code>1xAMRAP@9</code>, <code>3x5+</code></td><td>todas las que salgan; al menos 5</td></tr>
        <tr><td><code>7min amrap</code></td><td>todas las que salgan en 7 minutos; se registra el total</td></tr>
        <tr><td><code>4x40s@8</code>, <code>3x20-40s</code></td><td>sostener la posición esos segundos (plancha, posturas de yoga)</td></tr>
        <tr><td><code>15@9 +myo 4x5</code></td><td>activación y 4 miniseries de 5</td></tr>
        <tr><td><code>8@9 +drop 2x20%</code></td><td>dos bajadas del 20 % (en un corporal, del lastre)</td></tr>
        <tr><td><code>3x6@80% +cluster 20s</code></td><td>pausa intraserie de 20 s</td></tr>
        <tr><td><code>3x5@7 pausa</code></td><td>variante de ese grupo, al final: cinto, pines, pausa, tempo 0-0-2, barra alta o baja, agarre cerrado</td></tr>
        <tr><td><code>2x3@8 sin cinto</code></td><td>quita una que el ejercicio trae</td></tr>
        <tr><td><code># dormí mal</code></td><td>nota</td></tr>
      </tbody>
    </table>
    <p class="tenue">
      Sin carga escrita, la app sugiere una con la tabla RPE de RTS, apuntando al extremo prudente
      (más reps, menos RPE). Los kilos se redondean al salto mínimo de Ajustes.
    </p>
  </section>
{/if}

<style>
  header {
    min-height: var(--sp-16);
  }

  .pestañas {
    margin-bottom: var(--sp-4);
  }

  .dia {
    margin: var(--sp-3) 0;
  }

  /* El nombre del día se edita en el lugar: parece un título hasta que se toca. */
  .nombre-dia {
    flex: 1;
    font: var(--type-title-m);
    border-color: transparent;
    padding-left: 0;
  }

  .nombre-dia:focus {
    padding-left: var(--sp-3);
  }

  .slot {
    gap: var(--sp-1);
    padding-top: var(--sp-3);
    border-top: 1px solid var(--outline-variant);
  }

  /* La superserie se marca con una sangría y el riel primario a la izquierda. */
  .slot.super {
    margin-left: var(--sp-2);
    padding-left: var(--sp-3);
    border-top: none;
    border-left: 2px solid var(--primary);
  }

  .presc {
    font: var(--type-mono);
  }

  .presc.mal,
  .presc.mal:focus {
    border-color: var(--error);
    box-shadow: inset 0 0 0 1px var(--error);
  }

  .previa {
    display: grid;
  }

  .peso {
    color: var(--primary);
  }

  .agregar {
    justify-self: start;
  }

  .dos {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--sp-2);
    align-items: end;
  }

  .corporal {
    padding-bottom: var(--sp-2);
  }

  .nuevo {
    width: 100%;
  }

  .nivel-titulo {
    margin: var(--sp-4) 0 var(--sp-2);
  }

  .ejercicio {
    margin-bottom: var(--sp-2);
  }

  .ejercicio.archivado {
    opacity: var(--a-faded);
  }

  .ayuda {
    gap: var(--sp-3);
  }

  .ayuda table {
    border-collapse: collapse;
  }

  .ayuda td {
    padding: var(--sp-1) var(--sp-2) var(--sp-1) 0;
    vertical-align: top;
  }

  code {
    color: var(--primary);
    white-space: nowrap;
  }
</style>
