import { describe, expect, it } from 'vitest';
import { asignarCargas, desplegar } from './carga';
import { interpretar } from './prescripcion';
import { e1rm } from './rpe';
import { evaluar } from './estres';
import type { SerieRegistro, Sesion } from './db';

const p = (linea: string) => {
  const r = interpretar(linea);
  if (!r.ok) throw new Error(r.error);
  return r.valor;
};
const ctx = (e1: number, extra = {}) => ({ e1rmRef: e1, e1rmUltimo: e1, corporal: false, pesoCorporal: 79, incremento: 2.5, ...extra });
const e1De = (s: SerieRegistro) => (s.hecho?.rpe != null && s.hecho.peso != null ? e1rm(s.hecho.peso, s.hecho.reps, s.hecho.rpe) : null);

describe('cargas', () => {
  it('sugiere el top por tabla y recalcula las back-offs con el e1RM del día', () => {
    const presc = p('8@7, 2x8@62.5%');
    let series: SerieRegistro[] = desplegar(presc).map((d) => ({ ...d, hecho: null }));
    series = asignarCargas(presc, series, ctx(192.5), e1De);
    // 192,5 × 70,7 % (8 @ 7) = 136,1 → 135
    expect(series[0].objetivo.peso).toBe(135);
    // Antes del top, la back-off va contra el último e1RM: 192,5 × 62,5 % = 120,3 → 120
    expect(series[1].objetivo.peso).toBe(120);

    series[0] = { ...series[0], hecho: { peso: 140, reps: 8, rpe: 7, ts: 0 } };
    series = asignarCargas(presc, series, ctx(192.5), e1De);
    // e1RM del día: 140 / 0,707 = 198 → 62,5 % = 123,8 → 125 al salto de 2,5
    expect(series[1].objetivo.peso).toBe(125);
    expect(series[2].objetivo.peso).toBe(125);
  });

  it('back-off relativa al top del día', () => {
    const presc = p('2x8@8, -10% 2x8');
    let series: SerieRegistro[] = desplegar(presc).map((d) => ({ ...d, hecho: null }));
    series[0] = { ...series[0], hecho: { peso: 100, reps: 8, rpe: 8, ts: 0 } };
    series = asignarCargas(presc, series, ctx(130), e1De);
    expect(series[2].objetivo.peso).toBe(90);
  });

  it('en un corporal calcula sobre el total y devuelve el lastre', () => {
    const presc = p('8@8');
    const series = asignarCargas(presc, desplegar(presc).map((d) => ({ ...d, hecho: null })), ctx(127, { corporal: true }), e1De);
    // 127 × 0,739 = 93,9 total − 79 = 14,9 → 15 kg de lastre
    expect(series[0].objetivo.peso).toBe(15);
  });

  it('myo-reps y drops heredan la carga de la serie anterior', () => {
    const presc = p('12@9 +myo 3x4, 3x8@60%');
    const series = desplegar(presc);
    expect(series.map((s) => s.tipo ?? 'n')).toEqual(['n', 'myo', 'myo', 'myo', 'n', 'n', 'n']);
    const conCarga = asignarCargas(presc, series.map((d) => ({ ...d, hecho: null })), ctx(100), e1De);
    expect(conCarga[1].objetivo.peso).toBe(conCarga[0].objetivo.peso);
  });
});

describe('día estresante', () => {
  const hoy = new Date('2026-10-10T12:00:00');
  it('guardia ayer: recuperación, back-off menos y sin calidad', () => {
    const e = evaluar([{ fecha: '2026-10-09', horas: 24, sueno: 3, nota: '' }], [], hoy);
    expect(e.recortarBackoff).toBe(true);
    expect(e.sinCalidad).toBe(true);
    expect(e.avisos.some((a) => a.texto.startsWith('Día después'))).toBe(true);
  });

  it('después de la primera sesión de fuerza ya no recorta', () => {
    const sesion = { inicio: new Date('2026-10-10T09:00:00').getTime(), fin: 1 } as Sesion;
    const e = evaluar([{ fecha: '2026-10-08', horas: 24, sueno: 3, nota: '' }], [sesion], hoy);
    expect(e.recortarBackoff).toBe(false);
    expect(e.sinCalidad).toBe(true);
  });

  it('jornada de 12 h con buen sueño: normal al día siguiente', () => {
    const e = evaluar([{ fecha: '2026-10-09', horas: 12, sueno: 8, nota: '' }], [], hoy);
    expect(e.recortarBackoff).toBe(false);
  });
});
