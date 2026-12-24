import type { SerieHecha, SerieRegistro } from './db';
import { textoReps, textoRpe } from './prescripcion';

export const kg = (n: number | null | undefined) =>
  n == null ? '—' : (Math.round(n * 100) / 100).toLocaleString('es-AR', { maximumFractionDigits: 2 });

/** Peso tal como se carga: en un corporal, "+15" o "−10" (asistido) o "PC" sin lastre. */
export function carga(n: number | null | undefined, corporal: boolean): string {
  if (n == null) return corporal ? 'PC' : '—';
  if (!corporal) return `${kg(n)} kg`;
  if (n === 0) return 'PC';
  return `PC ${n > 0 ? '+' : '−'}${kg(Math.abs(n))}`;
}

/** Con `segundos`, lo hecho es una posición sostenida: "40 s @8"; sin lastre, el cuerpo no se nombra. */
export function hecha(h: SerieHecha, corporal: boolean, segundos = false): string {
  if (segundos) return `${corporal ? (h.peso ? carga(h.peso, true) + ' × ' : '') : h.peso == null ? '' : carga(h.peso, false) + ' × '}${h.reps} s${h.rpe != null ? ' @' + kg(h.rpe) : ''}`;
  const peso = h.peso == null && !corporal ? '' : `${carga(h.peso, corporal)} × `;
  return `${peso}${h.reps}${h.rpe != null ? ' @' + kg(h.rpe) : ''}`;
}

export function objetivo(o: SerieRegistro['objetivo'], corporal: boolean): string {
  const base = `${textoReps(o)}${o.rpe ? ' ' + textoRpe(o.rpe) : ''}`;
  return o.peso == null || (o.segundos && corporal && o.peso === 0) ? base : `${base} → ${carga(o.peso, corporal)}`;
}

const DIAS = ['dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb'];

export function fecha(t: number | string): string {
  const d = typeof t === 'string' ? new Date(t + 'T00:00:00') : new Date(t);
  return `${DIAS[d.getDay()]} ${d.getDate()}/${d.getMonth() + 1}`;
}

export function reloj(seg: number): string {
  const s = Math.max(0, Math.round(seg));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  return h ? `${h}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}` : `${m}:${String(r).padStart(2, '0')}`;
}

/** "14:30" o "1:02:10" → segundos; null si no se entiende. */
export function aSegundos(txt: string): number | null {
  const partes = txt.trim().split(':').map(Number);
  if (!partes.length || partes.some((n) => !Number.isFinite(n) || n < 0)) return null;
  return partes.reduce((acc, n) => acc * 60 + n, 0);
}

export function ritmo(metros: number, seg: number): string {
  if (!metros || !seg) return '—';
  return `${reloj((seg / metros) * 1000)}/km`;
}

export const signo = (n: number | null, dec = 1) =>
  n == null ? '—' : `${n > 0 ? '+' : n < 0 ? '−' : '±'}${Math.abs(n).toFixed(dec).replace('.', ',')}`;
