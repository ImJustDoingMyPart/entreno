/**
 * Lenguaje de prescripción: la notación del Excel, interpretada.
 *
 *   línea      := grupo ( ("," | ";") grupo )*  [ "#" nota ]
 *   grupo      := elemento+                      (en cualquier orden)
 *   elemento   := series-reps | "@" objetivo | carga | extra
 *   variantes  := ( ["sin"] palabra )*           (solo al final del grupo; "sin" quita una del ejercicio)
 *   palabra    := cinto | cinturón | pines | bloques | pausa | tempo N-N-N | barra alta | barra baja | agarre cerrado
 *   series-reps:= [N] "x" reps  |  reps         (sin "x" ni N: una serie)
 *   reps       := N [ "-" N ] [ "s" ] [ "+" ]  |  "amrap"  |  N "min" "amrap"   (todas las que salgan en N minutos)
 *                 con "s" son segundos que se sostiene la posición: "4x40s@8"
 *   objetivo   := rpe | carga                    ("@8" es RPE, "@70%" es carga)
 *   rpe        := D [ "-" D ]
 *   carga      := D "%" [ "ref" ]                (% del e1RM: del día, o de referencia con "ref")
 *               | ("+" | "-") D "%"              (relativo al peso del top del día)
 *               | D "kg"                         (absoluto; en un corporal, el lastre)
 *   extra      := "+myo" N "x" N                 (N miniseries de N reps con la misma carga)
 *               | "+drop" N "x" D "%"            (N bajadas de D % cada una, al fallo técnico)
 *               | "+cluster" N ["s"]             (pausa intraserie, en segundos)
 *
 * El decimal va con punto o con coma pegada a cifras ("62,5%"); la coma seguida de espacio o de
 * algo que no sea una cifra separa grupos.
 */

import { normal } from './variantes';

export type Rango = { min: number; max: number };

export type Carga =
  | { tipo: 'pct'; valor: number; base: 'dia' | 'ref' }
  | { tipo: 'rel'; valor: number }
  | { tipo: 'kg'; valor: number };

export type Extra =
  | { tipo: 'myo'; series: number; reps: number }
  | { tipo: 'drop'; veces: number; pct: number }
  | { tipo: 'cluster'; pausa: number };

export type Grupo = {
  series: number;
  /** null = AMRAP */
  reps: Rango | null;
  /** "8+": al menos 8 */
  alMenos: boolean;
  /** AMRAP con tiempo, en segundos: se registra el total de repeticiones. */
  tiempo?: number;
  /** Isométrica: `reps` son segundos sosteniendo la posición, no repeticiones. */
  segundos?: true;
  rpe: Rango | null;
  carga: Carga | null;
  extra: Extra | null;
  /** Variantes que este grupo suma a las del ejercicio, en su forma canónica. */
  variantes?: string[];
  /** Variantes del ejercicio que este grupo quita. */
  sin?: string[];
  texto: string;
};

export type Prescripcion = { grupos: Grupo[]; nota: string | null };

export type Resultado = { ok: true; valor: Prescripcion } | { ok: false; error: string };

const num = (s: string) => Number(s.replace(',', '.'));
const rango = (a: string, b?: string): Rango => ({ min: num(a), max: num(b ?? a) });

const D = String.raw`\d+(?:[.,]\d+)?`;
// El segundo número de un rango no puede ser una carga: en "3x5 -10%", el "-10%" es relativo al top.
const NO_CARGA = String.raw`(?![\d]|[.,]\d|\s*(?:%|kg))`;

// La "s" de los segundos sostenidos; "5 sin cinto" no la tiene.
const SEG = String.raw`(?:\s*(s)(?:eg)?(?![a-záéíóúñ]))?`;

// Las alternativas se prueban en este orden en cada posición (regex "sticky").
const REGLAS: { re: RegExp; tipo: string }[] = [
  { re: new RegExp(String.raw`\+myo\s*(\d+)\s*x\s*(\d+)`, 'iy'), tipo: 'myo' },
  { re: new RegExp(String.raw`\+drop\s*(\d+)\s*x\s*-?(${D})\s*%`, 'iy'), tipo: 'drop' },
  { re: new RegExp(String.raw`\+cluster\s*(\d+)\s*s?`, 'iy'), tipo: 'cluster' },
  { re: new RegExp(String.raw`(\d+)?\s*x\s*(?:(amrap)|(\d+)(?:\s*-\s*(\d+)${NO_CARGA})?${SEG}(\+)?)`, 'iy'), tipo: 'series' },
  { re: new RegExp(String.raw`@`, 'y'), tipo: 'arroba' },
  { re: new RegExp(String.raw`([+-])\s*(${D})\s*%`, 'y'), tipo: 'rel' },
  { re: new RegExp(String.raw`(${D})\s*%\s*(ref)?`, 'iy'), tipo: 'pct' },
  { re: new RegExp(String.raw`(${D})\s*kg`, 'iy'), tipo: 'kg' },
  { re: new RegExp(String.raw`(\d+)\s*min\s*amrap`, 'iy'), tipo: 'tiempo' },
  { re: new RegExp(String.raw`amrap`, 'iy'), tipo: 'amrap' },
  { re: new RegExp(String.raw`(${D})(?:\s*-\s*(${D})${NO_CARGA})?${SEG}(\+)?`, 'iy'), tipo: 'numero' },
];

function cargaDe(tipo: string, m: RegExpExecArray): Carga | null {
  if (tipo === 'rel') return { tipo: 'rel', valor: (m[1] === '-' ? -1 : 1) * num(m[2]) };
  if (tipo === 'pct') return { tipo: 'pct', valor: num(m[1]), base: m[2] ? 'ref' : 'dia' };
  if (tipo === 'kg') return { tipo: 'kg', valor: num(m[1]) };
  return null;
}

const VARIANTE = String.raw`(sin\s+)?(cinto|cinturón|cinturon|pines|bloques|pausa|tempo\s*\d+(?:-\d+)+|barra\s+alta|barra\s+baja|agarre\s+cerrado)(?![a-záéíóúñ])`;

/** Separa las variantes del final del grupo. Si después de la primera hay otra cosa, es un error. */
function partirVariantes(texto: string): { resto: string; variantes: string[]; sin: string[] } | string {
  const inicio = new RegExp(String.raw`(?<![a-záéíóúñ])` + VARIANTE, 'i').exec(texto);
  const out = { resto: inicio ? texto.slice(0, inicio.index) : texto, variantes: [] as string[], sin: [] as string[] };
  if (!inicio) return out;
  const re = new RegExp(String.raw`\s*` + VARIANTE, 'iy');
  let i = inicio.index;
  while (i < texto.length) {
    re.lastIndex = i;
    const m = re.exec(texto);
    if (!m) return `no entiendo "${texto.slice(i).trim()}": las variantes van al final del grupo`;
    const v = normal(m[2].replace(/^cinturon$/i, 'cinturón').replace(/^tempo\s*/i, 'tempo '));
    (m[1] ? out.sin : out.variantes).push(v);
    i = re.lastIndex;
  }
  return out;
}

function grupo(texto: string): Grupo | string {
  const g: Grupo = { series: 1, reps: null, alMenos: false, rpe: null, carga: null, extra: null, texto };
  let tieneReps = false;
  let tieneSeries = false;
  let trasArroba = false;
  let i = 0;
  const partes = partirVariantes(texto);
  if (typeof partes === 'string') return partes;
  if (partes.variantes.length) g.variantes = partes.variantes;
  if (partes.sin.length) g.sin = partes.sin;
  const cuerpo = partes.resto.trimEnd();

  while (i < cuerpo.length) {
    if (/\s/.test(cuerpo[i])) {
      i++;
      continue;
    }
    let hecho = false;
    for (const { re, tipo } of REGLAS) {
      re.lastIndex = i;
      const m = re.exec(cuerpo);
      if (!m) continue;

      if (trasArroba) {
        // Después de "@" solo vale un objetivo: carga o RPE.
        const c = cargaDe(tipo, m);
        if (c) g.carga = c;
        else if (tipo === 'numero' && !m[3] && !m[4]) g.rpe = rango(m[1], m[2]);
        else return `después de "@" va un RPE o una carga, no "${m[0]}"`;
        trasArroba = false;
      } else if (tipo === 'arroba') {
        trasArroba = true;
      } else if (tipo === 'series') {
        if (tieneSeries || tieneReps) return `repeticiones duplicadas en "${texto}"`;
        tieneSeries = tieneReps = true;
        if (m[1]) g.series = Number(m[1]);
        if (m[2]) g.reps = null;
        else {
          g.reps = rango(m[3], m[4]);
          if (m[5]) g.segundos = true;
          g.alMenos = !!m[6];
        }
      } else if (tipo === 'numero') {
        if (tieneReps) return `no sé qué es "${m[0]}" en "${texto}"`;
        tieneReps = true;
        g.reps = rango(m[1], m[2]);
        if (m[3]) g.segundos = true;
        g.alMenos = !!m[4];
      } else if (tipo === 'tiempo') {
        if (tieneReps) return `repeticiones duplicadas en "${texto}"`;
        tieneReps = true;
        g.reps = null;
        g.tiempo = Number(m[1]) * 60;
      } else if (tipo === 'amrap') {
        if (tieneReps) return `repeticiones duplicadas en "${texto}"`;
        tieneReps = true;
        g.reps = null;
      } else if (tipo === 'myo') {
        g.extra = { tipo: 'myo', series: Number(m[1]), reps: Number(m[2]) };
      } else if (tipo === 'drop') {
        g.extra = { tipo: 'drop', veces: Number(m[1]), pct: num(m[2]) };
      } else if (tipo === 'cluster') {
        g.extra = { tipo: 'cluster', pausa: Number(m[1]) };
      } else {
        const c = cargaDe(tipo, m);
        if (!c) return `no sé qué es "${m[0]}"`;
        if (g.carga) return `dos cargas en "${texto}"`;
        g.carga = c;
      }
      i = re.lastIndex;
      hecho = true;
      break;
    }
    if (!hecho) return `no entiendo "${cuerpo.slice(i)}"`;
  }

  if (trasArroba) return `falta el objetivo después de "@" en "${texto}"`;
  if (!tieneReps) return `faltan las repeticiones en "${texto}"`;
  if (g.segundos && g.extra) return `una serie en segundos no lleva técnica: "${texto}"`;
  if (g.segundos && g.carga?.tipo === 'pct') return `una serie en segundos no tiene e1RM: la carga va en kilos en "${texto}"`;
  if (g.series < 1) return `cero series en "${texto}"`;
  if (g.reps && g.reps.min > g.reps.max) return `rango de reps al revés en "${texto}"`;
  if (g.rpe && (g.rpe.min > g.rpe.max || g.rpe.max > 10)) return `RPE fuera de escala en "${texto}"`;
  return g;
}

export function interpretar(linea: string): Resultado {
  const [cuerpo, ...resto] = linea.split('#');
  const nota = resto.length ? resto.join('#').trim() || null : null;
  const trozos = cuerpo
    .split(/;|,(?!\d)/)
    .map((t) => t.trim())
    .filter(Boolean);
  if (!trozos.length) return { ok: false, error: 'prescripción vacía' };

  const grupos: Grupo[] = [];
  for (const t of trozos) {
    const g = grupo(t);
    if (typeof g === 'string') return { ok: false, error: g };
    grupos.push(g);
  }
  if (grupos[0].carga?.tipo === 'rel') return { ok: false, error: 'una carga relativa necesita un top antes' };
  return { ok: true, valor: { grupos, nota } };
}

/** El rol de un grupo dentro de la línea: el primero es el top si después vienen back-offs. */
export function rol(p: Prescripcion, i: number): 'top' | 'back-off' | 'series' {
  if (p.grupos.length === 1) return 'series';
  // Una segunda ronda al fallo o con técnica no es una back-off.
  if (i > 0 && (!p.grupos[i].reps || p.grupos[i].extra)) return 'series';
  return i === 0 ? 'top' : 'back-off';
}

const fmt = (n: number) => String(n).replace('.', ',');
const fmtRango = (r: Rango) => (r.min === r.max ? fmt(r.min) : `${fmt(r.min)}–${fmt(r.max)}`);

export function textoReps(g: Pick<Grupo, 'reps' | 'alMenos' | 'tiempo' | 'segundos'>): string {
  if (g.tiempo) return `AMRAP ${fmt(g.tiempo / 60)} min`;
  return g.reps ? fmtRango(g.reps) + (g.segundos ? ' s' : '') + (g.alMenos ? '+' : '') : 'AMRAP';
}

export function textoRpe(r: Rango | null): string {
  return r ? '@' + fmtRango(r) : '';
}

export function textoCarga(c: Carga | null): string {
  if (!c) return '';
  if (c.tipo === 'kg') return `${fmt(c.valor)} kg`;
  if (c.tipo === 'rel') return `${c.valor > 0 ? '+' : '−'}${fmt(Math.abs(c.valor))} % del top`;
  return `${fmt(c.valor)} %${c.base === 'ref' ? ' ref' : ''}`;
}

/** Descripción legible de un grupo, para la vista previa del editor. */
export function describir(g: Grupo): string {
  const partes = [`${g.series} × ${textoReps(g)}`];
  if (g.rpe) partes.push(textoRpe(g.rpe));
  if (g.carga) partes.push(textoCarga(g.carga));
  if (g.extra?.tipo === 'myo') partes.push(`+ myo ${g.extra.series} × ${g.extra.reps}`);
  if (g.extra?.tipo === 'drop') partes.push(`+ ${g.extra.veces} drops de −${fmt(g.extra.pct)} %`);
  if (g.extra?.tipo === 'cluster') partes.push(`cluster, ${g.extra.pausa} s`);
  partes.push(...(g.variantes ?? []), ...(g.sin ?? []).map((v) => `sin ${v}`));
  return partes.join(' ');
}

export { fmt, fmtRango };
