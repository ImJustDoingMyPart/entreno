import type { DiaEstres, Sesion } from './db';
import { fechaLocal } from './calculos';

/**
 * Día estresante (especificación, sección 7), con el protocolo de guardia del autor como reglas.
 * Una guardia es una jornada de 20 h o más; una jornada larga, de 10 a 20 h.
 */

export const GUARDIA = 20;
export const JORNADA_LARGA = 10;

export type Aviso = { nivel: 'alto' | 'medio' | 'info'; texto: string };

export type Estado = {
  avisos: Aviso[];
  /** La próxima sesión de fuerza saca una back-off por ejercicio. */
  recortarBackoff: boolean;
  /** Calidad de running prohibida hoy (menos de 48 h desde el fin de una guardia). */
  sinCalidad: boolean;
  /** Hubo guardia en los últimos 7 días. */
  semanaConGuardia: boolean;
  /** Día de guardia, día siguiente o jornada larga de hoy: no se entrena. */
  noSeEntrena: boolean;
};

export const hoyStr = () => fechaLocal(new Date());

const dia = 86_400_000;
const aFecha = (s: string) => new Date(s + 'T00:00:00').getTime();

export function evaluar(estres: DiaEstres[], sesiones: Sesion[], hoy = new Date()): Estado {
  const hoyStr = fechaLocal(hoy);
  const hoyT = aFecha(hoyStr);
  const avisos: Aviso[] = [];
  let recortarBackoff = false;
  let sinCalidad = false;
  let semanaConGuardia = false;
  let noSeEntrena = false;

  const recientes = estres.filter((e) => hoyT - aFecha(e.fecha) <= 7 * dia && aFecha(e.fecha) <= hoyT);
  const fuerzaDesde = (fecha: string) => sesiones.some((s) => s.fin != null && s.inicio >= aFecha(fecha) + dia);

  for (const e of recientes.sort((a, b) => b.fecha.localeCompare(a.fecha))) {
    const dias = Math.round((hoyT - aFecha(e.fecha)) / dia);
    if (e.horas >= GUARDIA) {
      if (dias <= 1) noSeEntrena = true;
      if (dias <= 6) semanaConGuardia = true;
      if (dias === 0) avisos.push({ nivel: 'alto', texto: 'Día de guardia: hoy no se entrena.' });
      else if (dias === 1) avisos.push({ nivel: 'alto', texto: 'Día después de la guardia: recuperación. Como mucho, trote muy suave 20–30 min.' });
      // La guardia termina al día siguiente de empezar: 48 h desde ahí son dos días más.
      if (dias <= 2) sinCalidad = true;
      if (dias >= 1 && !fuerzaDesde(e.fecha)) recortarBackoff = true;
    } else if (e.horas >= JORNADA_LARGA) {
      if (dias === 0) {
        noSeEntrena = true;
        avisos.push({ nivel: 'alto', texto: `Jornada de ${e.horas} h: hoy no se entrena.` });
      }
      else if (dias === 1 && e.sueno != null && e.sueno < 7 && !fuerzaDesde(e.fecha)) recortarBackoff = true;
    }
  }

  if (recortarBackoff)
    avisos.push({ nivel: 'medio', texto: 'Primera sesión de fuerza después de la guardia: una back-off menos por ejercicio.' });
  if (sinCalidad) avisos.push({ nivel: 'medio', texto: 'Running: hasta pasadas 48 h de la guardia, solo sesiones suaves y acortadas.' });

  // Sin duplicados (dos guardias en la semana repetirían el aviso semanal).
  const vistos = new Set<string>();
  return {
    avisos: avisos.filter((a) => (vistos.has(a.texto) ? false : (vistos.add(a.texto), true))),
    recortarBackoff,
    sinCalidad,
    semanaConGuardia,
    noSeEntrena,
  };
}
