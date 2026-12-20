import { describe, expect, it } from 'vitest';
import { AJUSTES_INICIALES, armarSesion, orden, recalcular, siguientePlantilla, sinOpcionales } from './sesion';
import { interpretar } from './prescripcion';
import { e1rmDeSerie } from './calculos';
import type { Ejercicio, Plantilla, Programa, Salto, Sesion, Slot } from './db';

const slot = (id: string, superserie = false, opcional = false): Slot => ({ id, ejercicioId: id, prescripcion: '2x5@8', superserie, opcional });
const ids = (p: Plantilla) => p.slots.map((s) => `${s.id}${s.superserie ? '+' : ''}`);

describe('sin opcionales', () => {
  it('saca el opcional suelto y deja el resto igual', () => {
    const p = { id: 'd4', nombre: 'Día 4', slots: [slot('ohp'), slot('chin', true), slot('dip', false, true)] };
    expect(ids(sinOpcionales(p))).toEqual(['ohp', 'chin+']);
  });

  it('si sale la cabeza de una superserie, la segunda queda sola', () => {
    const p = { id: 'x', nombre: 'X', slots: [slot('a', false, true), slot('b', true), slot('c')] };
    expect(ids(sinOpcionales(p))).toEqual(['b', 'c']);
  });

  it('si sale el del medio de un bloque de tres, los otros dos siguen alternando', () => {
    const p = { id: 'x', nombre: 'X', slots: [slot('a'), slot('b', true, true), slot('c', true)] };
    expect(ids(sinOpcionales(p))).toEqual(['a', 'c+']);
  });
});

describe('rotación con saltos', () => {
  const plantillas = ['d1', 'd2', 'd3', 'd4'].map((id) => ({ id, nombre: id, slots: [] }));
  const programa: Programa = { id: 'p', nombre: 'P', activo: true, plantillas };
  const sesion = (plantillaId: string, inicio: number) => ({ programaId: 'p', plantillaId, inicio, fin: inicio + 1 }) as Sesion;
  const salto = (plantillaId: string, ts: number): Salto => ({ programaId: 'p', plantillaId, ts });

  it('saltear el día 4 lleva al día 1', () => {
    expect(siguientePlantilla(programa, [sesion('d3', 100)], [salto('d4', 200)])?.id).toBe('d1');
  });

  it('un salto viejo no pisa una sesión posterior', () => {
    expect(siguientePlantilla(programa, [sesion('d1', 300)], [salto('d4', 200)])?.id).toBe('d2');
  });

  it('los saltos de otro programa no cuentan', () => {
    expect(siguientePlantilla(programa, [sesion('d2', 100)], [{ programaId: 'otro', plantillaId: 'd3', ts: 200 }])?.id).toBe('d3');
  });
});

describe('prescripciones del programa de dosis mínima', () => {
  it.each(['3x1-3@7-9', '2x1-3@7-9, 2x3-5@7-9', '2x3-6@7-9', '2x5-8@8-9', '2x6-10@8-9'])('%s se interpreta', (linea) => {
    expect(interpretar(linea).ok).toBe(true);
  });

  it('el peso muerto: dos singles a triples y dos de 3 a 5', () => {
    const r = interpretar('2x1-3@7-9, 2x3-5@7-9');
    if (!r.ok) throw new Error(r.error);
    expect(r.valor.grupos.map((g) => [g.series, g.reps, g.rpe])).toEqual([
      [2, { min: 1, max: 3 }, { min: 7, max: 9 }],
      [2, { min: 3, max: 5 }, { min: 7, max: 9 }],
    ]);
  });
});

describe('la sugerencia llega al objetivo de la sesión', () => {
  const sq = { id: 'sq', nombre: 'Sentadilla', nivel: 'basico', corporal: false, e1rmRef: 190, variantes: [], musculos: {}, padreId: null } as Ejercicio;
  const programa: Programa = { id: 'p', nombre: 'P', activo: true, plantillas: [] };
  const plantilla: Plantilla = { id: 'd1', nombre: 'Día 1', slots: [{ id: 'sl', ejercicioId: 'sq', prescripcion: '3x1-3@7-9', superserie: false }] };
  const previa = {
    id: 'v', programaId: 'x', plantillaId: 'y', nombre: 'V', inicio: 1, fin: 2, pesoCorporal: 78, nota: '',
    items: [{ slotId: 'viejo', ejercicioId: 'sq', prescripcion: '6-8@7', superserie: false, series: [{ grupo: 0, objetivo: { reps: null, alMenos: false, rpe: null, peso: null }, hecho: { peso: 137.5, reps: 8, rpe: 7.5, ts: 0 } }] }],
  } as Sesion;

  it('el objetivo es la carga sugerida, y tras la primera serie las demás la mantienen', () => {
    const s = armarSesion(programa, plantilla, new Map([['sq', sq]]), [previa], AJUSTES_INICIALES, false);
    expect(s.items[0].series.map((x) => x.objetivo.peso)).toEqual([147.5, 147.5, 147.5]);
    s.items[0].series[0].hecho = { peso: 147.5, reps: 3, rpe: 8, ts: 0 };
    recalcular(s, 0, sq, [previa], AJUSTES_INICIALES);
    expect(s.items[0].series.slice(1).map((x) => x.objetivo.peso)).toEqual([147.5, 147.5]);
  });
});

describe('técnicas del Día 4', () => {
  const ej = (id: string, corporal = false) => ({ id, nombre: id, nivel: 'accesorio', corporal, e1rmRef: null, variantes: [], musculos: {}, padreId: null }) as Ejercicio;
  const ejs = new Map(['kb', 'curl'].map((i) => [i, ej(i)]));
  ejs.set('chin', ej('chin', true));
  ejs.set('push', ej('push', true));
  const programa: Programa = { id: 'p', nombre: 'P', activo: true, plantillas: [] };
  const plantilla: Plantilla = { id: 'd4', nombre: 'Día 4', slots: [
    { id: 'a', ejercicioId: 'chin', prescripcion: '5-8@8-9, 5-8@9-10 +drop 1x100%', superserie: false },
    { id: 'b', ejercicioId: 'kb', prescripcion: '6-12@8-9, amrap', superserie: true },
    { id: 'c', ejercicioId: 'curl', prescripcion: '6-10@8-9, 6-10@9 +myo 2x4', superserie: true },
    { id: 'd', ejercicioId: 'push', prescripcion: '7min amrap', superserie: false },
  ] };
  const s = () => armarSesion(programa, plantilla, ejs, [], AJUSTES_INICIALES, false);

  it('el drop y las myo-reps van pegados a su serie, dentro de la ronda', () => {
    const se = s();
    const seq = orden(se).map((p) => `${'abcd'[p.item]}${se.items[p.item].series[p.serie].tipo ? '*' : ''}`);
    expect(seq).toEqual(['a', 'b', 'c', 'a', 'a*', 'b', 'c', 'c*', 'c*', 'd']);
  });

  it('el drop de un corporal saca el lastre, no el cuerpo', () => {
    const se = s();
    const chin = se.items[0];
    chin.series[0].hecho = { peso: 15, reps: 7, rpe: 8.5, ts: 0 };
    chin.series[1].hecho = { peso: 15, reps: 7, rpe: 9.5, ts: 0 };
    recalcular(se, 0, ejs.get('chin')!, [], AJUSTES_INICIALES);
    expect(chin.series[2].objetivo.peso).toBe(0);
  });

  it('el AMRAP con tiempo lleva sus segundos y no cuenta para el e1RM', () => {
    const serie = s().items[3].series[0];
    expect(serie.objetivo.tiempo).toBe(420);
    expect(e1rmDeSerie({ ...serie, hecho: { peso: 0, reps: 80, rpe: 9, ts: 0 } }, ejs.get('push')!, 78)).toBeNull();
  });

  it('las myo-reps muestran la carga de su serie', () => {
    const se = s();
    const curl = se.items[2];
    curl.series[1].hecho = { peso: 25, reps: 8, rpe: 9, ts: 0 };
    recalcular(se, 2, ejs.get('curl')!, [], AJUSTES_INICIALES);
    expect(curl.series.filter((x) => x.tipo === 'myo').map((x) => x.objetivo.peso)).toEqual([25, 25]);
  });
});
