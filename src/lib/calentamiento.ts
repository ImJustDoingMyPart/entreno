/**
 * Series de calentamiento sugeridas: nada de calentamiento general largo, se calienta en el mismo
 * ejercicio, subiendo de carga mientras bajan las reps hasta quedar cerca del top.
 *
 * Fuentes (verificadas el 2026-10-09):
 * - Barbell Medicine (Feigenbaum, foro, "Question on warm-up sets"): "somewhere between 2 and 5
 *   warm-up sets is reasonable for priority lifts, whereas 0-2 is probably fine for supplemental
 *   stuff". De ahí el tope: hasta 4 en un básico, 2 en un secundario.
 * - Stronger By Science (Wolf, 2024, "heavier-warm-ups"): una liviana (20–50 % del 1RM) y una
 *   pesada (50–85 %), y la pesada es la que importa. De ahí que la escalera termine cerca del top.
 * - Ribeiro et al. (2020, IJERPH 17(18), 6882): calentar con pocas reps y cargas bajas no alcanza
 *   para optimizar sentadilla y banca.
 *
 * Las cargas se redondean a la barra más pares de un mismo disco (por defecto 10 kg por lado, o sea
 * saltos de 20 kg), para no cargar y descargar discos chicos entre serie y serie. Es una heurística,
 * no una prescripción: no se registra y se puede ignorar.
 */

import type { Ejercicio, ItemSesion, SerieRegistro } from './db';
import { tieneCinturon } from './variantes';

export type SerieCalentamiento = {
  peso: number;
  reps: number;
  /** Discos por lado (todos del mismo peso); 0 es la barra sola. */
  porLado: number;
  /** Primera serie con cinto (solo en ejercicios con la variante "cinto"). */
  cinto: boolean;
};

export type OpcionesCalentamiento = {
  barra: number;
  disco: number;
  /** Primera carga de la escalera; para el peso muerto, la altura de la barra con discos grandes. */
  desde?: number | null;
  conCinto?: boolean;
  /** Básico (escalera completa, desde la barra) o secundario (dos series, sin barra). */
  prioritario?: boolean;
};

/** Fracción del top → reps. Las fracciones que redondean a la misma carga se funden. */
const ESCALERA: [number, number][] = [
  [0.5, 5],
  [0.7, 3],
  [0.85, 2],
];
const ESCALERA_SECUNDARIO: [number, number][] = [
  [0.55, 5],
  [0.8, 3],
];

/** A partir de qué fracción del top se ajusta el cinto. */
const UMBRAL_CINTO = 0.8;

export function calentamiento(top: number, o: OpcionesCalentamiento): SerieCalentamiento[] {
  const salto = 2 * o.disco;
  const redondear = (kg: number) => o.barra + Math.round((kg - o.barra) / salto) * salto;
  // La última de calentamiento no puede quedar pegada al top (ni igual, ni a menos de un cuarto de salto).
  const cabe = (kg: number) => kg <= top - salto / 4;

  const prioritario = o.prioritario ?? true;
  const inicio = Math.max(o.barra, o.desde != null ? redondear(o.desde) : o.barra);
  if (!cabe(inicio)) return [];

  const out: { peso: number; reps: number }[] = [];
  // Un básico arranca en la barra (o en `desde`); un secundario, ya caliente, va directo a la escalera.
  if (prioritario) out.push({ peso: inicio, reps: inicio === o.barra ? 8 : 5 });
  for (const [f, reps] of prioritario ? ESCALERA : ESCALERA_SECUNDARIO) {
    const peso = Math.max(inicio, redondear(top * f));
    if (peso > (out.at(-1)?.peso ?? 0) && cabe(peso)) out.push({ peso, reps });
  }

  const iCinto = o.conCinto ? out.findIndex((s) => s.peso >= top * UMBRAL_CINTO) : -1;
  return out.map((s, i) => ({ ...s, porLado: (s.peso - o.barra) / salto, cinto: i === iCinto }));
}

/**
 * El calentamiento que corresponde antes de una serie: solo en la primera de un ejercicio con barra
 * (no corporal ni accesorio), si todavía no se hizo ninguna y la serie tiene carga. Lo usan el play y
 * la notificación de la serie pendiente.
 */
export function calentamientoAntes(
  ej: Ejercicio,
  item: ItemSesion,
  serie: SerieRegistro,
  a: { barra: number; discoCalentamiento: number },
  /** La combinación de esa serie: de ella sale si lleva cinturón. El nivel sigue siendo el del slot. */
  suya: Ejercicio = ej,
): SerieCalentamiento[] {
  if (ej.corporal || ej.nivel === 'accesorio') return [];
  if (serie !== item.series[0] || item.series.some((s) => s.hecho) || serie.objetivo.peso == null) return [];
  return calentamiento(serie.objetivo.peso, {
    barra: a.barra,
    disco: a.discoCalentamiento,
    desde: ej.calentarDesde,
    conCinto: tieneCinturon(suya.variantes),
    prioritario: ej.nivel === 'basico',
  });
}
