import { describe, expect, it } from 'vitest';
import { vezAnterior } from './calculos';
import type { ItemSesion, Sesion } from './db';

const item = (slotId: string, ejercicioId: string, peso: number): ItemSesion => ({
  slotId,
  ejercicioId,
  prescripcion: '5@8',
  superserie: false,
  series: [{ grupo: 0, objetivo: { reps: null, alMenos: false, rpe: null, peso: null }, hecho: { peso, reps: 5, rpe: 8, ts: 0 } }],
});
const sesion = (id: string, plantillaId: string, inicio: number, items: ItemSesion[]): Sesion => ({
  id, programaId: 'p', plantillaId, nombre: plantillaId, inicio, fin: inicio + 1, pesoCorporal: null, nota: '', items,
});

describe('vezAnterior', () => {
  // Lunes y viernes tienen sentadilla; el lunes es más reciente que el viernes pasado.
  const sesiones = [
    sesion('vie-1', 'viernes', 1, [item('vie-sq', 'sq', 100)]),
    sesion('lun', 'lunes', 2, [item('lun-sq', 'sq', 120), item('lun-sq2', 'sq', 90)]),
  ];

  it('busca en el mismo día de la rotación, no en el último que tuvo el ejercicio', () => {
    expect(vezAnterior('sq', sesiones, { plantillaId: 'viernes', slotId: 'vie-sq' })?.sesion.id).toBe('vie-1');
  });

  it('dentro del día, prefiere el mismo slot', () => {
    expect(vezAnterior('sq', sesiones, { plantillaId: 'lunes', slotId: 'lun-sq2' })?.item.series[0].hecho?.peso).toBe(90);
  });

  it('con un slot nuevo cae en cualquier aparición del día', () => {
    expect(vezAnterior('sq', sesiones, { plantillaId: 'viernes', slotId: 'nuevo' })?.sesion.id).toBe('vie-1');
  });

  it('si nunca se hizo en ese día, no hay vez anterior', () => {
    expect(vezAnterior('sq', sesiones, { plantillaId: 'miercoles', slotId: 'x' })).toBeNull();
  });

  it('no cuenta la sesión en curso', () => {
    expect(vezAnterior('sq', sesiones, { plantillaId: 'viernes', slotId: 'vie-sq' }, 'vie-1')).toBeNull();
  });
});
