import { describe, expect, it } from 'vitest';
import type { Ejercicio } from './db';
import { alternar, casillas, familia, mismas, nombrar, resolver, tieneCinturon } from './variantes';

const ej = (id: string, nombre: string, variantes: string[], padreId: string | null = null): Ejercicio => ({
  id, nombre, nivel: padreId ? 'secundario' : 'basico', padreId, variantes, corporal: false, musculos: { cuádriceps: 1 }, e1rmRef: null,
});

const sq = ej('sq', 'Sentadilla', ['barra baja', 'cinto']);
const pines = ej('pines', 'Sentadilla con pines', ['barra baja', 'pines'], 'sq');
const alta = ej('alta', 'Sentadilla barra alta con pausa', ['barra alta', 'pausa'], 'sq');
const todos = [sq, pines, alta, ej('bp', 'Press banca', ['pausa'])];

describe('casillas de variantes', () => {
  it('"cinto" y "cinturón" son la misma casilla', () => {
    expect(mismas(['cinto', 'barra baja'], ['Barra baja', 'cinturón'])).toBe(true);
    expect(tieneCinturon(['cinto'])).toBe(true);
    expect(alternar(['barra baja', 'cinto'], 'cinturón')).toEqual(['barra baja']);
  });

  it('tempo guarda su valor y se desmarca por casilla', () => {
    const t = alternar(['pausa'], 'tempo', '0-0-2');
    expect(t).toEqual(['pausa', 'tempo 0-0-2']);
    expect(alternar(t, 'tempo')).toEqual(['pausa']);
  });

  it('barra alta y baja se excluyen', () => {
    expect(alternar(['barra baja', 'pines'], 'barra alta')).toEqual(['pines', 'barra alta']);
  });

  it('suma al catálogo lo que ya usa la familia', () => {
    const c = casillas([ej('dl', 'Peso muerto', []), ej('rdl', 'Piernas rígidas', ['piernas rígidas'], 'dl')]);
    expect(c).toContain('piernas rígidas');
    expect(c).toContain('cinturón');
  });
});

describe('de la combinación al ejercicio', () => {
  it('encuentra la variante existente de la familia, sin mirar el orden', () => {
    expect(resolver(sq, ['pines', 'barra baja'], todos)?.id).toBe('pines');
    expect(resolver(sq, ['cinturón', 'barra baja'], todos)?.id).toBe('sq');
    expect(resolver(sq, ['pausa'], todos)).toBeNull();
  });

  it('el cinturón es parte de la combinación', () => {
    expect(resolver(sq, ['barra baja'], todos)).toBeNull();
    expect(resolver(sq, ['barra baja', 'pines'], todos)?.id).toBe('pines');
    expect(familia(sq, todos).map((e) => e.id)).toEqual(['sq', 'pines', 'alta']);
  });

  it('nombra la combinación nueva contra la raíz', () => {
    expect(nombrar(sq, ['barra baja', 'cinto', 'pausa'])).toBe('Sentadilla con pausa');
    expect(nombrar(sq, ['barra baja', 'cinto', 'pausa', 'tempo 0-0-2'])).toBe('Sentadilla con pausa y tempo 0-0-2');
    expect(nombrar(sq, ['pausa', 'cinto'])).toBe('Sentadilla con pausa, sin barra baja');
    expect(nombrar(sq, ['barra alta', 'cinto'])).toBe('Sentadilla con barra alta');
    expect(nombrar(sq, ['barra baja'])).toBe('Sentadilla sin cinturón');
  });
});
