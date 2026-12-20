import { describe, expect, it } from 'vitest';
import { interpretar } from './prescripcion';
import { sugerir } from './sugerencia';
import type { Ejercicio, SerieRegistro, Sesion } from './db';

const sq = { id: 'sq', nombre: 'Sentadilla', nivel: 'basico', corporal: false, e1rmRef: 190, variantes: [], musculos: {}, padreId: null } as Ejercicio;
const objetivo = { reps: null, alMenos: false, rpe: null, peso: null };
const serie = (peso: number | null, reps: number, rpe: number | null, grupo = 0): SerieRegistro => ({ grupo, objetivo, hecho: { peso, reps, rpe, ts: 0 } });
const sesion = (inicio: number, slotId: string, prescripcion: string, series: SerieRegistro[], ejercicioId = 'sq') =>
  ({ id: `s${inicio}`, inicio, fin: inicio + 1, pesoCorporal: 78, items: [{ slotId, ejercicioId, prescripcion, superserie: false, series }] }) as unknown as Sesion;

const DIA1 = '3x1-3@7-9';
function pedir(linea: string, sesiones: Sesion[], hoy: SerieRegistro[] = [], ej = sq, grupo = 0, slotId = 'd1') {
  const r = interpretar(linea);
  if (!r.ok) throw new Error(r.error);
  return sugerir({ ej, slotId, prescripcion: linea, grupo, g: r.valor.grupos[grupo], hoy, sesiones, pesoCorporal: 78, incremento: 2.5 });
}

describe('sugerencia de la serie', () => {
  it('la primera vez descuenta el e1RM que viene de series largas', () => {
    const h = [sesion(1, 'viejo', '6-8@7', [serie(137.5, 8, 7.5)])];
    expect(pedir(DIA1, h)).toMatchObject({ peso: 147.5, reps: 3 });
  });

  it('sin historial ni referencia pide buscar la carga', () => {
    expect(pedir(DIA1, [], [], { ...sq, e1rmRef: null })).toMatchObject({ peso: null, reps: 3 });
  });

  it('la referencia manual pone el techo', () => {
    const h = [sesion(1, 'viejo', '3@8', [serie(170, 3, 8)])];
    expect(pedir(DIA1, h, [], { ...sq, e1rmRef: 175 })?.peso).toBe(147.5);
  });

  it('tope del rango en todas las series: sube', () => {
    const h = [sesion(1, 'd1', DIA1, [serie(145, 3, 8), serie(145, 3, 8), serie(145, 3, 8)])];
    expect(pedir(DIA1, h)).toMatchObject({ peso: 147.5, reps: 3 });
  });

  it('una serie quedó corta: misma carga, una repetición más', () => {
    const h = [sesion(1, 'd1', DIA1, [serie(150, 3, 9), serie(150, 3, 9), serie(150, 2, 9)])];
    expect(pedir(DIA1, h)).toMatchObject({ peso: 150, reps: 3 });
  });

  it('pasó el RPE máximo por medio punto: misma carga', () => {
    const h = [sesion(1, 'd1', DIA1, [serie(150, 3, 9.5), serie(150, 3, 9), serie(150, 3, 9)])];
    expect(pedir(DIA1, h)).toMatchObject({ peso: 150, reps: 3 });
  });

  it('pasó el RPE máximo por un punto: baja', () => {
    const h = [sesion(1, 'd1', DIA1, [serie(160, 2, 10), serie(160, 2, 10), serie(160, 2, 10)])];
    expect(pedir(DIA1, h)).toMatchObject({ peso: 150, reps: 3 });
  });

  it('una serie sin registrar no sube', () => {
    const sinHacer: SerieRegistro = { grupo: 0, objetivo, hecho: null };
    const h = [sesion(1, 'd1', DIA1, [serie(145, 3, 8), serie(145, 3, 8), sinHacer])];
    expect(pedir(DIA1, h)?.peso).toBe(145);
  });

  it('cada slot progresa por su cuenta', () => {
    const h = [sesion(2, 'd3', '2x3-6@7-9', [serie(140, 6, 8), serie(140, 6, 8)]), sesion(1, 'd1', DIA1, [serie(145, 3, 8)])];
    expect(pedir(DIA1, h)?.peso).toBe(147.5);
    expect(pedir('2x3-6@7-9', h, [], sq, 0, 'd3')).toMatchObject({ peso: 142.5, reps: 6 });
  });

  it('dentro de la sesión mantiene la carga, y baja si la serie anterior pasó el RPE máximo', () => {
    expect(pedir(DIA1, [], [serie(147.5, 3, 8)])).toMatchObject({ peso: 147.5, reps: 3 });
    expect(pedir(DIA1, [], [serie(147.5, 3, 9.5)])).toMatchObject({ peso: 145, reps: 3 });
  });

  it('en un corporal la sugerencia es el lastre', () => {
    const chin = { ...sq, id: 'chin', corporal: true, e1rmRef: null };
    const h = [sesion(1, 'd1', '2x5-8@8-9', [serie(10, 8, 8), serie(10, 8, 8.5)], 'chin')];
    expect(pedir('2x5-8@8-9', h, [], chin)?.peso).toBe(12.5);
  });

  it('en un corporal la primera vez no pide asistencia', () => {
    const push = { ...sq, id: 'push', corporal: true, e1rmRef: null };
    const h = [sesion(1, 'viejo', '3x12-20@8', [serie(0, 15, 8)], 'push')];
    expect(pedir('2x12-20@8-9', h, [], push)?.peso).toBe(0);
  });

  it('con carga fija progresan solo las repeticiones', () => {
    const kb = { ...sq, id: 'kb', nivel: 'accesorio', e1rmRef: 27.5, cargaFija: 18 } as Ejercicio;
    const P = '2x8-15@8-9';
    const primera = pedir(P, [], [], kb);
    expect(primera?.peso).toBe(18);
    expect(primera!.reps!).toBe(11);
    // Lo hecho en otro día pesa más que la referencia: con 7 @ 10 no sugiere 11.
    const otroDia = [sesion(1, 'd2', '2x6-12@8-9', [serie(18, 7, 10)], 'kb')];
    expect(pedir('2x6-12@8-9', otroDia, [], kb, 0, 'd4')?.reps).toBeLessThanOrEqual(7);
    const vez = (a: number, b: number, rpe = 8.5) => [sesion(1, 'd1', P, [serie(18, a, rpe), serie(18, b, rpe)], 'kb')];
    expect(pedir(P, vez(11, 10), [], kb)).toMatchObject({ peso: 18, reps: 11 });
    expect(pedir(P, vez(15, 15), [], kb)).toMatchObject({ peso: 18, reps: 15 });
    expect(pedir(P, vez(11, 10, 9.5), [], kb)).toMatchObject({ peso: 18, reps: 10 });
    expect(pedir(P, [], [serie(18, 11, 9.5)], kb)).toMatchObject({ peso: 18, reps: 10 });
  });

  it('el AMRAP pide superar la marca; la primera vez la deja sin número', () => {
    const push = { ...sq, id: 'push', corporal: true, e1rmRef: null };
    const P = '7min amrap';
    expect(pedir(P, [], [], push)).toMatchObject({ peso: 0, reps: null });
    expect(pedir(P, [sesion(1, 'd1', P, [serie(0, 80, null)], 'push')], [], push)).toMatchObject({ peso: 0, reps: 81 });
    const kb = { ...sq, id: 'kb', cargaFija: 18 } as Ejercicio;
    expect(pedir('6-12@8-9, amrap', [], [serie(18, 8, 8.5)], kb, 1)).toMatchObject({ peso: 18, reps: null });
  });

  it('clusters, drops y myo-reps progresan por su serie principal', () => {
    const P = '2x6@7-9 +cluster 20s';
    expect(pedir(P, [sesion(1, 'd1', P, [serie(100, 6, 8), serie(100, 6, 8.5)])])).toMatchObject({ peso: 102.5, reps: 6 });
  });

  it('con carga por % no sugiere', () => {
    expect(pedir('8@8, 3x8@60%', [], [], sq, 1)).toBeNull();
  });
});
