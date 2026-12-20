<script lang="ts">
  // El muestrario: cada pieza de cada familia con datos inventados y los componentes reales. Se abre
  // con #muestrario al final de la dirección; no hay enlace en la app. Acá se mira si algo se salió
  // de su familia y acá se da la aprobación estética.
  import Desplegable from '../componentes/Desplegable.svelte';
  import Menu from '../componentes/Menu.svelte';
  import Encabezado from '../componentes/Encabezado.svelte';
  import CampoPrescripcion from '../componentes/CampoPrescripcion.svelte';
  import Paso from '../componentes/Paso.svelte';
  import { vistaPrevia } from '../lib/carga';
  import { TEMAS, aplicarTema, type Tema } from '../lib/temas';

  let tema = $state<Tema>('sistema');
  $effect(() => aplicarTema(tema));

  const DIAS = [
    ['d1', 'Día 1', 'Sentadilla · press banca · dominadas'],
    ['d2', 'Día 2', 'Peso muerto · remo · banca cerrada'],
    ['d3', 'Día 3', 'Sentadilla · sentadilla con pausa'],
    ['d4', 'Día 4', 'Banca cerrada · circuito'],
  ];
  let dia = $state('d1');
  let ejercicio = $state('Sentadilla');
  let semanas = $state(4);

  const previa = (linea: string) => vistaPrevia(linea, { e1rmRef: 250, e1rmUltimo: 250, corporal: false, pesoCorporal: 79, incremento: 2.5 });
  let linea = $state('2x1-3@7-9, 2x3-5@7-9');
  let rota = $state('3x8 @7 banana');

  let marcado = $state({ superserie: false, opcional: true });
  let peso = $state<number | null>(79);
  let sonido = $state(true);
  let vibrar = $state(false);
  let abierta = $state(false);
  const nada = () => {};
</script>

<main>
  <Encabezado titulo="Muestrario">
    <Menu etiqueta="Opciones del muestrario" acciones={[{ icono: 'today', texto: 'Volver a la app', hacer: () => (location.hash = '') }]} />
  </Encabezado>
  <div class="segmentado" role="group" aria-label="modo de color">
    {#each TEMAS as t (t.id)}
      <button class:activa={tema === t.id} onclick={() => (tema = t.id)}>{t.nombre}</button>
    {/each}
  </div>

  <h3 class="tenue">Botones</h3>
  <section class="tarjeta pila">
    <button class="btn primario grande"><i class="gira">add</i>Registrar</button>
    <div class="fila sueltos">
      <button class="btn primario"><i>play_arrow</i>Empezar</button>
      <button class="btn"><i>article</i>Logs</button>
      <button class="btn plano"><i>skip_next</i>Saltear</button>
    </div>
    <div class="fila sueltos">
      <button class="btn primario"><i>check</i>Guardar</button>
      <button class="btn plano"><i>close</i>Cancelar</button>
      <button class="btn peligro"><i>delete</i>Borrar</button>
      <button class="btn plano peligro"><i>delete</i>Descartar</button>
    </div>
    <div class="fila sueltos">
      <button class="btn chico"><i class="gira">add</i>Crear variante</button>
      <button class="btn plano chico"><i>undo</i>Deshacer</button>
      <button class="btn" disabled><i>check</i>Sin cambios</button>
      <button class="icon-btn" aria-label="editar"><i>edit</i></button>
      <button class="icon-btn tonal" aria-label="información"><i>info</i></button>
    </div>
  </section>

  <h3 class="tenue">Selector</h3>
  <section class="tarjeta pila">
    <div class="mini tenue">título</div>
    <div>
      <Desplegable titulo etiqueta="día" bind:value={dia}>
        {#each DIAS as [id, nombre, detalle] (id)}
          <option value={id}><span>{nombre}</span><small>{detalle}</small>{#if id === 'd1'}<span class="insignia fuerte">toca</span>{/if}</option>
        {/each}
      </Desplegable>
    </div>
    <div class="fila">
      <h2 class="crece">e1RM</h2>
      <Desplegable compacto etiqueta="ejercicio" bind:value={ejercicio}>
        {#each ['Sentadilla', 'Press banca', 'Peso muerto', 'Press banca agarre cerrado con pausa', 'Remo Pendlay', 'Dominadas supinas', 'Fondos en paralelas', 'Curl de bíceps', 'Flexiones'] as e (e)}
          <option>{e}</option>
        {/each}
      </Desplegable>
    </div>
    <label class="campo">
      Registro para una IA
      <Desplegable bind:value={semanas}>
        {#each [2, 4, 8, 12] as n (n)}
          <option value={n}>últimas {n} semanas</option>
        {/each}
      </Desplegable>
    </label>
  </section>

  <h3 class="tenue">Filas y menú</h3>
  <section class="tarjeta">
    <div class="fila">
      <h3 class="crece">Día 1</h3>
      <Menu
        etiqueta="Opciones del día"
        acciones={[
          { icono: 'edit', texto: 'Renombrar', hacer: nada },
          { icono: 'arrow_upward', texto: 'Subir', hacer: nada, deshabilitada: true },
          { icono: 'arrow_downward', texto: 'Bajar', hacer: nada },
          { icono: 'delete', texto: 'Borrar día', hacer: nada },
        ]}
      />
    </div>
    <div class="renglones">
      {#if abierta}
        <div class="abierta">
          <div class="fila">
            <div class="crece titulo-fila">
              <Desplegable titulo etiqueta="ejercicio" bind:value={ejercicio}>
                {#each ['Sentadilla', 'Press banca', 'Peso muerto'] as e (e)}
                  <option>{e}</option>
                {/each}
              </Desplegable>
            </div>
            <Menu
              etiqueta="Opciones del ejercicio"
              acciones={[
                { icono: 'link', texto: 'En superserie con el anterior', marcada: marcado.superserie, hacer: () => (marcado.superserie = !marcado.superserie) },
                { icono: 'rule', texto: 'Opcional', marcada: marcado.opcional, hacer: () => (marcado.opcional = !marcado.opcional) },
                { icono: 'delete', texto: 'Quitar', hacer: nada },
              ]}
            />
            <button class="icon-btn" aria-label="listo" onclick={() => (abierta = false)}><i>expand_less</i></button>
          </div>
          <CampoPrescripcion bind:valor={linea} previa={previa(linea)} />
        </div>
      {:else}
        <button class="renglon" onclick={() => (abierta = true)}>
          <span class="texto"><span>{ejercicio}</span><small>2 × 1–3 @ 7–9</small></span>
          <span class="valor">≈ 215 kg</span>
        </button>
      {/if}
      <button class="renglon"><span class="texto"><span>Dominadas supinas</span><small>2 × 5–8 @ 8–9</small></span></button>
      <button class="renglon superserie"><span class="texto"><span>Fondos en paralelas <span class="insignia">opcional</span></span><small>2 × 5–8 @ 8–9</small></span></button>
    </div>
  </section>

  <h3 class="tenue">Prescripción</h3>
  <section class="tarjeta pila">
    <CampoPrescripcion bind:valor={linea} previa={previa(linea)} />
    <CampoPrescripcion bind:valor={rota} previa={previa(rota)} />
  </section>

  <h3 class="tenue">Ajustes</h3>
  <section class="tarjeta">
    <Paso compacto bind:valor={peso} paso={0.5} min={30} etiqueta="Peso corporal (kg)" />
    <label class="fila opcion-ajuste"><span class="crece">Sonido al terminar</span><input type="checkbox" class="interruptor" bind:checked={sonido} /></label>
    <label class="fila opcion-ajuste"><span class="crece">Vibración</span><input type="checkbox" class="interruptor" bind:checked={vibrar} /></label>
  </section>

  <h3 class="tenue">Control numérico grande, chips e insignias</h3>
  <section class="tarjeta pila">
    <div class="medio"><Paso bind:valor={peso} paso={2.5} etiqueta="kg" /></div>
    <div class="fila sueltos">
      <button class="chip elegido"><i>check</i>cinturón</button>
      <button class="chip">pines</button>
      <span class="insignia basico">básico</span>
      <span class="insignia secundario">secundario</span>
      <span class="insignia">accesorio</span>
    </div>
  </section>
</main>

<style>
  main {
    display: grid;
    gap: var(--sp-3);
    max-width: 40rem;
    margin: 0 auto;
    padding: var(--sp-4) var(--sp-4) var(--sp-16);
  }

  .sueltos {
    flex-wrap: wrap;
    gap: var(--sp-3);
  }

  .titulo-fila {
    --titulo-fuente: var(--type-title-m);
  }

  .opcion-ajuste {
    min-block-size: 3rem;
  }

  .medio {
    max-width: 12rem;
  }
</style>
