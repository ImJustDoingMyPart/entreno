import { describe, expect, it } from 'vitest';
import { avisos, toca } from './chequeo';
import type { Carrera, Chequeo, Sesion } from './db';

const hoy = new Date('2026-10-09T08:00:00');
const sesionAyer = { nombre: 'Día 1', inicio: new Date('2026-10-08T19:00:00').getTime(), fin: 1 } as Sesion;
const carreraAyer = { fecha: '2026-10-08', tipo: 'facil' } as Carrera;
const ch = (x: Partial<Chequeo>): Chequeo => ({ fecha: '2026-10-09', recuperacion: 7, agujetas: 0, zonas: [], nota: '', ...x });

describe('la pregunta del día siguiente', () => {
  it('se hace si ayer hubo fuerza o carrera', () => {
    expect(toca([], [sesionAyer], [], hoy)).toBe(true);
    expect(toca([], [], [carreraAyer], hoy)).toBe(true);
    expect(toca([], [], [], hoy)).toBe(false);
  });

  it('no se repite si ya se contestó o se descartó', () => {
    expect(toca([ch({})], [sesionAyer], [], hoy)).toBe(false);
    expect(toca([ch({ descartado: true })], [sesionAyer], [], hoy)).toBe(false);
  });

  it('agujetas de 6 o más posponen la calidad; en aductores, avisa del pinchazo', () => {
    const a = avisos([ch({ agujetas: 6, zonas: ['aductores'] })], hoy);
    expect(a.sinCalidad).toBe(true);
    expect(a.avisos.some((x) => x.texto.includes('aductores'))).toBe(true);
    expect(avisos([ch({ agujetas: 5 })], hoy).sinCalidad).toBe(false);
  });

  it('un descarte no genera avisos', () => {
    expect(avisos([ch({ agujetas: 8, descartado: true })], hoy).avisos).toEqual([]);
  });
});
