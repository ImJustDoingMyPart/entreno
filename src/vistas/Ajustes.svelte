<script lang="ts">
  import { app, porId, programaActivo } from '../lib/estado.svelte';
  import { guardarAjustes } from '../lib/sesion';
  import { TEMAS, temaVigente } from '../lib/temas';
  import { descargar, exportarJSON, exportarTexto, importarJSON } from '../lib/respaldo';
  import { db } from '../lib/db';
  import { fechaLocal } from '../lib/calculos';
  import { fecha, reloj } from '../lib/formato';
  import { exportarMarkdown } from '../lib/paraIA';
  import Paso from '../componentes/Paso.svelte';
  import Desplegable from '../componentes/Desplegable.svelte';
  import { estadoPermiso, pedirPermisoAvisos, probarAviso, type EstadoPermiso } from '../lib/aviso';

  let permiso = $state<EstadoPermiso>(estadoPermiso());
  let pruebaError = $state<string | null>(null);
  const TEXTO_PERMISO: Record<EstadoPermiso, string> = {
    granted: 'permitidas',
    default: 'todavía no se pidió permiso',
    denied: 'bloqueadas por el navegador',
    'sin soporte': 'este navegador no las soporta',
  };
  async function activarAviso() {
    if (app.ajustes.aviso) permiso = await pedirPermisoAvisos();
  }
  async function probar() {
    pruebaError = await probarAviso();
    permiso = estadoPermiso();
  }

  // Se guarda solo al cambiar. Se compara con lo último guardado porque al guardar, la consulta en
  // vivo vuelve a asignar app.ajustes, y sin la comparación eso dispararía otro guardado.
  let ultimo = JSON.stringify(app.ajustes);
  $effect(() => {
    const ahora = JSON.stringify(app.ajustes);
    if (ahora === ultimo) return;
    ultimo = ahora;
    void guardarAjustes(app.ajustes);
  });

  const tema = $derived(temaVigente(app.ajustes.tema));

  let mensaje = $state('');

  async function exportar() {
    descargar(`entreno-${fechaLocal(new Date())}.json`, await exportarJSON(), 'application/json');
  }

  let importando = $state<File | null>(null);
  async function importar() {
    if (!importando) return;
    try {
      await importarJSON(await importando.text());
      mensaje = 'Respaldo importado.';
    } catch (e) {
      mensaje = `No se pudo importar: ${(e as Error).message}`;
    }
    importando = null;
  }

  // Registro para pegarle a una IA: por defecto las últimas cuatro semanas, que alcanzan para leer
  // tendencias sin llenar el chat con meses de series.
  let semanasIA = $state(4);
  function markdownIA(): string {
    const hoy = new Date();
    const desde = new Date(hoy);
    desde.setDate(desde.getDate() - semanasIA * 7);
    return exportarMarkdown({
      sesiones: app.sesiones,
      ejercicios: porId.ejercicios,
      carreras: app.carreras,
      estres: app.estres,
      chequeos: app.chequeos,
      programa: programaActivo(),
      pesoCorporal: app.ajustes.pesoCorporal,
      desde: semanasIA ? fechaLocal(desde) : null,
      hoy,
    });
  }
  let copiado = $state('');
  async function copiarIA() {
    try {
      await navigator.clipboard.writeText(markdownIA());
      copiado = 'Copiado. Pegalo en el chat.';
    } catch {
      copiado = 'El navegador no dejó copiar: usá Descargar.';
    }
  }

  let borrandoEstres = $state<string | null>(null);
</script>

<h1>Ajustes</h1>

<section class="tarjeta pila bloque">
  <h2>Apariencia</h2>
  <div class="segmentado" role="group" aria-label="modo de color">
    {#each TEMAS as t (t.id)}
      <button class:activa={tema === t.id} aria-pressed={tema === t.id} onclick={() => (app.ajustes.tema = t.id)}>
        <i class:lleno={tema === t.id}>{t.icono}</i>
        <span>{t.nombre}</span>
      </button>
    {/each}
  </div>
</section>

<section class="tarjeta pila bloque">
  <h2>Cuerpo y barra</h2>
  <div class="dos">
    <Paso bind:valor={app.ajustes.pesoCorporal} paso={0.5} min={30} etiqueta="peso corporal (kg)" />
    <Paso bind:valor={app.ajustes.incremento} paso={0.25} min={0.25} etiqueta="salto mínimo (kg)" />
    <Paso bind:valor={app.ajustes.barra} paso={5} min={0} etiqueta="barra (kg)" />
    <Paso bind:valor={app.ajustes.discoCalentamiento} paso={2.5} min={1.25} etiqueta="disco de calentamiento (kg)" />
  </div>
  <p class="mini tenue">
    El peso corporal entra en el e1RM de dominadas y fondos. El salto mínimo es el redondeo de los objetivos.
    El calentamiento sube de a un par de discos del mismo peso, para no cargar discos chicos entre series.
  </p>
</section>

<section class="tarjeta pila bloque">
  <h2>Descansos</h2>
  <div class="dos">
    <Paso bind:valor={app.ajustes.descanso.basico} paso={15} min={15} etiqueta="básico" formato={reloj} />
    <Paso bind:valor={app.ajustes.descanso.secundario} paso={15} min={15} etiqueta="secundario" formato={reloj} />
    <Paso bind:valor={app.ajustes.descanso.accesorio} paso={15} min={15} etiqueta="accesorio" formato={reloj} />
    <Paso bind:valor={app.ajustes.descanso.superserie} paso={15} min={0} etiqueta="dentro de una superserie" formato={reloj} />
    <Paso bind:valor={app.ajustes.descanso.cambio} paso={30} min={0} etiqueta="cambio de ejercicio" formato={reloj} />
  </div>
  <p class="mini tenue">
    Barbell Medicine recomienda 4–5 min en sentadilla, peso muerto y banca, y 2–3 en ejercicios de una
    articulación. El cambio de ejercicio (desarmar y mover la barra) es un valor propio, sin fuente.
  </p>
  <label class="fila chico"><input type="checkbox" bind:checked={app.ajustes.sonido} /> sonido al terminar</label>
  <label class="fila chico"><input type="checkbox" bind:checked={app.ajustes.vibracion} /> vibración (no anda en iOS)</label>
</section>

<section class="tarjeta pila bloque">
  <h2>Notificación</h2>
  <label class="fila chico"><input type="checkbox" bind:checked={app.ajustes.aviso} onchange={activarAviso} /> recordar la serie pendiente al dejar la app</label>
  <label class="fila chico"><input type="checkbox" bind:checked={app.ajustes.avisoCalentamiento} disabled={!app.ajustes.aviso} /> incluir el calentamiento</label>
  <div class="fila chico">
    <span class="crece tenue">Notificaciones: {TEXTO_PERMISO[permiso]}</span>
    <button class="btn chico" onclick={probar}><i>notifications</i>Probar</button>
  </div>
  {#if pruebaError}<p class="mini">No se pudo mostrar ({pruebaError}).</p>{/if}
  {#if permiso === 'denied'}
    <p class="mini tenue">Se habilitan en los permisos del sitio en el navegador (candado o ⋮ → Configuración del sitio → Notificaciones) y en los ajustes de Android de la app.</p>
  {/if}
</section>

{#if app.estres.length}
  <section class="tarjeta pila bloque">
    <h2>Días estresantes</h2>
    {#each app.estres as d (d.fecha)}
      <div class="fila chico">
        <span class="crece">{fecha(d.fecha)} · {d.horas} h{d.sueno != null ? ` · durmió ${d.sueno} h` : ''}</span>
        {#if borrandoEstres === d.fecha}
          <button class="btn peligro chico" onclick={() => db.estres.delete(d.fecha)}><i>delete</i>Borrar</button>
        {:else}
          <button class="icon-btn chico" onclick={() => (borrandoEstres = d.fecha)} aria-label="borrar"><i>delete</i></button>
        {/if}
      </div>
    {/each}
  </section>
{/if}

<section class="tarjeta pila bloque">
  <h2>Datos</h2>
  <p class="mini tenue">
    Todo vive en este dispositivo. Safari puede borrar los datos de un sitio poco usado: exportá un respaldo
    seguido.
  </p>
  <div class="fila botones">
    <button class="btn" onclick={exportar}><i>download</i>Respaldo (JSON)</button>
    <button
      class="btn"
      onclick={() =>
        descargar(`entreno-${fechaLocal(new Date())}.txt`, exportarTexto(app.sesiones, porId.ejercicios), 'text/plain')}
      ><i>download</i>Registro (texto)</button
    >
  </div>
  <label class="campo">
    Registro para una IA (Markdown)
    <Desplegable bind:value={semanasIA}>
      <option value={2}>últimas 2 semanas</option>
      <option value={4}>últimas 4 semanas</option>
      <option value={8}>últimas 8 semanas</option>
      <option value={12}>últimas 12 semanas</option>
      <option value={0}>todo el historial</option>
    </Desplegable>
  </label>
  <div class="fila botones">
    <button class="btn" onclick={copiarIA}><i>content_copy</i>Copiar para IA</button>
    <button class="btn" onclick={() => descargar(`entreno-${fechaLocal(new Date())}.md`, markdownIA(), 'text/markdown')}><i>download</i>Descargar .md</button>
  </div>
  {#if copiado}<p class="mini tenue">{copiado}</p>{/if}
  <label class="campo">
    Importar respaldo (reemplaza todo)
    <input type="file" accept="application/json,.json" onchange={(e) => (importando = e.currentTarget.files?.[0] ?? null)} />
  </label>
  {#if importando}
    <div class="fila">
      <button class="btn peligro" onclick={importar}><i>restore</i>Reemplazar todo con {importando.name}</button>
      <button class="btn plano" onclick={() => (importando = null)}><i>close</i>Cancelar</button>
    </div>
  {/if}
  {#if mensaje}<p class="chico">{mensaje}</p>{/if}
  <p class="mini tenue num">versión {__VERSION__}</p>
</section>

<style>
  .bloque {
    margin-top: var(--sp-3);
  }

  .segmentado > button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: var(--sp-2);
  }

  .segmentado i {
    font-size: var(--icon-s);
  }

  .dos {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--sp-3);
  }

  .botones {
    flex-wrap: wrap;
  }
</style>
