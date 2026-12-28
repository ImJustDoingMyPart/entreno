import { describe, expect, it } from 'vitest';
import { interpretar, type Grupo, textoReps } from './prescripcion';

function grupos(linea: string): Omit<Grupo, 'texto'>[] {
  const r = interpretar(linea);
  if (!r.ok) throw new Error(r.error);
  return r.valor.grupos.map(({ texto, ...g }) => g);
}

const base = { series: 1, alMenos: false, rpe: null, carga: null, extra: null };
const R = (min: number, max = min) => ({ min, max });

describe('los casos del Excel (especificación, sección 4)', () => {
  it('8@7, 62.5% x8', () => {
    expect(grupos('8@7, 62.5% x8')).toEqual([
      { ...base, reps: R(8), rpe: R(7) },
      { ...base, reps: R(8), carga: { tipo: 'pct', valor: 62.5, base: 'dia' } },
    ]);
  });

  it('6@7, 67.5% x6', () => {
    expect(grupos('6@7, 67.5% x6')[1]).toMatchObject({ reps: R(6), carga: { valor: 67.5 } });
  });

  it('1x6-8@9, 3x8@70%', () => {
    expect(grupos('1x6-8@9, 3x8@70%')).toEqual([
      { ...base, reps: R(6, 8), rpe: R(9) },
      { ...base, series: 3, reps: R(8), carga: { tipo: 'pct', valor: 70, base: 'dia' } },
    ]);
  });

  it('8@8, 60% 3x8', () => {
    expect(grupos('8@8, 60% 3x8')[1]).toMatchObject({ series: 3, reps: R(8), carga: { valor: 60 } });
  });

  it('2x8@8, -10% 2x8', () => {
    expect(grupos('2x8@8, -10% 2x8')).toEqual([
      { ...base, series: 2, reps: R(8), rpe: R(8) },
      { ...base, series: 2, reps: R(8), carga: { tipo: 'rel', valor: -10 } },
    ]);
  });

  it('6-8@8, 2x8@62.5%', () => {
    expect(grupos('6-8@8, 2x8@62.5%')).toEqual([
      { ...base, reps: R(6, 8), rpe: R(8) },
      { ...base, series: 2, reps: R(8), carga: { tipo: 'pct', valor: 62.5, base: 'dia' } },
    ]);
  });

  it('3x12@8-10', () => {
    expect(grupos('3x12@8-10')).toEqual([{ ...base, series: 3, reps: R(12), rpe: R(8, 10) }]);
  });

  it('2x8@7, 2x8@8', () => {
    expect(grupos('2x8@7, 2x8@8').map((g) => g.rpe)).toEqual([R(7), R(8)]);
  });
});

describe('el resto del lenguaje', () => {
  it('AMRAP y "al menos"', () => {
    expect(grupos('1xAMRAP@9')[0]).toMatchObject({ reps: null, rpe: R(9) });
    expect(grupos('3x5+ @8')[0]).toMatchObject({ series: 3, reps: R(5), alMenos: true });
  });

  it('% contra el e1RM de referencia', () => {
    expect(grupos('3x5@80%ref')[0].carga).toEqual({ tipo: 'pct', valor: 80, base: 'ref' });
  });

  it('kg absolutos, y la carga junto al RPE', () => {
    expect(grupos('3x8 @100kg')[0].carga).toEqual({ tipo: 'kg', valor: 100 });
    expect(grupos('100kg 3x8@8')[0]).toMatchObject({ rpe: R(8), carga: { tipo: 'kg', valor: 100 } });
  });

  it('decimal con coma pegada a cifras', () => {
    expect(grupos('8@7, 62,5% x8')[1].carga).toMatchObject({ valor: 62.5 });
    expect(grupos('8@7,5')[0].rpe).toEqual(R(7.5));
  });

  it('myo-reps, dropsets y clusters', () => {
    expect(grupos('15@9 +myo 4x5')[0].extra).toEqual({ tipo: 'myo', series: 4, reps: 5 });
    expect(grupos('8@9 +drop 2x20%')[0].extra).toEqual({ tipo: 'drop', veces: 2, pct: 20 });
    expect(grupos('3x6@80% +cluster 20s')[0].extra).toEqual({ tipo: 'cluster', pausa: 20 });
  });

  it('nota después de #', () => {
    const r = interpretar('8@7 # sin cinto');
    expect(r.ok && r.valor.nota).toBe('sin cinto');
  });

  it('errores legibles', () => {
    for (const malo of ['', '8@', '@8', '-10% 2x8', 'x', '3x8@11', '8-6@8', 'banana']) {
      expect(interpretar(malo).ok, malo).toBe(false);
    }
  });
});

describe('AMRAP con tiempo', () => {
  it('guarda los segundos y no tiene rango de repeticiones', () => {
    const r = interpretar('7min amrap');
    if (!r.ok) throw new Error(r.error);
    expect(r.valor.grupos[0]).toMatchObject({ series: 1, reps: null, tiempo: 420 });
    expect(textoReps(r.valor.grupos[0])).toBe('AMRAP 7 min');
  });
});

describe('carga relativa después de las repeticiones', () => {
  it('3x5 -10% no es un rango de repeticiones', () => {
    for (const linea of ['5@8, 3x5 -10%', '5@8, 5 -10%', '5@8, 3x5-10%']) {
      expect(grupos(linea)[1], linea).toMatchObject({ reps: R(5), carga: { tipo: 'rel', valor: -10 } });
    }
    expect(grupos('3x8-10 @8')[0].reps).toEqual(R(8, 10));
    expect(grupos('8-12')[0].reps).toEqual(R(8, 12));
  });
});

describe('segundos sostenidos', () => {
  const uno = (l: string) => {
    const r = interpretar(l);
    if (!r.ok) throw new Error(r.error);
    return r.valor.grupos[0];
  };
  it('la "s" pegada a las reps las vuelve segundos', () => {
    expect(uno('4x40s@8')).toMatchObject({ series: 4, reps: { min: 40, max: 40 }, segundos: true, rpe: { min: 8, max: 8 } });
    expect(uno('3x20-40 seg')).toMatchObject({ reps: { min: 20, max: 40 }, segundos: true });
    expect(uno('30s+')).toMatchObject({ series: 1, alMenos: true, segundos: true });
    expect(textoReps(uno('3x20-40s'))).toBe('20–40 s');
  });
  it('no confunde la "s" de otra palabra ni acepta lo que no tiene sentido', () => {
    expect(uno('3x5 sin cinto').segundos).toBeUndefined();
    expect(uno('3x5@8 bloques').variantes).toEqual(['bloques']);
    expect(uno('3x5').segundos).toBeUndefined();
    for (const l of ['3x5@8s', '3x30s +myo 2x5', '3x30s@70%', '3x30segundo']) expect(interpretar(l).ok, l).toBe(false);
  });
});
