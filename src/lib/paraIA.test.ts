import { describe, expect, it } from 'vitest';
import type { Ejercicio, Sesion } from './db';
import { exportarMarkdown } from './paraIA';

const ej = (o: Partial<Ejercicio> & Pick<Ejercicio, 'id' | 'nombre' | 'nivel'>): Ejercicio => ({
  padreId: null, variantes: [], corporal: false, musculos: {}, e1rmRef: null, ...o,
});

const sentadilla = ej({ id: 'sq', nombre: 'Sentadilla barra baja', nivel: 'basico' });
const dominada = ej({ id: 'dom', nombre: 'Dominada', nivel: 'accesorio', corporal: true });
const ejercicios = new Map([sentadilla, dominada].map((e) => [e.id, e]));

const obj = (reps: number, rpe: number | null, peso: number | null) => ({
  reps: { min: reps, max: reps }, alMenos: false, rpe: rpe == null ? null : { min: rpe, max: rpe }, peso,
});

const sesion: Sesion = {
  id: 's1', programaId: 'p', plantillaId: 'd3', nombre: 'Día 3',
  inicio: new Date('2026-10-17T10:00:00').getTime(), fin: new Date('2026-10-17T11:20:00').getTime(),
  pesoCorporal: 79, nota: '',
  items: [
    {
      slotId: 'a', ejercicioId: 'sq', prescripcion: '6-8@7, 2x8@62.5%', superserie: false,
      series: [
        { grupo: 0, objetivo: { reps: { min: 6, max: 8 }, alMenos: false, rpe: { min: 7, max: 7 }, peso: 137.5 }, hecho: { peso: 137.5, reps: 8, rpe: 7.5, ts: 1 } },
        { grupo: 1, objetivo: obj(8, null, 112.5), hecho: { peso: 112.5, reps: 8, rpe: 6, ts: 2 } },
        { grupo: 1, objetivo: obj(8, null, 112.5), hecho: null },
      ],
    },
    {
      slotId: 'b', ejercicioId: 'dom', prescripcion: '3x8@8', superserie: false,
      series: [{ grupo: 0, objetivo: obj(8, 8, 15), hecho: { peso: 15, reps: 8, rpe: 8, ts: 3 } }],
    },
  ],
};

const md = exportarMarkdown({
  sesiones: [sesion], ejercicios, carreras: [], chequeos: [], programa: null, pesoCorporal: 79,
  estres: [{ fecha: '2026-10-15', horas: 24, sueno: 4, nota: '' }],
  desde: '2026-09-20', hoy: new Date('2026-10-19T12:00:00'),
});

describe('export para IA', () => {
  it('traduce la prescripción a palabras', () => {
    expect(md).toContain('`6-8@7, 2x8@62.5%` (top: 1 serie de 6 a 8 reps a RPE 7; back-off: 2 series de 8 reps al 62,5 % del e1RM calculado con el top de ese día)');
  });

  it('cada serie dice su papel, lo pedido y lo hecho', () => {
    expect(md).toContain('- Serie 1 · top · pedido: 6 a 8 reps, RPE 7, 137,5 kg · hecho: 137,5 kg, 8 reps, RPE 7,5 · e1RM calculado');
    expect(md).toMatch(/- Serie 2 · back-off · pedido: 8 reps, 112,5 kg · hecho: 112,5 kg, 8 reps, RPE 6 · e1RM calculado \d+ kg · RPE que predice la tabla/);
    expect(md).toContain('- Serie 3 · back-off · pedido: 8 reps, 112,5 kg · hecho: no registrada');
  });

  it('sin top ni back-offs no inventa un papel', () => {
    expect(md).toContain('`3x8@8` (3 series de 8 reps a RPE 8)');
    expect(md).toContain('- Serie 1 · pedido: 8 reps, RPE 8, lastre +15 kg');
  });

  it('en un corporal separa lastre y total', () => {
    expect(md).toContain('lastre +15 kg (total 94 kg con el peso corporal)');
  });

  it('ordena por fecha y deja la guardia antes de la sesión', () => {
    expect(md.indexOf('2026-10-15 (jueves) · día estresante')).toBeLessThan(md.indexOf('2026-10-17 (sábado) · fuerza'));
  });
});
