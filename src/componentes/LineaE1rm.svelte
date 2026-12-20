<script lang="ts">
  import type { PuntoE1rm } from '../lib/calculos';
  import { fecha, kg } from '../lib/formato';

  // Una sola serie: el título de la sección la nombra, sin leyenda. Línea de 2 px, marcadores de
  // 8 px, grilla recesiva, y el detalle de cada punto al pasar o tocar.
  let { puntos, referencia = null }: { puntos: PuntoE1rm[]; referencia?: number | null } = $props();

  const W = 600;
  const H = 200;
  const M = { izq: 44, der: 12, arr: 12, aba: 24 };

  const vals = $derived([...puntos.map((p) => p.e1rm), ...(referencia ? [referencia] : [])]);
  const lo = $derived(Math.floor((Math.min(...vals) - 2.5) / 5) * 5);
  const hi = $derived(Math.ceil((Math.max(...vals) + 2.5) / 5) * 5);
  const x = (i: number) => M.izq + (puntos.length < 2 ? (W - M.izq - M.der) / 2 : (i * (W - M.izq - M.der)) / (puntos.length - 1));
  const y = (v: number) => M.arr + ((hi - v) * (H - M.arr - M.aba)) / (hi - lo || 1);
  const marcas = $derived.by(() => {
    const paso = Math.max(5, Math.ceil((hi - lo) / 4 / 5) * 5);
    const out: number[] = [];
    for (let v = lo; v <= hi; v += paso) out.push(v);
    return out;
  });

  let activo = $state<number | null>(null);

  function cercano(ev: PointerEvent) {
    const svg = ev.currentTarget as SVGSVGElement;
    const r = svg.getBoundingClientRect();
    const px = ((ev.clientX - r.left) / r.width) * W;
    let mejor = 0;
    puntos.forEach((_, i) => {
      if (Math.abs(x(i) - px) < Math.abs(x(mejor) - px)) mejor = i;
    });
    activo = mejor;
  }
</script>

{#if puntos.length}
  <div class="grafico">
    <svg
      viewBox="0 0 {W} {H}"
      role="img"
      aria-label="e1RM por sesión"
      onpointermove={cercano}
      onpointerdown={cercano}
      onpointerleave={() => (activo = null)}
    >
      {#each marcas as v}
        <line class="grilla" x1={M.izq} x2={W - M.der} y1={y(v)} y2={y(v)} />
        <text class="eje" x={M.izq - 6} y={y(v) + 4} text-anchor="end">{v}</text>
      {/each}
      {#if referencia}
        <line class="ref" x1={M.izq} x2={W - M.der} y1={y(referencia)} y2={y(referencia)} />
        <text class="eje" x={W - M.der} y={y(referencia) - 4} text-anchor="end">ref {kg(referencia)}</text>
      {/if}
      <polyline class="linea" points={puntos.map((p, i) => `${x(i)},${y(p.e1rm)}`).join(' ')} />
      {#each puntos as p, i}
        <circle class="punto" class:on={activo === i} cx={x(i)} cy={y(p.e1rm)} r={activo === i ? 6 : 4} />
      {/each}
      {#if puntos.length > 1}
        <text class="eje" x={x(0)} y={H - 6} text-anchor="start">{fecha(puntos[0].fecha)}</text>
        <text class="eje" x={x(puntos.length - 1)} y={H - 6} text-anchor="end">{fecha(puntos.at(-1)!.fecha)}</text>
      {/if}
      {#if activo != null}
        <line class="cruz" x1={x(activo)} x2={x(activo)} y1={M.arr} y2={H - M.aba} />
      {/if}
    </svg>
    {#if activo != null}
      {@const p = puntos[activo]}
      <div class="tip chico num" style="left:{(x(activo) / W) * 100}%">
        <span class="tenue">{fecha(p.fecha)}</span> {kg(Math.round(p.e1rm * 2) / 2)} kg
      </div>
    {/if}
  </div>
{/if}

<style>
  .grafico {
    position: relative;
  }

  svg {
    width: 100%;
    height: auto;
    display: block;
    touch-action: pan-y;
  }

  .grilla {
    stroke: var(--outline-variant);
    stroke-width: 1;
  }

  .ref {
    stroke: var(--outline);
    stroke-dasharray: 4 4;
    stroke-width: 1;
  }

  .cruz {
    stroke: var(--outline);
    stroke-width: 1;
  }

  .eje {
    fill: var(--on-surface-variant);
    font: var(--type-caption);
  }

  .linea {
    fill: none;
    stroke: var(--primary);
    stroke-width: 2;
    stroke-linejoin: round;
  }

  /* El anillo del color de la tarjeta separa el punto de la línea. */
  .punto {
    fill: var(--primary);
    stroke: var(--surface-container-low);
    stroke-width: 2;
  }

  /* El rótulo del punto: el tooltip plano de M3 (superficie inversa). */
  .tip {
    position: absolute;
    top: 0;
    transform: translateX(-50%);
    background: var(--inverse-surface);
    color: var(--inverse-on-surface);
    border-radius: var(--r-s);
    padding: var(--sp-1) var(--sp-2);
    pointer-events: none;
    white-space: nowrap;
  }

  .tip .tenue {
    color: inherit;
    opacity: var(--a-soft);
  }
</style>
