import { describe, expect, it } from 'vitest';
import { interpretar, describir } from './prescripcion';
import { combinacion, resolver } from './variantes';
import { AJUSTES_INICIALES, armarSesion, combinacionesNuevas, recalcular } from './sesion';
import { apariciones, e1rmDeSerie, serieE1rm } from './calculos';
import { resaltar } from './resaltar';
import type { Ejercicio, Programa, Sesion } from './db';

const sq: Ejercicio = { id: 'sq', nombre: 'Sentadilla', nivel: 'basico', padreId: null, variantes: ['barra baja', 'cinto'], corporal: false, musculos: { cuádriceps: 1 }, e1rmRef: 200 };
const todos = new Map([[sq.id, sq]]);
const grupos = (linea: string) => {
  const r = interpretar(linea);
  if (!r.ok) throw new Error(r.error);
  return r.valor.grupos;
};

describe('notación de variantes por grupo', () => {
  it('las palabras del catálogo van al final del grupo', () => {
    const [a, b] = grupos('1x3 @8 cinto, 3x5 -10% pausa');
    expect(a).toMatchObject({ reps: { min: 3, max: 3 }, variantes: ['cinturón'] });
    expect(b).toMatchObject({ series: 3, carga: { tipo: 'rel', valor: -10 }, variantes: ['pausa'] });
  });

  it('"sin" quita, y tempo lleva su valor', () => {
    expect(grupos('2x3 @8 sin cinto')[0]).toMatchObject({ sin: ['cinturón'] });
    expect(grupos('3x5 @7 tempo 0-0-2 barra alta')[0].variantes).toEqual(['tempo 0-0-2', 'barra alta']);
    expect(grupos('3x5 @7 agarre cerrado, 1@8')[1].variantes).toBeUndefined();
  });

  it('una palabra fuera del catálogo, o algo después de las variantes, es un error', () => {
    for (const mala of ['3x5 sumo', '3x5 pausa @8', '3x5 sin', '3x5 tempo']) expect(interpretar(mala).ok, mala).toBe(false);
  });

  it('se describen y se resaltan sin leer el tempo como repeticiones', () => {
    expect(describir(grupos('3x5 @7 pausa sin cinto')[0])).toBe('3 × 5 @7 pausa sin cinturón');
    expect(resaltar('3x5 tempo 0-0-2').filter((t) => t.tipo === 'reps').map((t) => t.texto)).toEqual(['5']);
  });
});

describe('de un grupo a su combinación', () => {
  it('sin variantes, o con las que ya tiene, es el ejercicio del slot', () => {
    expect(combinacion(sq, grupos('3x5')[0], todos)).toBe(sq);
    expect(combinacion(sq, grupos('3x5 cinto')[0], todos)).toBe(sq);
  });

  it('el cinturón hace otra combinación', () => {
    const sin = combinacion(sq, grupos('3x5 sin cinto')[0], todos);
    expect(sin).toMatchObject({ nombre: 'Sentadilla sin cinturón', padreId: 'sq', variantes: ['barra baja'], e1rmRef: null });
    expect(resolver(sq, ['barra baja'], todos.values())).toBeNull();
  });

  it('el id sale de la combinación: dos veces la misma, un solo ejercicio', () => {
    const a = combinacion(sq, grupos('3x5 pausa')[0], todos);
    const b = combinacion(sq, grupos('1x1 pausa cinto')[0], todos);
    expect(b.id).toBe(a.id);
    expect(combinacion(sq, grupos('3x5 pausa')[0], new Map([...todos, [a.id, a]]))).toBe(a);
  });
});

describe('sesión con dos combinaciones en un slot', () => {
  const programa: Programa = {
    id: 'p', nombre: 'P', activo: true,
    plantillas: [{ id: 'd1', nombre: 'Día 1', slots: [{ id: 's1', ejercicioId: 'sq', prescripcion: '1x3@8, 2x3@80% pausa', superserie: false }] }],
  };
  const pl = programa.plantillas[0];
  const armar = (ejs: Map<string, Ejercicio>, sesiones: Sesion[] = []) => armarSesion(programa, pl, ejs, sesiones, AJUSTES_INICIALES, false);
  const [pausa] = combinacionesNuevas(pl, todos);
  const conPausa = new Map([...todos, [pausa.id, pausa]]);

  it('crea la que falta y marca sus series', () => {
    expect(pausa.nombre).toBe('Sentadilla con pausa');
    expect(combinacionesNuevas(pl, conPausa)).toEqual([]);
    const s = armar(todos);
    expect(s.items[0].ejercicioId).toBe('sq');
    expect(s.items[0].series.map((x) => x.ejercicioId)).toEqual([undefined, pausa.id, pausa.id]);
  });

  it('sin historial, la combinación sale del e1RM de la referencia', () => {
    expect(armar(conPausa).items[0].series[1].objetivo.peso).toBe(160);
  });

  it('el e1RM del día del top no se usa en otra combinación', () => {
    const s = armar(conPausa);
    s.items[0].series[0].hecho = { peso: 190, reps: 3, rpe: 8, ts: 1 };
    recalcular(s, 0, sq, [], AJUSTES_INICIALES, conPausa);
    expect(s.items[0].series[1].objetivo.peso).toBe(160);
  });

  it('cada combinación tiene su historial y su e1RM', () => {
    const s = armar(conPausa);
    s.items[0].series[0].hecho = { peso: 180, reps: 3, rpe: 8, ts: 1 };
    s.items[0].series[1].hecho = { peso: 140, reps: 3, rpe: 8, ts: 2 };
    s.fin = s.inicio + 1;
    expect(apariciones('sq', [s])[0].item.series.map((x) => x.hecho?.peso ?? null)).toEqual([180]);
    expect(apariciones(pausa.id, [s])[0].item.series.map((x) => x.hecho?.peso ?? null)).toEqual([140, null]);
    expect(serieE1rm(pausa, [s], 80)[0].e1rm).toBeCloseTo(e1rmDeSerie(s.items[0].series[1], pausa, 80)!);
    // Y la próxima vez, el 80 % de la pausa sale de su propio e1RM.
    const e1 = serieE1rm(pausa, [s], 80)[0].e1rm;
    expect(armar(conPausa, [s]).items[0].series[1].objetivo.peso).toBe(Math.round((e1 * 0.8) / 2.5) * 2.5);
  });
});
