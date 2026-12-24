import { fraccion } from './rpe';
import { interpretar, type Grupo, type Prescripcion } from './prescripcion';
import type { SerieRegistro } from './db';

/**
 * De la prescripción a los objetivos concretos de cada serie.
 *
 * Todas las cargas se calculan como carga TOTAL movida (en un corporal: peso corporal + lastre) y
 * recién al final se convierten al número que se carga en la barra o en el cinturón.
 */

export type Contexto = {
  /** e1RM fijo de referencia (el del ejercicio, o si no tiene, el último). Carga total. Lo usa "%ref". */
  e1rmRef: number | null;
  /** El último e1RM del historial (o el fijo, si todavía no hay historial). Carga total. */
  e1rmUltimo: number | null;
  /** e1RM del día, sacado del top ya registrado en esta sesión. Carga total. */
  e1rmDia: number | null;
  /** Carga total del top de esta sesión, registrada o, si no, prescrita. */
  pesoTop: number | null;
  corporal: boolean;
  pesoCorporal: number;
  incremento: number;
};

export function redondear(kg: number, incremento: number): number {
  return Math.round(kg / incremento) * incremento;
}

/** Carga total sugerida para un grupo; null si no hay con qué calcularla. */
export function cargaTotal(g: Grupo, ctx: Contexto): number | null {
  const c = g.carga;
  if (c?.tipo === 'kg') return ctx.corporal ? ctx.pesoCorporal + c.valor : c.valor;
  if (c?.tipo === 'pct') {
    const base = c.base === 'ref' ? ctx.e1rmRef : (ctx.e1rmDia ?? ctx.e1rmUltimo);
    return base == null ? null : (base * c.valor) / 100;
  }
  if (c?.tipo === 'rel') return ctx.pesoTop == null ? null : ctx.pesoTop * (1 + c.valor / 100);
  // Solo RPE: la tabla sugiere una carga. Se apunta al extremo prudente: más reps, menos RPE.
  // Los segundos sostenidos no están en la tabla.
  if (g.rpe && g.reps && !g.segundos) {
    const base = ctx.e1rmDia ?? ctx.e1rmUltimo;
    return base == null ? null : base * fraccion(g.reps.max, g.rpe.min);
  }
  return null;
}

/** Del total al número que se carga: redondeado, y en un corporal, solo el lastre. */
export function aCargar(total: number | null, ctx: Contexto): number | null {
  if (total == null) return null;
  const neto = ctx.corporal ? total - ctx.pesoCorporal : total;
  return redondear(neto, ctx.incremento);
}

export type Objetivo = SerieRegistro['objetivo'];

/** Las series planas de una prescripción (con myo y drops desplegados), sin cargas todavía. */
type Desplegada = Pick<SerieRegistro, 'grupo' | 'objetivo' | 'tipo'>;

export function desplegar(p: Prescripcion): Desplegada[] {
  const out: Desplegada[] = [];
  p.grupos.forEach((g, gi) => {
    for (let s = 0; s < g.series; s++) {
      out.push({ grupo: gi, objetivo: { reps: g.reps, alMenos: g.alMenos, ...(g.tiempo ? { tiempo: g.tiempo } : {}), ...(g.segundos ? { segundos: true as const } : {}), rpe: g.rpe, peso: null } });
      if (g.extra?.tipo === 'myo')
        for (let m = 0; m < g.extra.series; m++)
          out.push({ grupo: gi, tipo: 'myo', objetivo: { reps: { min: g.extra.reps, max: g.extra.reps }, alMenos: false, rpe: null, peso: null } });
      if (g.extra?.tipo === 'drop')
        for (let d = 0; d < g.extra.veces; d++)
          out.push({ grupo: gi, tipo: 'drop', objetivo: { reps: null, alMenos: false, rpe: null, peso: null } });
    }
  });
  return out;
}

/**
 * Recalcula el peso objetivo de las series pendientes con lo que ya se hizo en la sesión: cuando se
 * registra el top, las back-offs al % pasan a calcularse contra el e1RM del día.
 */
export function asignarCargas(
  p: Prescripcion,
  series: SerieRegistro[],
  ctxBase: Omit<Contexto, 'e1rmDia' | 'pesoTop'>,
  e1rmDe: (s: SerieRegistro) => number | null,
  /** Los e1RM de la combinación de cada serie; sin esto, todas usan los de `ctxBase`. */
  propios?: (s: SerieRegistro) => Pick<Contexto, 'e1rmRef' | 'e1rmUltimo'>,
): SerieRegistro[] {
  const top = series.filter((s) => s.grupo === 0 && s.hecho);
  const e1rmsTop = top.map(e1rmDe).filter((x): x is number => x != null);
  const e1rmDia = e1rmsTop.length ? Math.max(...e1rmsTop) : null;
  const ctx: Contexto = { ...ctxBase, e1rmDia, pesoTop: null };

  const totalTop = (() => {
    const hecho = top.at(-1)?.hecho;
    if (hecho?.peso != null) return ctx.corporal ? ctx.pesoCorporal + hecho.peso : hecho.peso;
    return cargaTotal(p.grupos[0], ctx);
  })();
  ctx.pesoTop = totalTop;
  // El e1RM del día es de la combinación del top: en otra (con pausa, sin cinto) no vale.
  const delTop = series.find((s) => s.grupo === 0)?.ejercicioId;
  const de = (s: SerieRegistro): Contexto => ({ ...ctx, ...propios?.(s), e1rmDia: s.ejercicioId === delTop ? e1rmDia : null });

  let ultimaTotal: number | null = null;
  return series.map((s) => {
    const g = p.grupos[s.grupo];
    let total: number | null;
    if (s.tipo === 'drop' && g.extra?.tipo === 'drop' && ultimaTotal != null) {
      // En un corporal lo que baja es el lastre: el cuerpo no se puede sacar. 100 % es quedar sin cinto.
      if (ctx.corporal) total = ctx.pesoCorporal + Math.max(0, ultimaTotal - ctx.pesoCorporal) * (1 - g.extra.pct / 100);
      else total = ultimaTotal * (1 - g.extra.pct / 100);
    }
    else if (s.tipo === 'myo') total = ultimaTotal;
    else total = cargaTotal(g, de(s));
    if (s.hecho?.peso != null) ultimaTotal = ctx.corporal ? ctx.pesoCorporal + s.hecho.peso : s.hecho.peso;
    else ultimaTotal = total;
    if (s.hecho) return s;
    return { ...s, objetivo: { ...s.objetivo, peso: aCargar(total, ctx) } };
  });
}

/** Atajo para la vista previa del editor: los objetivos de una línea con un e1RM de referencia. */
export function vistaPrevia(linea: string, ctx: Omit<Contexto, 'e1rmDia' | 'pesoTop'>) {
  const r = interpretar(linea);
  if (!r.ok) return r;
  const series = desplegar(r.valor).map((d) => ({ ...d, hecho: null }));
  return { ok: true as const, valor: r.valor, series: asignarCargas(r.valor, series, ctx, () => null) };
}
