import { redondear } from './carga';
import { apariciones, e1rmDeSerie } from './calculos';
import { fraccion } from './rpe';
import type { Grupo } from './prescripcion';
import type { Ejercicio, SerieRegistro, Sesion } from './db';

/**
 * Qué cargar en la próxima serie. Es la regla de progresión de *Train Smarter, Not Longer* (figs. 4.7
 * y 4.8) más el techo de RPE de la prescripción:
 *
 *   - Tope del rango en todas las series, sin pasar el RPE máximo → se sube un incremento.
 *   - Si no → misma carga, buscando una repetición más o menos RPE.
 *   - Un RPE máximo pasado por un punto o más → se baja (esto no está en el libro: repetir un RPE 10
 *     no sirve de nada).
 *
 * El AMRAP pide superar la marca de la vez anterior, con la misma carga. Clusters, drops y myo-reps
 * progresan por su serie principal.
 *
 * Cada slot progresa por su cuenta: la sentadilla del Día 1 no mira la del Día 3. Dentro de la sesión
 * todas las series de un grupo van con la misma carga, salvo que la anterior haya pasado el RPE máximo.
 */

export type Sugerencia = {
  /** Lo que se carga: en un corporal, el lastre. */
  peso: number | null;
  reps: number | null;
  motivo: string;
};

export type DatosSugerencia = {
  ej: Ejercicio;
  slotId: string;
  prescripcion: string;
  grupo: number;
  g: Grupo;
  /** Las series de hoy de este ítem. */
  hoy: SerieRegistro[];
  sesionId?: string;
  sesiones: Sesion[];
  pesoCorporal: number;
  incremento: number;
  /** La combinación de referencia de la familia: de ahí arranca una que no tiene historial. */
  referencia?: Ejercicio;
};

/**
 * Descuento al e1RM por cada repetición de distancia entre la serie de origen y la que se pide. La tabla
 * extrapola de más desde series largas: 137,5 × 8 @ 7,5 da 190 y el single limpio del autor está en
 * torno a 175 (Contexto de entrenamiento). Heurística declarada como tal, calibrada con ese único caso.
 */
const DESCUENTO_POR_REP = 0.015;

const hechas = (series: SerieRegistro[], grupo: number) => series.filter((s) => s.grupo === grupo && !s.tipo && s.hecho);

/** La mejor serie con e1RM, con las repeticiones de las que sale. */
function mejorSerie(series: SerieRegistro[], ej: Ejercicio, bw: number) {
  let mejor: { e1rm: number; reps: number } | null = null;
  for (const s of series) {
    const v = e1rmDeSerie(s, ej, bw);
    if (v != null && (!mejor || v > mejor.e1rm)) mejor = { e1rm: v, reps: s.hecho!.reps };
  }
  return mejor;
}

/**
 * El e1RM desde el que se calcula la primera vez: hoy, si no el historial, con su descuento y sin pasar la
 * referencia manual. Una combinación sin nada propio hace lo mismo con la referencia de su familia.
 */
function e1rmPrudente(d: DatosSugerencia, repsPedidas: number): number | null {
  const delHistorial = (ej: Ejercicio) => {
    for (const { sesion, item } of apariciones(ej.id, d.sesiones, d.sesionId)) {
      const m = mejorSerie(item.series, ej, sesion.pesoCorporal ?? d.pesoCorporal);
      if (m) return m;
    }
    return null;
  };
  let de = d.ej;
  let origen = mejorSerie(d.hoy, d.ej, d.pesoCorporal) ?? delHistorial(d.ej);
  if (!origen && d.ej.e1rmRef == null && d.referencia && d.referencia.id !== d.ej.id) {
    de = d.referencia;
    origen = delHistorial(de);
  }
  if (!origen) return de.e1rmRef;
  const v = origen.e1rm * (1 - Math.max(0, origen.reps - repsPedidas) * DESCUENTO_POR_REP);
  return de.e1rmRef ? Math.min(v, de.e1rmRef) : v;
}

/** La carga para la tabla, ya redondeada y en lo que se carga (en un corporal, el lastre). */
function aCargar(total: number, d: DatosSugerencia): number {
  return redondear(d.ej.corporal ? total - d.pesoCorporal : total, d.incremento);
}

/** La última vez que este slot, con esta prescripción, tuvo series hechas en este grupo. */
function vezDelSlot(d: DatosSugerencia) {
  for (const { sesion, item } of apariciones(d.ej.id, d.sesiones, d.sesionId)) {
    if (item.slotId !== d.slotId || item.prescripcion !== d.prescripcion) continue;
    const delGrupo = item.series.filter((s) => s.grupo === d.grupo && !s.tipo);
    const previas = delGrupo.filter((s) => s.hecho);
    if (previas.length) return { sesion, delGrupo, previas };
  }
  return null;
}

/** AMRAP, por repeticiones o por tiempo: la misma carga y una repetición más que la marca anterior. */
function sugerirAmrap(d: DatosSugerencia): Sugerencia {
  const ant = vezDelSlot(d);
  const marca = ant ? Math.max(...ant.previas.map((s) => s.hecho!.reps)) : null;
  const previo = hechas(d.hoy, d.grupo).at(-1)?.hecho ?? ant?.previas.at(-1)?.hecho;
  const peso = d.ej.cargaFija ?? previo?.peso ?? (d.ej.corporal ? 0 : null);
  if (marca == null) return { peso, reps: null, motivo: 'primera vez: esta es la marca para superar' };
  return { peso, reps: marca + 1, motivo: `superar las ${marca} de la vez anterior` };
}

/** Cuánto sube una posición sostenida de una sesión a la otra, en segundos. */
const PASO_SEGUNDOS = 5;

/** Isométrica: se progresa en segundos hasta el tope y ahí, en la variante; la tabla de RPE no la cubre. */
function sugerirSosten(d: DatosSugerencia, min: number, max: number, rpeMax: number | null): Sugerencia {
  const deHoy = hechas(d.hoy, d.grupo).at(-1)?.hecho;
  const ant = vezDelSlot(d);
  const peso = d.ej.cargaFija ?? deHoy?.peso ?? ant?.previas.at(-1)?.hecho?.peso ?? (d.ej.corporal ? 0 : null);
  if (deHoy) {
    if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax)
      return { peso, reps: Math.max(1, deHoy.reps - PASO_SEGUNDOS), motivo: `la serie anterior pasó de RPE ${rpeMax}` };
    return { peso, reps: deHoy.reps, motivo: 'lo mismo que la serie anterior' };
  }
  if (!ant) return { peso, reps: min, motivo: rpeMax == null ? 'primera vez' : 'primera vez: buscá una variante que dé esto' };
  const peor = Math.min(...ant.previas.map((s) => s.hecho!.reps));
  const rpes = ant.previas.map((s) => s.hecho!.rpe).filter((r): r is number => r != null);
  if (rpeMax != null && rpes.length && Math.max(...rpes) > rpeMax) return { peso, reps: Math.min(max, peor), motivo: 'los mismos segundos, buscando menos RPE' };
  if (ant.previas.length < ant.delGrupo.length) return { peso, reps: Math.min(max, peor), motivo: 'los mismos segundos: la vez anterior no se completó' };
  if (peor >= max) return { peso, reps: max, motivo: rpeMax == null ? 'lo mismo que la vez anterior' : 'tope alcanzado: probá una variante más difícil' };
  return { peso, reps: Math.min(max, peor + PASO_SEGUNDOS), motivo: 'unos segundos más que la vez anterior' };
}

/** Con una sola carga posible, lo único que progresa son las repeticiones. */
function sugerirFija(d: DatosSugerencia, peso: number, min: number, max: number, rpeMax: number | null): Sugerencia {
  const deHoy = hechas(d.hoy, d.grupo).at(-1)?.hecho;
  if (deHoy) {
    if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax) {
      return { peso, reps: Math.max(min, deHoy.reps - 1), motivo: `la serie anterior pasó de RPE ${rpeMax}` };
    }
    return { peso, reps: deHoy.reps, motivo: 'misma cantidad que la serie anterior' };
  }
  const ant = vezDelSlot(d);
  if (ant) {
    const repsPeor = Math.min(...ant.previas.map((s) => s.hecho!.reps));
    const rpes = ant.previas.map((s) => s.hecho!.rpe).filter((r): r is number => r != null);
    if (rpeMax != null && rpes.length && Math.max(...rpes) > rpeMax) return { peso, reps: repsPeor, motivo: 'mismas repeticiones, buscando menos RPE' };
    if (repsPeor >= max) return { peso, reps: max, motivo: 'tope del rango: esta carga ya está quedando chica' };
    return { peso, reps: repsPeor + 1, motivo: 'carga fija: una repetición más' };
  }
  let reps = min;
  // La marca más reciente en cualquier día vale más que la referencia manual.
  const reciente = apariciones(d.ej.id, d.sesiones, d.sesionId)
    .map(({ sesion, item }) => mejorSerie(item.series, d.ej, sesion.pesoCorporal ?? d.pesoCorporal))
    .find(Boolean);
  const unoRM = reciente?.e1rm ?? d.ej.e1rmRef;
  if (unoRM && rpeMax != null) {
    for (let r = max; r >= min; r--) {
      if (unoRM * fraccion(r, rpeMax) >= peso) {
        reps = r;
        break;
      }
    }
  }
  return { peso, reps, motivo: 'carga fija: primera vez' };
}

/** Sugerencia para las series pendientes de un grupo. Null si la prescripción no da para calcularla. */
export function sugerir(d: DatosSugerencia): Sugerencia | null {
  const { g, ej, grupo, incremento } = d;
  if (g.carga) return null;
  if (!g.reps) return sugerirAmrap(d);
  const { min, max } = g.reps;
  const rpeMax = g.rpe?.max ?? null;
  if (g.segundos) return sugerirSosten(d, min, max, rpeMax);
  if (ej.cargaFija != null) return sugerirFija(d, ej.cargaFija, min, max, rpeMax);

  // Dentro de la sesión: lo que acaba de salir manda.
  const deHoy = hechas(d.hoy, grupo).at(-1)?.hecho;
  if (deHoy) {
    const peso = deHoy.peso ?? 0;
    if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax) {
      const total = ej.corporal ? d.pesoCorporal + peso : peso;
      const unoRM = total / fraccion(deHoy.reps, deHoy.rpe);
      return {
        peso: Math.min(aCargar(unoRM * fraccion(deHoy.reps, rpeMax), d), peso - incremento),
        reps: deHoy.reps,
        motivo: `la serie anterior pasó de RPE ${rpeMax}`,
      };
    }
    return { peso, reps: deHoy.reps, motivo: 'misma carga que la serie anterior' };
  }

  // La vez anterior en este mismo slot, con esta misma prescripción.
  const ant = vezDelSlot(d);
  if (ant) {
    const { sesion, delGrupo, previas } = ant;
    const bw = sesion.pesoCorporal ?? d.pesoCorporal;
    const peso = Math.max(...previas.map((s) => s.hecho!.peso ?? 0));
    const rpes = previas.map((s) => s.hecho!.rpe).filter((r): r is number => r != null);
    const rpePeor = rpes.length ? Math.max(...rpes) : null;
    const repsPeor = Math.min(...previas.map((s) => s.hecho!.reps));
    const completa = previas.length === delGrupo.length && previas.every((s) => (s.hecho!.peso ?? 0) === peso);
    const e1rms = previas.map((s) => e1rmDeSerie(s, ej, bw)).filter((v): v is number => v != null);

    if (rpeMax != null && rpePeor != null && rpePeor >= rpeMax + 1 && e1rms.length) {
      return {
        peso: Math.min(aCargar(Math.min(...e1rms) * fraccion(max, rpeMax), d), peso - incremento),
        reps: max,
        motivo: `la vez anterior llegó a RPE ${String(rpePeor).replace('.', ',')}`,
      };
    }
    if (!completa) return { peso, reps: Math.min(max, repsPeor + 1), motivo: 'misma carga: la vez anterior no se completó' };
    if (repsPeor < max) return { peso, reps: Math.min(max, repsPeor + 1), motivo: 'misma carga, una repetición más' };
    if (rpeMax != null && rpePeor != null && rpePeor > rpeMax) return { peso, reps: max, motivo: 'misma carga, buscando menos RPE' };

    // Tope alcanzado: se sube y se apunta a las repeticiones que da la tabla para el RPE máximo.
    const nueva = peso + incremento;
    const total = ej.corporal ? bw + nueva : nueva;
    const unoRM = e1rms.length ? Math.max(...e1rms) : null;
    let reps = min;
    if (unoRM && rpeMax != null) {
      for (let r = max; r >= min; r--) {
        if (unoRM * fraccion(r, rpeMax) >= total) {
          reps = r;
          break;
        }
      }
    }
    return { peso: nueva, reps, motivo: 'tope del rango la vez anterior: sube la carga' };
  }

  // Primera vez con esta prescripción: la tabla, en el extremo prudente (más reps, menos RPE).
  const base = g.rpe ? e1rmPrudente(d, max) : null;
  if (base == null) {
    return { peso: null, reps: max, motivo: 'primera vez: buscá la carga que dé esto' };
  }
  // En un corporal la tabla puede dar un lastre negativo (flexiones a 20 reps): eso sería pedir asistencia.
  const carga = aCargar(base * fraccion(max, g.rpe!.min), d);
  return { peso: ej.corporal ? Math.max(0, carga) : carga, reps: max, motivo: 'primera vez: calculada con tu e1RM, con margen' };
}

/** Pone la sugerencia como objetivo de las series pendientes: si no, la app mostraría dos pesos distintos. */
export function aplicarSugerencia(
  series: SerieRegistro[],
  grupos: Grupo[],
  d: Omit<DatosSugerencia, 'grupo' | 'g' | 'hoy'>,
  /** La combinación de cada serie con su referencia; sin esto, todas son `d.ej`. */
  propios?: (s: SerieRegistro) => Pick<DatosSugerencia, 'ej' | 'referencia'>,
): SerieRegistro[] {
  let ultima: number | null = null;
  return series.map((s) => {
    if (s.hecho) {
      ultima = s.hecho.peso;
      return s;
    }
    // Las myo-reps van con la carga de su serie; el drop ya trae la suya.
    if (s.tipo === 'myo') return ultima == null ? s : { ...s, objetivo: { ...s.objetivo, peso: ultima } };
    if (s.tipo) return s;
    const g = grupos[s.grupo];
    const hoy = series.filter((x) => x.ejercicioId === s.ejercicioId);
    const sug = g ? sugerir({ ...d, ...propios?.(s), grupo: s.grupo, g, hoy }) : null;
    const salida = sug?.peso == null ? s : { ...s, objetivo: { ...s.objetivo, peso: sug.peso } };
    ultima = salida.objetivo.peso;
    return salida;
  });
}
