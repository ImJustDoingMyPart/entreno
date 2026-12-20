import { describe, expect, it } from 'vitest';
import { textoPendiente } from './aviso';
import type { Ejercicio, Sesion, SerieRegistro } from './db';

const serie = (hecha: boolean, peso = 100): SerieRegistro => ({
  grupo: 0,
  objetivo: { reps: { min: 5, max: 5 }, alMenos: false, rpe: { min: 8, max: 8 }, peso },
  hecho: hecha ? { peso, reps: 5, rpe: 8, ts: 1 } : null,
});

const sesion = (series: SerieRegistro[]): Sesion => ({
  id: 's', programaId: 'p', plantillaId: 'd1', nombre: 'Día 1', inicio: 0, fin: null, pesoCorporal: null, nota: '',
  items: [{ slotId: 'a', ejercicioId: 'sq', prescripcion: '3×5 @8', superserie: false, series }],
});

const sq: Ejercicio = { id: 'sq', nombre: 'Sentadilla', nivel: 'basico', padreId: null, variantes: [], corporal: false, musculos: {}, e1rmRef: null };
const ctx = (calentadas: Record<string, number> = {}, avisoCalentamiento = true) => ({
  ejercicio: () => sq,
  ajustes: { barra: 20, discoCalentamiento: 10, avisoCalentamiento },
  calentadas,
});

describe('textoPendiente', () => {
  it('nombra la primera serie sin registrar y su objetivo', () => {
    const t = textoPendiente(sesion([serie(true), serie(false, 102.5), serie(false)]), ctx());
    expect(t?.titulo).toBe('Pendiente: Sentadilla, serie 2 de 3');
    expect(t?.cuerpo).toContain('102,5');
  });

  it('sin pendientes no hay aviso', () => {
    expect(textoPendiente(sesion([serie(true), serie(true)]), ctx())).toBeNull();
  });

  it('antes de la primera serie de un básico, el calentamiento que falta', () => {
    const t = textoPendiente(sesion([serie(false, 120), serie(false, 120)]), ctx({ a: 1 }));
    expect(t?.titulo).toBe('Calentamiento: Sentadilla, 2 de 4');
    expect(t?.cuerpo).toBe('60 kg × 5 · 80 kg × 3 · 100 kg × 2\nDespués: 5 @8 → 120 kg');
  });

  it('con el calentamiento apagado o completo, va directo a la serie', () => {
    expect(textoPendiente(sesion([serie(false, 120)]), ctx({}, false))?.titulo).toBe('Pendiente: Sentadilla, serie 1 de 1');
    expect(textoPendiente(sesion([serie(false, 120)]), ctx({ a: 4 }))?.titulo).toBe('Pendiente: Sentadilla, serie 1 de 1');
  });
});
