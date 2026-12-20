import { describe, expect, it } from 'vitest';
import { e1rm, enTabla, fraccion, rpeEsperado } from './rpe';

describe('tabla RTS', () => {
  it('reproduce celdas conocidas', () => {
    expect(fraccion(1, 10)).toBe(1);
    expect(fraccion(8, 8)).toBeCloseTo(0.739);
    expect(fraccion(5, 9)).toBeCloseTo(0.837);
    expect(fraccion(12, 6.5)).toBeCloseTo(0.586);
  });

  it('extrapola fuera de la tabla y lo avisa', () => {
    expect(enTabla(12, 6.5)).toBe(true);
    expect(enTabla(15, 8)).toBe(false);
    expect(fraccion(15, 8)).toBeLessThan(fraccion(12, 8));
  });

  it('el ejemplo de la dominada: 79 kg + 15 kg × 8 @ 8 ronda 125 kg', () => {
    expect(e1rm(79 + 15, 8, 8)).toBeGreaterThan(124);
    expect(e1rm(79 + 15, 8, 8)).toBeLessThan(130);
  });

  it('el RPE alto da un e1RM más bajo para la misma serie', () => {
    expect(e1rm(137.5, 8, 10)).toBeLessThan(e1rm(137.5, 8, 7));
  });

  it('el RPE esperado invierte la tabla', () => {
    expect(rpeEsperado(0.739 * 200, 8, 200)).toBe(8);
  });
});
