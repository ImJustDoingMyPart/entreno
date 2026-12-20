import type { Vuelta } from './db';
import { fechaLocal } from './calculos';

/**
 * Importación de carreras desde el reloj. Solo FIT: de los tres formatos que exporta Zepp es el único
 * que trae el resumen de la sesión y las vueltas con su pulso (el TCX junta todo en una sola vuelta y
 * el GPX trae solo los puntos). Cotejado con un export real de un Amazfit Active 2 (2026-10-04).
 *
 * El SDK de Garmin pesa, así que se carga recién al importar.
 */

export type Importada = {
  fecha: string;
  /** Metros que midió el reloj. Sin GPS (cinta) es una estimación del acelerómetro. */
  distancia: number;
  /** Segundos de cronómetro: sin las pausas. */
  tiempo: number;
  fc: { media: number; max: number } | null;
  vueltas: Vuelta[];
  gps: boolean;
};

type Mensajes = {
  sessionMesgs?: Record<string, unknown>[];
  lapMesgs?: Record<string, unknown>[];
  recordMesgs?: Record<string, unknown>[];
};

const num = (x: unknown): number | null => (typeof x === 'number' && Number.isFinite(x) ? x : null);

/** Del árbol de mensajes del SDK a lo que se guarda. Separada de la lectura para poder probarla. */
export function resumirFit(m: Mensajes): Importada {
  const s = m.sessionMesgs?.[0];
  if (!s) throw new Error('El archivo no trae una sesión de entrenamiento.');
  if (s.sport !== 'running') throw new Error(`El archivo es de ${String(s.sport ?? 'otro deporte')}, no de correr.`);
  const inicio = s.startTime instanceof Date ? s.startTime : null;
  const distancia = num(s.totalDistance);
  const tiempo = num(s.totalTimerTime) ?? num(s.totalElapsedTime);
  if (!inicio || distancia == null || tiempo == null) throw new Error('A la sesión le falta inicio, distancia o tiempo.');
  const media = num(s.avgHeartRate);
  const max = num(s.maxHeartRate);
  const vueltas = (m.lapMesgs ?? []).map((l) => ({
    distancia: num(l.totalDistance) ?? 0,
    tiempo: num(l.totalTimerTime) ?? num(l.totalElapsedTime) ?? 0,
    fc: num(l.avgHeartRate),
  }));
  const gps = s.subSport !== 'treadmill' && (m.recordMesgs ?? []).some((r) => r.positionLat != null);
  return {
    fecha: fechaLocal(inicio),
    distancia,
    tiempo: Math.round(tiempo),
    fc: media != null && max != null ? { media, max } : null,
    vueltas,
    gps,
  };
}

export async function leerFit(bytes: Uint8Array): Promise<Importada> {
  const { Decoder, Stream } = await import('@garmin/fitsdk');
  const d = new Decoder(Stream.fromByteArray(bytes));
  if (!d.isFIT()) throw new Error('No es un archivo FIT.');
  if (!d.checkIntegrity()) throw new Error('El archivo FIT está incompleto o dañado.');
  const { messages, errors } = d.read();
  if (errors.length) throw new Error(`No se pudo leer el FIT: ${String(errors[0])}`);
  return resumirFit(messages as Mensajes);
}
