import { describe, expect, it } from 'vitest';
import { calentamiento } from './calentamiento';

const o = { barra: 20, disco: 10 };
const pesos = (xs: { peso: number }[]) => xs.map((s) => s.peso);

describe('calentamiento', () => {
  it('en un básico sube desde la barra en saltos de discos de 10 por lado, hasta 4 series', () => {
    const c = calentamiento(137.5, { ...o, conCinto: true });
    expect(pesos(c)).toEqual([20, 60, 100, 120]);
    expect(c.map((s) => s.porLado)).toEqual([0, 2, 4, 5]);
    expect(c.map((s) => s.reps)).toEqual([8, 5, 3, 2]);
  });

  it('marca el cinto en la primera serie cerca del top, solo si el ejercicio lo usa', () => {
    expect(calentamiento(137.5, { ...o, conCinto: true }).findIndex((s) => s.cinto)).toBe(3);
    expect(calentamiento(137.5, o).some((s) => s.cinto)).toBe(false);
  });

  it('funde los escalones que caen en la misma carga y no deja la última pegada al top', () => {
    expect(pesos(calentamiento(100, o))).toEqual([20, 60, 80]);
  });

  it('arranca desde la carga indicada (peso muerto con discos grandes)', () => {
    expect(pesos(calentamiento(190, { ...o, desde: 60 }))).toEqual([60, 100, 140, 160]);
  });

  it('en un secundario son dos series, sin la barra', () => {
    const c = calentamiento(120, { ...o, prioritario: false });
    expect(pesos(c)).toEqual([60, 100]);
    expect(c.map((s) => s.reps)).toEqual([5, 3]);
  });

  it('con un top liviano queda solo la barra, o nada', () => {
    expect(pesos(calentamiento(30, o))).toEqual([20]);
    expect(calentamiento(20, o)).toEqual([]);
  });
});
