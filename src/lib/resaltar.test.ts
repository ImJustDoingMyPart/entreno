import { describe, expect, it } from 'vitest';
import { resaltar } from './resaltar';

const tipos = (l: string) => resaltar(l).filter((t) => t.tipo !== 'signo').map((t) => `${t.tipo}:${t.texto}`);

describe('resaltar', () => {
  it('no pierde ni cambia un carácter, tampoco con la línea a medio escribir', () => {
    const lineas = ['2x1-3@7-9, 2x3-5@7-9', '62.5% x8', '-10% 2x8', '15@9 +myo 4x5', '7min amrap', '3x8 @100kg # sin cinto', '3x', 'cualquier cosa <b> & más', ''];
    for (const l of lineas) expect(resaltar(l).map((t) => t.texto).join('')).toBe(l);
  });

  it('separa series, repeticiones e intensidad', () => {
    expect(tipos('2x1-3@7-9')).toEqual(['series:2', 'reps:1-3', 'intensidad:@7-9']);
  });

  it('un porcentaje o unos kilos son intensidad, con o sin arroba', () => {
    expect(tipos('62,5% x8')).toEqual(['intensidad:62,5%', 'reps:8']);
    expect(tipos('3x8 @100kg')).toEqual(['series:3', 'reps:8', 'intensidad:@100kg']);
    expect(tipos('-10% 2x8')).toEqual(['intensidad:-10%', 'series:2', 'reps:8']);
  });

  it('amrap cuenta como repeticiones y la nota va aparte', () => {
    expect(tipos('1xAMRAP@9 # sin cinto')).toEqual(['series:1', 'reps:AMRAP', 'intensidad:@9', 'nota:# sin cinto']);
  });
});
