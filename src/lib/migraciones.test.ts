import 'fake-indexeddb/auto';
import { describe, expect, it } from 'vitest';
import { db } from './db';
import { BULGARAS, DOSIS_MINIMA, PRESS_KETTLEBELL, SQ_ALTA, sembrarSiVacia } from './semilla';
import { migrar } from './migraciones';
import { leerAjustes } from './sesion';

const MANTENIMIENTO = 'Bloque de mantenimiento (oct. 2026)';
const programa = async (nombre: string) => (await db.programas.toArray()).find((p) => p.nombre === nombre)!;

describe('migraciones sobre un dispositivo con datos viejos', () => {
  it('agrega las flexiones en superserie con los fondos y alarga los descansos de fábrica', async () => {
    await sembrarSiVacia();
    // El estado del celular antes del cambio: día 3 sin flexiones y los descansos viejos guardados.
    const p = await programa(MANTENIMIENTO);
    const flex = (await db.ejercicios.toArray()).find((e) => e.nombre === 'Flexiones')!;
    const dia3 = p.plantillas.find((t) => t.nombre === 'Día 3')!;
    dia3.slots = dia3.slots.filter((s) => s.ejercicioId !== flex.id);
    await db.programas.put(p);
    await db.ajustes.put({ clave: 'ajustes', valor: { tema: 'gruvbox-claro', descanso: { basico: 180, secundario: 150, accesorio: 90, superserie: 30 } } });

    await migrar();

    const t = (await programa(MANTENIMIENTO)).plantillas.find((x) => x.nombre === 'Día 3')!;
    const ultimo = t.slots.at(-1)!;
    expect(ultimo.ejercicioId).toBe(flex.id);
    expect(ultimo.superserie).toBe(true);
    const a = await leerAjustes();
    expect(a.descanso).toMatchObject({ basico: 240, cambio: 300 });
    expect(a.tema).toBe('gruvbox-claro');

    // Corre una sola vez: una segunda pasada no duplica las flexiones.
    await migrar();
    expect((await programa(MANTENIMIENTO)).plantillas.find((x) => x.nombre === 'Día 3')!.slots.filter((s) => s.ejercicioId === flex.id)).toHaveLength(1);
  });

  it('descansos tocados a mano no se pisan', async () => {
    await db.ajustes.delete('migraciones');
    await db.ajustes.put({ clave: 'ajustes', valor: { descanso: { basico: 200, secundario: 150, accesorio: 90, superserie: 30 } } });
    await migrar();
    expect((await leerAjustes()).descanso.basico).toBe(200);
  });

  it('carga el programa de dosis mínima, lo deja activo y reusa los ejercicios que ya estaban', async () => {
    // El celular antes del cambio: solo el bloque de mantenimiento, activo, y sin el remo ni la sentadilla con pausa.
    await db.programas.delete((await programa(DOSIS_MINIMA)).id);
    for (const e of await db.ejercicios.toArray())
      if (e.nombre === 'Remo Pendlay' || e.nombre === 'Sentadilla con pausa') await db.ejercicios.delete(e.id);
    const mant = await programa(MANTENIMIENTO);
    await db.programas.put({ ...mant, activo: true });
    const antes = await db.ejercicios.count();
    await db.ajustes.put({ clave: 'migraciones', valor: ['2026-10-09-flexiones-con-fondos', '2026-10-09-descansos-largos'] });

    await migrar();

    const dm = await programa(DOSIS_MINIMA);
    expect(dm.activo).toBe(true);
    expect((await programa(MANTENIMIENTO)).activo).toBe(false);
    expect(dm.plantillas.map((t) => t.nombre)).toEqual(['Día 1', 'Día 2', 'Día 3', 'Día 4']);
    const ejs = await db.ejercicios.toArray();
    expect(ejs).toHaveLength(antes + 2);
    const pausa = ejs.find((e) => e.nombre === 'Sentadilla con pausa')!;
    expect(pausa.padreId).toBe(ejs.find((e) => e.nombre === 'Sentadilla')!.id);
    const sq = ejs.find((e) => e.nombre === 'Sentadilla')!;
    expect(dm.plantillas[0].slots[0].ejercicioId).toBe(sq.id);
    expect(dm.plantillas.map((t) => t.slots.filter((s) => s.opcional).length)).toEqual([1, 0, 0, 1]);

    // Idempotente: otra pasada no duplica nada.
    await db.ajustes.delete('migraciones');
    await migrar();
    expect((await db.programas.toArray()).filter((p) => p.nombre === DOSIS_MINIMA)).toHaveLength(1);
    expect(await db.ejercicios.count()).toBe(antes + 2);
  });

  it('reordena las superseries conservando los slots y lo agregado a mano', async () => {
    const ejs = await db.ejercicios.toArray();
    const id = (n: string) => ejs.find((e) => e.nombre === n)!.id;
    const nombreDe = async (eid: string) => (await db.ejercicios.get(eid))!.nombre;
    const s = (nombre: string, sid: string, superserie = false, opcional = false) => ({ id: sid, ejercicioId: id(nombre), prescripcion: 'x', superserie, ...(opcional ? { opcional } : {}) });
    // La disposición con la que salió el programa el 29-10, más un slot propio en el día 4.
    const dm = await programa(DOSIS_MINIMA);
    dm.plantillas[0].slots = [s('Sentadilla', 'sq1'), s('Press banca', 'bp1'), s('Dominadas supinas', 'chin1', true)];
    dm.plantillas[3].slots = [
      s('Press militar', 'ohp4'), s('Dominadas supinas', 'chin4', true), s('Press banca agarre cerrado con pausa', 'bpc4'),
      s('Curl de bíceps', 'curl4', true), s('Fondos en paralelas', 'dip4', false, true), s('Peso muerto piernas rígidas', 'mio'),
    ];
    await db.programas.put(dm);
    await db.ajustes.put({ clave: 'ajustes', valor: { descanso: { basico: 240, secundario: 180, accesorio: 120, superserie: 60, cambio: 300 } } });
    await db.ajustes.delete('migraciones');
    await db.ajustes.put({ clave: 'migraciones', valor: ['2026-10-09-flexiones-con-fondos', '2026-10-09-descansos-largos', '2026-10-29-dosis-minima'] });

    await migrar();

    const [d1, d2, , d4] = (await programa(DOSIS_MINIMA)).plantillas;
    expect(await Promise.all(d2.slots.map((x) => nombreDe(x.ejercicioId)))).toEqual(['Peso muerto', SQ_ALTA, 'Press banca agarre cerrado con pausa', 'Flexiones']);
    expect(d2.slots.some((x) => x.superserie)).toBe(false);
    expect(d2.slots[3].prescripcion).toBe('amrap');
    expect(d1.slots.slice(0, 3).map((x) => x.id)).toEqual(['sq1', 'bp1', 'chin1']);
    expect(d1.slots[2].superserie).toBe(false);
    expect(d1.slots[3]).toMatchObject({ ejercicioId: id('Fondos en paralelas'), superserie: true, opcional: true });
    expect(d4.slots.map((x) => x.id).filter((x) => ['bpc4', 'chin4', 'curl4', 'mio'].includes(x))).toEqual(['chin4', 'curl4', 'mio']);
    const nombres = await Promise.all(d4.slots.map((x) => nombreDe(x.ejercicioId)));
    expect(nombres).toEqual(['Dominadas supinas', BULGARAS, 'Fondos en paralelas', 'Curl de bíceps', 'Flexiones', 'Peso muerto piernas rígidas']);
    expect(d4.slots.slice(1, 4).every((x) => x.superserie)).toBe(true);
    expect((await db.ejercicios.toArray()).find((e) => e.nombre === BULGARAS)).toMatchObject({ cargaFija: 18, e1rmRef: null });
    expect((await db.ejercicios.toArray()).find((e) => e.nombre === PRESS_KETTLEBELL)).toMatchObject({ cargaFija: 18, e1rmRef: 22.5 });
    expect(d4.slots.find((x) => x.id === 'chin4')!.prescripcion).toContain('+drop');
    expect((await leerAjustes()).descanso.superserie).toBe(30);
  });
});

describe('Día 2: sentadilla de barra alta con pausa en lugar del remo', () => {
  it('cambia el programa y la sesión del 2026-12-02, sin tocar el remo del Día 3', async () => {
    const p = await programa(DOSIS_MINIMA);
    const ejs = await db.ejercicios.toArray();
    const remo = ejs.find((e) => e.nombre === 'Remo Pendlay')!;
    const sq = ejs.find((e) => e.nombre === SQ_ALTA)!;
    const dia2 = p.plantillas.find((t) => t.nombre === 'Día 2')!;
    // El celular antes del cambio: el remo en el Día 2 y la sesión de hoy armada con él.
    const i = dia2.slots.findIndex((s) => s.ejercicioId === sq.id);
    dia2.slots[i] = { id: 'remo-d2', ejercicioId: remo.id, prescripcion: '2x3-5@7-9', superserie: false };
    await db.programas.put(p);
    const inicio = new Date('2026-12-02T10:00:00-03:00').getTime();
    await db.sesiones.add({
      id: 'hoy', programaId: p.id, plantillaId: dia2.id, nombre: 'Día 2', inicio, fin: inicio + 3600000, pesoCorporal: 78, nota: '',
      items: [{ slotId: 'remo-d2', ejercicioId: remo.id, prescripcion: '2x3-5@7-9', superserie: false, series: [] }],
    });
    await db.ajustes.delete('migraciones');
    await db.ajustes.put({ clave: 'migraciones', valor: ['2026-10-09-flexiones-con-fondos', '2026-10-09-descansos-largos', '2026-10-29-dosis-minima', '2026-11-02-superseries-sin-mover-equipo', '2026-11-02-tecnicas-por-dia', '2026-11-06-dia4-bulgaras-fondos', '2026-11-22-dia2-sin-kettlebell'] });

    await migrar();

    const despues = await programa(DOSIS_MINIMA);
    const slot = despues.plantillas.find((t) => t.nombre === 'Día 2')!.slots[i];
    expect(slot.ejercicioId).toBe(sq.id);
    expect(despues.plantillas.find((t) => t.nombre === 'Día 3')!.slots.some((s) => s.ejercicioId === remo.id)).toBe(true);
    const [item] = (await db.sesiones.get('hoy'))!.items;
    expect(item.slotId).toBe(slot.id);
    expect(item.series.map((s) => [s.grupo, s.hecho!.peso, s.hecho!.reps, s.hecho!.rpe])).toEqual([[0, 95, 6, 8], [0, 95, 6, 9], [1, 85, 6, 7], [1, 85, 6, 8]]);
  });
});
