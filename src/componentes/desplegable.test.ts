import { describe, expect, it } from 'vitest';

// Las reglas del desplegable viven en Desplegable.svelte; esto asegura que no haya otro.
const fuentes = import.meta.glob<string>('/src/**/*.svelte', { query: '?raw', import: 'default', eager: true });

describe('desplegable', () => {
  it('no hay <select> fuera de Desplegable.svelte', () => {
    const sueltos = Object.entries(fuentes)
      .filter(([f, s]) => !f.endsWith('/Desplegable.svelte') && /<select\b/.test(s))
      .map(([f]) => f);
    expect(Object.keys(fuentes).length).toBeGreaterThan(5);
    expect(sueltos).toEqual([]);
  });
});
