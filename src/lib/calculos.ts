import { e1rm, rpeEsperado } from './rpe';
import type { Ejercicio, ItemSesion, SerieRegistro, Sesion } from './db';

/** Carga total de una serie hecha (en un corporal, peso corporal + lastre). */
export function totalHecho(s: SerieRegistro, ej: Ejercicio, pesoCorporal: number): number | null {
  if (!s.hecho || s.hecho.peso == null) return null;
  return ej.corporal ? pesoCorporal + s.hecho.peso : s.hecho.peso;
}

/** e1RM de una serie: hace falta peso, reps y RPE. Las miniseries de myo y los drops no cuentan. */
export function e1rmDeSerie(s: SerieRegistro, ej: Ejercicio, pesoCorporal: number): number | null {
  // Un AMRAP con tiempo se registra como total: 80 flexiones no son una serie de 80. Y 40 s no son 40 reps.
  if (s.tipo || s.objetivo.tiempo || s.objetivo.segundos || !s.hecho || s.hecho.rpe == null || s.hecho.reps < 1) return null;
  const total = totalHecho(s, ej, pesoCorporal);
  return total == null || total <= 0 ? null : e1rm(total, s.hecho.reps, s.hecho.rpe);
}

export function mejorE1rm(item: ItemSesion, ej: Ejercicio, pesoCorporal: number): number | null {
  const vals = item.series.map((s) => e1rmDeSerie(s, ej, pesoCorporal)).filter((x): x is number => x != null);
  return vals.length ? Math.max(...vals) : null;
}

/** Sesiones cerradas, de la más reciente a la más vieja. */
export function cerradas(sesiones: Sesion[]): Sesion[] {
  return sesiones.filter((s) => s.fin != null).sort((a, b) => b.inicio - a.inicio);
}

export type Aparicion = { sesion: Sesion; item: ItemSesion };

/**
 * Cada vez que se hizo un ejercicio, de la más reciente a la más vieja. El ítem que devuelve trae solo
 * las series de esa combinación: un slot puede mezclar varias.
 */
export function apariciones(ejercicioId: string, sesiones: Sesion[], excepto?: string): Aparicion[] {
  const out: Aparicion[] = [];
  for (const sesion of cerradas(sesiones)) {
    if (sesion.id === excepto) continue;
    for (const item of sesion.items) {
      const series = item.series.filter((s) => (s.ejercicioId ?? item.ejercicioId) === ejercicioId);
      if (series.some((s) => s.hecho))
        out.push({ sesion, item: series.length === item.series.length ? item : { ...item, series } });
    }
  }
  return out;
}

/**
 * La vez anterior de un ejercicio en el mismo día de la rotación: las sentadillas del viernes se
 * comparan con las del viernes pasado, no con las del lunes. Primero el mismo slot (si el día tiene el
 * ejercicio dos veces, cada uno con el suyo); si el slot es nuevo, cualquier aparición en ese día. Si
 * nunca se hizo en ese día, no hay vez anterior.
 */
export function vezAnterior(
  ejercicioId: string,
  sesiones: Sesion[],
  donde: { plantillaId: string; slotId: string },
  excepto?: string,
): Aparicion | null {
  const delDia = apariciones(ejercicioId, sesiones, excepto).filter((a) => a.sesion.plantillaId === donde.plantillaId);
  return delDia.find((a) => a.item.slotId === donde.slotId) ?? delDia[0] ?? null;
}

/** El último e1RM del historial, o null si nunca se registró una serie con RPE. */
export function e1rmUltimo(
  ej: Ejercicio,
  sesiones: Sesion[],
  pesoCorporal: number,
  excepto?: string,
): number | null {
  for (const { sesion, item } of apariciones(ej.id, sesiones, excepto)) {
    const v = mejorE1rm(item, ej, sesion.pesoCorporal ?? pesoCorporal);
    if (v != null) return v;
  }
  return null;
}

/**
 * Los dos e1RM de partida de un ejercicio: el fijo (con respaldo en el historial) y el último. Una
 * combinación sin ninguno de los dos arranca de los de la referencia de su familia.
 */
export function e1rmsBase(
  ej: Ejercicio,
  sesiones: Sesion[],
  pesoCorporal: number,
  excepto?: string,
  referencia?: Ejercicio,
): { e1rmRef: number | null; e1rmUltimo: number | null } {
  const ultimo = e1rmUltimo(ej, sesiones, pesoCorporal, excepto);
  if (ultimo == null && ej.e1rmRef == null && referencia && referencia.id !== ej.id)
    return e1rmsBase(referencia, sesiones, pesoCorporal, excepto);
  return { e1rmRef: ej.e1rmRef ?? ultimo, e1rmUltimo: ultimo ?? ej.e1rmRef };
}

export type PuntoE1rm = { fecha: number; e1rm: number };

export function serieE1rm(ej: Ejercicio, sesiones: Sesion[], pesoCorporal: number): PuntoE1rm[] {
  return apariciones(ej.id, sesiones)
    .map(({ sesion, item }) => ({ fecha: sesion.inicio, e1rm: mejorE1rm(item, ej, sesion.pesoCorporal ?? pesoCorporal) }))
    .filter((p): p is PuntoE1rm => p.e1rm != null)
    .reverse();
}

/** Lunes de la semana de una fecha, como clave 'aaaa-mm-dd'. */
export function semanaDe(t: number): string {
  const d = new Date(t);
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
  return fechaLocal(d);
}

export function fechaLocal(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Series por músculo en una semana, con conteo fraccional (1 directo, 0,5 indirecto). */
export function volumenSemanal(sesiones: Sesion[], ejercicios: Map<string, Ejercicio>, semana: string) {
  const vol: Record<string, number> = {};
  for (const s of cerradas(sesiones)) {
    if (semanaDe(s.inicio) !== semana) continue;
    for (const item of s.items) {
      const ej = ejercicios.get(item.ejercicioId);
      if (!ej) continue;
      // Las miniseries de myo-reps cuentan juntas como una serie más, no como una cada una.
      const n = item.series.filter((x) => x.hecho && !x.tipo).length + (item.series.some((x) => x.tipo === 'myo' && x.hecho) ? 1 : 0);
      for (const [m, f] of Object.entries(ej.musculos)) vol[m] = (vol[m] ?? 0) + n * f;
    }
  }
  return vol;
}

const medio = (r: { min: number; max: number }) => (r.min + r.max) / 2;

export type Desvio = {
  /** RPE hecho menos RPE pedido, promedio; positivo = más duro de lo prescrito. */
  rpe: number | null;
  /** Reps hechas menos reps pedidas (centro del rango), promedio. */
  reps: number | null;
  /** En las series con carga por %: RPE hecho menos el que predice la tabla con el e1RM del día. */
  contraTabla: number | null;
  n: number;
};

/** Desvíos entre lo prescrito y lo hecho, por rol del grupo (top / back-off), en las últimas sesiones. */
export function desvios(ej: Ejercicio, sesiones: Sesion[], pesoCorporal: number, ultimas = 6) {
  const acum = { top: [] as SerieRegistro[], backoff: [] as SerieRegistro[] };
  const tabla: number[] = [];
  for (const { sesion, item } of apariciones(ej.id, sesiones).slice(0, ultimas)) {
    const bw = sesion.pesoCorporal ?? pesoCorporal;
    const e1Dia = Math.max(0, ...item.series.filter((s) => s.grupo === 0).map((s) => e1rmDeSerie(s, ej, bw) ?? 0));
    for (const s of item.series) {
      if (!s.hecho || s.tipo) continue;
      (s.grupo > 0 ? acum.backoff : acum.top).push(s);
      const total = totalHecho(s, ej, bw);
      if (s.grupo > 0 && e1Dia > 0 && total && !s.objetivo.segundos && s.hecho.rpe != null)
        tabla.push(s.hecho.rpe - rpeEsperado(total, s.hecho.reps, e1Dia));
    }
  }
  const prom = (xs: number[]) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : null);
  const resumen = (xs: SerieRegistro[], conTabla: boolean): Desvio => ({
    rpe: prom(xs.filter((s) => s.objetivo.rpe && s.hecho?.rpe != null).map((s) => s.hecho!.rpe! - medio(s.objetivo.rpe!))),
    reps: prom(xs.filter((s) => s.objetivo.reps && !s.objetivo.segundos).map((s) => s.hecho!.reps - medio(s.objetivo.reps!))),
    contraTabla: conTabla ? prom(tabla) : null,
    n: xs.length,
  });
  return { top: resumen(acum.top, false), backoff: resumen(acum.backoff, true) };
}

/** Señales de fatiga: e1RM que cae varias sesiones seguidas, RPE que sube a igual carga. */
export function senalesFatiga(ej: Ejercicio, sesiones: Sesion[], pesoCorporal: number): string[] {
  const out: string[] = [];
  const pts = serieE1rm(ej, sesiones, pesoCorporal).slice(-4);
  if (pts.length === 4 && pts.every((p, i) => i === 0 || p.e1rm < pts[i - 1].e1rm))
    out.push('el e1RM cayó tres sesiones seguidas');

  const tops = apariciones(ej.id, sesiones)
    .slice(0, 3)
    .map(({ item }) => item.series.find((s) => s.grupo === 0 && s.hecho && !s.tipo)?.hecho)
    .filter((h) => h && h.peso != null && h.rpe != null);
  if (tops.length === 3) {
    const [c, b, a] = tops as NonNullable<(typeof tops)[number]>[];
    if (a.peso === b.peso && b.peso === c.peso && a.reps === c.reps && c.rpe! > b.rpe! && b.rpe! > a.rpe!)
      out.push('el RPE del top sube con la misma carga');
  }
  return out;
}
