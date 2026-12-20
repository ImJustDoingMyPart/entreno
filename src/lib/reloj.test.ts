import { describe, expect, it } from 'vitest';
import { Encoder, Profile } from '@garmin/fitsdk';
import { leerFit } from './reloj';

/** Un FIT mínimo con la forma del export de Zepp: file_id, records, vueltas por km y la sesión. */
function fit({ sport = 'running', subSport = 'street', gps = true } = {}): Uint8Array {
  const e = new Encoder();
  // Los tipos del SDK piden el mensaje exacto de cada número; acá basta con los campos que se leen.
  const w = (m: Record<string, unknown>) => e.writeMesg(m as unknown as Parameters<typeof e.writeMesg>[0]);
  const inicio = new Date('2026-10-04T13:45:27Z');
  const t = (s: number) => new Date(inicio.getTime() + s * 1000);
  w({ mesgNum: Profile.MesgNum.FILE_ID, type: 'activity', manufacturer: 'zepp', timeCreated: inicio });
  for (let s = 0; s < 3; s++)
    w({
      mesgNum: Profile.MesgNum.RECORD,
      timestamp: t(s),
      heartRate: 104,
      distance: s * 2,
      ...(gps ? { positionLat: 0, positionLong: 0 } : {}),
    });
  const vueltas = [
    [1000, 410, 149],
    [1000, 443, 165],
    [20, 9, null],
  ] as const;
  let acum = 0;
  for (const [d, s, fc] of vueltas) {
    w({
      mesgNum: Profile.MesgNum.LAP,
      timestamp: t(acum + s),
      startTime: t(acum),
      totalDistance: d,
      totalTimerTime: s,
      totalElapsedTime: s,
      ...(fc != null ? { avgHeartRate: fc } : {}),
    });
    acum += s;
  }
  w({
    mesgNum: Profile.MesgNum.SESSION,
    timestamp: t(acum),
    startTime: inicio,
    sport,
    subSport,
    totalDistance: 2020,
    totalTimerTime: 862,
    totalElapsedTime: 864,
    avgHeartRate: 160,
    maxHeartRate: 180,
  });
  return e.close();
}

describe('importar del reloj (FIT)', () => {
  it('toma el resumen de la sesión: fecha local, distancia, cronómetro sin pausas y pulso', async () => {
    const r = await leerFit(fit());
    expect(r).toMatchObject({ fecha: '2026-10-04', distancia: 2020, tiempo: 862, fc: { media: 160, max: 180 }, gps: true });
  });

  it('trae cada vuelta con su pulso, y la que no lo tiene queda en null', async () => {
    const r = await leerFit(fit());
    expect(r.vueltas).toEqual([
      { distancia: 1000, tiempo: 410, fc: 149 },
      { distancia: 1000, tiempo: 443, fc: 165 },
      { distancia: 20, tiempo: 9, fc: null },
    ]);
  });

  it('en cinta marca que la distancia no es de GPS', async () => {
    expect((await leerFit(fit({ subSport: 'treadmill', gps: false }))).gps).toBe(false);
  });

  it('rechaza lo que no es correr', async () => {
    await expect(leerFit(fit({ sport: 'cycling', subSport: 'road' }))).rejects.toThrow(/cycling/);
  });

  it('rechaza lo que no es FIT', async () => {
    await expect(leerFit(new TextEncoder().encode('<gpx></gpx>'))).rejects.toThrow(/FIT/);
  });
});
