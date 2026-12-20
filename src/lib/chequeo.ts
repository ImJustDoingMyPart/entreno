import type { Carrera, Chequeo, Sesion } from './db';
import { fechaLocal } from './calculos';
import type { Aviso } from './estres';

/** A partir de este valor de agujetas, la sesión exigente de running se posterga (Programa de running). */
export const UMBRAL_AGUJETAS = 6;

function ayerDe(hoy: Date): string {
  const d = new Date(hoy);
  d.setDate(d.getDate() - 1);
  return fechaLocal(d);
}

/** ¿Qué se hizo ayer? Para la pregunta del día siguiente. */
export function actividadDeAyer(sesiones: Sesion[], carreras: Carrera[], hoy = new Date()): string[] {
  const ayer = ayerDe(hoy);
  return [
    ...sesiones.filter((s) => s.fin != null && fechaLocal(new Date(s.inicio)) === ayer).map((s) => s.nombre),
    ...carreras.filter((c) => c.fecha === ayer).map((c) => `carrera ${c.tipo === 'facil' ? 'fácil' : c.tipo}`),
  ];
}

/** Se pregunta si ayer hubo fuerza o carrera y hoy todavía no se contestó ni se descartó. */
export function toca(chequeos: Chequeo[], sesiones: Sesion[], carreras: Carrera[], hoy = new Date()): boolean {
  const hoyStr = fechaLocal(hoy);
  if (chequeos.some((c) => c.fecha === hoyStr)) return false;
  return actividadDeAyer(sesiones, carreras, hoy).length > 0;
}

export function deHoy(chequeos: Chequeo[], hoy = new Date()): Chequeo | null {
  const c = chequeos.find((x) => x.fecha === fechaLocal(hoy));
  return c && !c.descartado ? c : null;
}

/** Lo que la respuesta de hoy cambia del día. */
export function avisos(chequeos: Chequeo[], hoy = new Date()): { avisos: Aviso[]; sinCalidad: boolean } {
  const c = deHoy(chequeos, hoy);
  const out: Aviso[] = [];
  let sinCalidad = false;
  if (c?.agujetas != null && c.agujetas >= UMBRAL_AGUJETAS) {
    sinCalidad = true;
    out.push({ nivel: 'medio', texto: `Agujetas de ${c.agujetas}/10: la sesión exigente de running se posterga. Hoy va la suave que sigue, o descanso.` });
  }
  if (c?.agujetas != null && c.agujetas > 0 && c.zonas.includes('aductores'))
    out.push({ nivel: 'alto', texto: 'Agujetas en los aductores: es la única condición en la que apareció el pinchazo. Sentadilla con cuidado.' });
  if (c?.recuperacion != null && c.recuperacion <= 3)
    out.push({ nivel: 'medio', texto: `Recuperación de ${c.recuperacion}/10. El RPE baja las cargas solo; el volumen no se ajusta solo.` });
  return { avisos: out, sinCalidad };
}
