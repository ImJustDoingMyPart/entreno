import type { Ejercicio } from './db';

/**
 * Variantes como modificadores de un básico (especificación, sección 3). Se guardan como texto en
 * `Ejercicio.variantes`; acá vive el catálogo de casillas, la comparación y la resolución de una
 * combinación al ejercicio de la familia que la tiene ("sentadilla" + pines → "Sentadilla con pines").
 */

/** Las casillas que se ofrecen siempre. Tempo lleva su valor: se guarda como "tempo 0-0-2". */
export const CATALOGO = ['cinturón', 'pines', 'bloques', 'pausa', 'tempo', 'barra alta', 'barra baja', 'agarre cerrado'] as const;

/** Se excluyen entre sí: marcar una desmarca la otra. */
const EXCLUYENTES: string[][] = [['barra alta', 'barra baja']];

/** Forma canónica para comparar: minúsculas, espacios simples, "cinto" es el cinturón. */
export function normal(v: string): string {
  const x = v.trim().toLowerCase().replace(/\s+/g, ' ');
  return x === 'cinto' ? 'cinturón' : x;
}

/** La casilla a la que pertenece una variante: "tempo 0-0-2" → "tempo". */
export const casilla = (v: string): string => (/^tempo\b/.test(normal(v)) ? 'tempo' : normal(v));

export const tieneCinturon = (vs: string[]) => vs.some((v) => casilla(v) === 'cinturón');

/** Marca o desmarca una casilla, respetando las excluyentes. `valor` solo cuenta para tempo. */
export function alternar(vs: string[], c: string, valor = ''): string[] {
  const resto = vs.filter((v) => casilla(v) !== c);
  if (resto.length < vs.length) return resto;
  const fuera = EXCLUYENTES.find((par) => par.includes(c))?.filter((x) => x !== c) ?? [];
  const sin = resto.filter((v) => !fuera.includes(casilla(v)));
  return [...sin, c === 'tempo' && valor.trim() ? `tempo ${valor.trim()}` : c];
}

export function mismas(a: string[], b: string[]): boolean {
  const x = new Set(a.map(normal));
  const y = new Set(b.map(normal));
  return x.size === y.size && [...x].every((v) => y.has(v));
}

/** La raíz de la familia: el básico del que cuelga, o el propio ejercicio. */
export const raiz = (ej: Ejercicio, todos: Map<string, Ejercicio>): Ejercicio =>
  (ej.padreId && todos.get(ej.padreId)) || ej;

export const familia = (r: Ejercicio, todos: Iterable<Ejercicio>): Ejercicio[] => [
  r,
  ...[...todos].filter((e) => e.padreId === r.id && !e.archivado),
];

/**
 * El ejercicio de la familia con exactamente esas variantes, si existe. El cinturón cuenta: con y sin
 * cinto son dos combinaciones, cada una con su historial (decidido el 2026-12-05).
 */
export const resolver = (r: Ejercicio, vs: string[], todos: Iterable<Ejercicio>): Ejercicio | null =>
  familia(r, todos).find((e) => mismas(e.variantes, vs)) ?? null;

/** Nombre para una combinación nueva, relativo a la raíz: "Sentadilla con pausa, sin barra baja". */
export function nombrar(r: Ejercicio, vs: string[]): string {
  const base = new Set(r.variantes.map(normal));
  const nuevas = vs.map(normal).filter((v) => !base.has(v));
  const cubiertas = new Set(nuevas.flatMap((v) => EXCLUYENTES.find((p) => p.includes(casilla(v))) ?? []));
  const quitadas = [...base].filter((v) => !vs.map(normal).includes(v) && !cubiertas.has(casilla(v)));
  const y = (xs: string[]) => xs.join(', ').replace(/, ([^,]*)$/, ' y $1');
  const partes = [nuevas.length ? `con ${y(nuevas)}` : '', quitadas.length ? `sin ${y(quitadas)}` : ''].filter(Boolean);
  return partes.length ? `${r.nombre} ${partes.join(', ')}` : r.nombre;
}

/** La variante nueva hereda de la raíz lo que es del movimiento; el e1RM arranca de cero (sección 3). */
export const derivar = (r: Ejercicio, vs: string[], id: string): Ejercicio => ({
  id,
  nombre: nombrar(r, vs),
  nivel: r.nivel === 'accesorio' ? 'accesorio' : 'secundario',
  padreId: r.id,
  variantes: vs,
  corporal: r.corporal,
  musculos: { ...r.musculos },
  e1rmRef: null,
  calentarDesde: r.calentarDesde ?? null,
});

/** Casillas a mostrar para una familia: el catálogo más lo que ya usen sus ejercicios. */
export function casillas(fam: Ejercicio[]): string[] {
  const extra = fam.flatMap((e) => e.variantes.map(casilla)).filter((c) => !(CATALOGO as readonly string[]).includes(c));
  return [...CATALOGO, ...new Set(extra)];
}

/** Las variantes de un grupo aplicadas sobre las del ejercicio del slot. */
export function aplicar(base: string[], g: { variantes?: string[]; sin?: string[] }): string[] {
  let vs = base.filter((v) => !(g.sin ?? []).some((q) => casilla(q) === casilla(v)));
  for (const v of g.variantes ?? []) {
    const c = casilla(v);
    if (vs.some((x) => normal(x) === v)) continue;
    const fuera = [c, ...(EXCLUYENTES.find((par) => par.includes(c)) ?? [])];
    vs = [...vs.filter((x) => !fuera.includes(casilla(x))), v];
  }
  return vs;
}

/**
 * El ejercicio de un grupo: el del slot si sus variantes no cambian nada; si no, el de la familia con esa
 * combinación, y si no existe, uno nuevo. El id sale de la raíz y de las variantes, así que armar dos
 * veces la misma combinación da el mismo ejercicio y guardarlo de nuevo no duplica nada.
 */
export function combinacion(ej: Ejercicio, g: { variantes?: string[]; sin?: string[] }, todos: Map<string, Ejercicio>): Ejercicio {
  const vs = aplicar(ej.variantes, g);
  if (mismas(vs, ej.variantes)) return ej;
  const r = raiz(ej, todos);
  const id = [r.id, ...vs.map(normal).sort()].join('+');
  return resolver(r, vs, todos.values()) ?? todos.get(id) ?? derivar(r, vs, id);
}

/** La combinación de referencia de la familia: la que eligió el usuario en el básico, o el básico. */
export function referencia(ej: Ejercicio, todos: Map<string, Ejercicio>): Ejercicio {
  const r = raiz(ej, todos);
  return (r.referenciaId && todos.get(r.referenciaId)) || r;
}
