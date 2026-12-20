import 'fake-indexeddb/auto';
import { expect, it } from 'vitest';
import { exportarJSON, importarJSON } from './respaldo';

/** Lo que escribe la app nativa y la PWA no usa tiene que salir igual que entró. */
it('conserva los campos de Cardio de la app nativa', async () => {
  const guion = { id: 'g1', nombre: 'Cuestas', deporte: 'correr', bloques: [{ type: 'repetir', veces: 4, pasos: [{ type: 'paso', nombre: 'Tramo', fin: { type: 'tiempo', segundos: 60 } }] }] };
  const carrera = {
    id: 'c1', fecha: '2026-12-07', tipo: 'libre', distancia: 5000, tiempo: 1800, intervalos: '', nota: '',
    lugar: 'cinta', deporte: 'bici', cadencia: 168,
    tramos: { metros: 400, reps: 5, pausa: 120, cortado: 250 },
    guiada: { guion, margen: 10, eventos: [{ ts: 1, tipo: 'INICIO' }] },
  };
  const ajustes = [
    { clave: 'cardio', valor: { voz: true, velocidades: false, margen: 10, cadencia: 172 } },
    { clave: 'guiones', valor: [guion] },
    { clave: 'metaCardio', valor: { nombre: 'Prueba', fecha: '2027-03-01', metros: 2400, segundos: 840 } },
  ];
  await importarJSON(JSON.stringify({ formato: 'entreno', version: 1, carreras: [carrera], ajustes }));
  const sale = JSON.parse(await exportarJSON());
  expect(sale.carreras).toEqual([carrera]);
  expect(sale.ajustes).toEqual(ajustes);
});
