import { db, nuevoId, type Ejercicio, type Nivel, type Plantilla, type Programa, type Salto, type Sesion } from './db';
import { asignarCargas, desplegar } from './carga';
import { e1rmDeSerie, e1rmsBase } from './calculos';
import { interpretar } from './prescripcion';
import { aplicarSugerencia } from './sugerencia';
import { combinacion, referencia } from './variantes';

export type Ajustes = {
  pesoCorporal: number;
  /** Salto mínimo de carga: los objetivos se redondean a esto. */
  incremento: number;
  /** Calentamiento: la barra y el único disco con que se arma (pares por lado). */
  barra: number;
  discoCalentamiento: number;
  tema: string;
  /**
   * Descanso en segundos por nivel. `superserie` es la pausa al pasar al otro ejercicio de una
   * superserie, y `cambio`, el tiempo entre el último set de un ejercicio y el primero del siguiente
   * (desarmar la barra, moverla, cargar discos).
   */
  descanso: Record<Nivel | 'superserie' | 'cambio', number>;
  sonido: boolean;
  vibracion: boolean;
  /** Notificación con la serie pendiente al dejar la app con una sesión abierta (lib/aviso.ts). */
  aviso: boolean;
  /** Que esa notificación incluya las series de calentamiento antes de la primera de trabajo. */
  avisoCalentamiento: boolean;
};

export const AJUSTES_INICIALES: Ajustes = {
  pesoCorporal: 79,
  incremento: 2.5,
  barra: 20,
  discoCalentamiento: 10,
  tema: 'sistema',
  // Barbell Medicine: 4–5 min en los compuestos pesados, 2–3 en los monoarticulares
  // (barbellmedicine.com/blog/rest-periods-during-training, act. 2026-03-17). El cambio de ejercicio
  // no tiene fuente: es una heurística propia, ajustable.
  descanso: { basico: 240, secundario: 180, accesorio: 120, superserie: 30, cambio: 300 },
  sonido: true,
  vibracion: true,
  aviso: true,
  avisoCalentamiento: true,
};

export async function leerAjustes(): Promise<Ajustes> {
  const fila = await db.ajustes.get('ajustes');
  const guardado = (fila?.valor as Partial<Ajustes>) ?? {};
  // Mezcla profunda en descanso: un ajuste guardado antes de que existiera una clave nueva no la borra.
  return { ...AJUSTES_INICIALES, ...guardado, descanso: { ...AJUSTES_INICIALES.descanso, ...(guardado.descanso ?? {}) } };
}

export async function guardarAjustes(a: Ajustes) {
  // Copia plana: lo que llega puede ser un proxy de $state, que IndexedDB no sabe clonar.
  await db.ajustes.put({ clave: 'ajustes', valor: JSON.parse(JSON.stringify(a)) });
}

/** Lo último que corrió la rotación del programa: una sesión cerrada o un salto, el más reciente. */
export function ultimoPaso(programa: Programa, sesiones: Sesion[], saltos: Salto[] = []): { plantillaId: string; salto: Salto | null } | null {
  const ses = sesiones
    .filter((s) => s.programaId === programa.id && s.fin != null)
    .sort((a, b) => b.inicio - a.inicio)[0];
  const sal = saltos.filter((s) => s.programaId === programa.id).sort((a, b) => b.ts - a.ts)[0];
  if (sal && (!ses || sal.ts > ses.inicio)) return { plantillaId: sal.plantillaId, salto: sal };
  return ses ? { plantillaId: ses.plantillaId, salto: null } : null;
}

/** La próxima plantilla de la rotación: la que sigue a la última sesión cerrada (o salteada) del programa. */
export function siguientePlantilla(programa: Programa, sesiones: Sesion[], saltos: Salto[] = []): Plantilla | null {
  const ps = programa.plantillas;
  if (!ps.length) return null;
  const ultimo = ultimoPaso(programa, sesiones, saltos);
  if (!ultimo) return ps[0];
  const i = ps.findIndex((p) => p.id === ultimo.plantillaId);
  return ps[(i + 1) % ps.length];
}

/** Saltear un día: la rotación sigue con el próximo. Se guardan los últimos 30, que alcanzan. */
export async function saltear(programa: Programa, plantilla: Plantilla, saltos: Salto[]) {
  const nuevo: Salto = { programaId: programa.id, plantillaId: plantilla.id, ts: Date.now() };
  await db.ajustes.put({ clave: 'saltos', valor: [...saltos, nuevo].slice(-30) });
}

export async function deshacerSalto(salto: Salto, saltos: Salto[]) {
  await db.ajustes.put({ clave: 'saltos', valor: saltos.filter((s) => s.ts !== salto.ts) });
}

/**
 * La plantilla sin sus slots opcionales. Un slot que queda conserva la superserie solo si sigue
 * teniendo con quién alternar: sacar el primero de un bloque deja al segundo como cabeza.
 */
export function sinOpcionales(plantilla: Plantilla): Plantilla {
  const slots: Plantilla['slots'] = [];
  let bloqueConAlguien = false;
  for (const s of plantilla.slots) {
    if (!s.superserie) bloqueConAlguien = false;
    if (s.opcional) continue;
    slots.push({ ...s, superserie: s.superserie && bloqueConAlguien });
    bloqueConAlguien = true;
  }
  return { ...plantilla, slots };
}

/**
 * Las combinaciones que pide una plantilla y todavía no existen como ejercicio. Hay que guardarlas al
 * empezar la sesión.
 */
export function combinacionesNuevas(plantilla: Plantilla, ejercicios: Map<string, Ejercicio>): Ejercicio[] {
  const nuevas = new Map<string, Ejercicio>();
  for (const slot of plantilla.slots) {
    const ej = ejercicios.get(slot.ejercicioId);
    const r = interpretar(slot.prescripcion);
    if (!ej || !r.ok) continue;
    for (const g of r.valor.grupos) {
      const c = combinacion(ej, g, ejercicios);
      if (!ejercicios.has(c.id)) nuevas.set(c.id, c);
    }
  }
  return [...nuevas.values()];
}

/** Cómo se calcula cada serie de un ítem, según su combinación. */
function porSerie(ej: Ejercicio, ejercicios: Map<string, Ejercicio>, sesiones: Sesion[], bw: number, excepto?: string) {
  const de = (s: { ejercicioId?: string }) => (s.ejercicioId && ejercicios.get(s.ejercicioId)) || ej;
  return {
    e1rms: (s: { ejercicioId?: string }) => e1rmsBase(de(s), sesiones, bw, excepto, referencia(de(s), ejercicios)),
    sugerencia: (s: { ejercicioId?: string }) => ({ ej: de(s), referencia: referencia(de(s), ejercicios) }),
  };
}

/** Arma la sesión a registrar a partir de una plantilla. */
export function armarSesion(
  programa: Programa,
  plantilla: Plantilla,
  ejercicios: Map<string, Ejercicio>,
  sesiones: Sesion[],
  ajustes: Ajustes,
  recortarBackoff: boolean,
): Sesion {
  const todos = new Map([...ejercicios, ...combinacionesNuevas(plantilla, ejercicios).map((e) => [e.id, e] as const)]);
  const items = plantilla.slots.flatMap((slot) => {
    const ej = ejercicios.get(slot.ejercicioId);
    const r = interpretar(slot.prescripcion);
    if (!ej || !r.ok) return [];
    const p = r.valor;
    // Protocolo de guardia: una back-off menos (la última serie del último grupo de back-off).
    if (recortarBackoff && p.grupos.length > 1) {
      const ult = p.grupos.at(-1)!;
      if (ult.series > 1) ult.series -= 1;
      else p.grupos.pop();
    }
    const series = desplegar(p).map((d) => {
      const c = combinacion(ej, p.grupos[d.grupo], todos);
      return { ...d, ...(c.id !== ej.id ? { ejercicioId: c.id } : {}), hecho: null };
    });
    const propios = porSerie(ej, todos, sesiones, ajustes.pesoCorporal);
    const ctx = {
      ...e1rmsBase(ej, sesiones, ajustes.pesoCorporal),
      corporal: ej.corporal,
      pesoCorporal: ajustes.pesoCorporal,
      incremento: ajustes.incremento,
    };
    return [
      {
        slotId: slot.id,
        ejercicioId: ej.id,
        prescripcion: slot.prescripcion,
        superserie: slot.superserie,
        series: aplicarSugerencia(
          asignarCargas(p, series, ctx, (s) => e1rmDeSerie(s, ej, ajustes.pesoCorporal), propios.e1rms),
          p.grupos,
          {
            ej,
            slotId: slot.id,
            prescripcion: slot.prescripcion,
            sesiones,
            pesoCorporal: ajustes.pesoCorporal,
            incremento: ajustes.incremento,
          },
          propios.sugerencia,
        ),
      },
    ];
  });
  return {
    id: nuevoId(),
    programaId: programa.id,
    plantillaId: plantilla.id,
    nombre: plantilla.nombre,
    inicio: Date.now(),
    fin: null,
    pesoCorporal: ajustes.pesoCorporal,
    nota: '',
    items,
  };
}

/** Recalcula los objetivos pendientes de un ítem con lo registrado hasta ahora (top → e1RM del día). */
export function recalcular(
  sesion: Sesion,
  i: number,
  ej: Ejercicio,
  sesiones: Sesion[],
  ajustes: Ajustes,
  ejercicios: Map<string, Ejercicio> = new Map([[ej.id, ej]]),
) {
  const item = sesion.items[i];
  const r = interpretar(item.prescripcion);
  if (!r.ok) return;
  const bw = sesion.pesoCorporal ?? ajustes.pesoCorporal;
  // Si la sesión recortó back-offs, el registro tiene menos series que la prescripción. No importa:
  // cada serie busca su grupo por índice.
  const p = r.valor;
  const propios = porSerie(ej, ejercicios, sesiones, bw, sesion.id);
  const ctx = {
    ...e1rmsBase(ej, sesiones, bw, sesion.id),
    corporal: ej.corporal,
    pesoCorporal: bw,
    incremento: ajustes.incremento,
  };
  item.series = aplicarSugerencia(
    asignarCargas(p, item.series, ctx, (s) => e1rmDeSerie(s, ej, bw), propios.e1rms),
    p.grupos,
    {
      ej,
      slotId: item.slotId,
      prescripcion: item.prescripcion,
      sesionId: sesion.id,
      sesiones,
      pesoCorporal: bw,
      incremento: ajustes.incremento,
    },
    propios.sugerencia,
  );
}

export type Paso = { item: number; serie: number };

/**
 * El orden en que se hacen las series. Los ítems en superserie con el anterior forman un bloque, y
 * dentro del bloque se alterna: dominada → curl → dominada → curl… Las miniseries de myo-reps y las
 * bajadas de un drop van pegadas a su serie: no esperan a que termine la ronda.
 */
export function orden(sesion: Sesion): Paso[] {
  const bloques: number[][] = [];
  sesion.items.forEach((it, i) => {
    if (it.superserie && bloques.length) bloques.at(-1)!.push(i);
    else bloques.push([i]);
  });
  const pasos: Paso[] = [];
  for (const b of bloques) {
    const rondas = b.map((i) => {
      const out: number[][] = [];
      sesion.items[i].series.forEach((s, j) => {
        if (s.tipo && out.length) out.at(-1)!.push(j);
        else out.push([j]);
      });
      return out;
    });
    const max = Math.max(...rondas.map((r) => r.length));
    for (let r = 0; r < max; r++)
      b.forEach((i, k) => {
        for (const serie of rondas[k][r] ?? []) pasos.push({ item: i, serie });
      });
  }
  return pasos;
}

/** ¿El ítem está en un bloque de superserie (como primero o como siguiente)? */
export function enSuperserie(sesion: Sesion, i: number): boolean {
  return sesion.items[i].superserie || !!sesion.items[i + 1]?.superserie;
}
