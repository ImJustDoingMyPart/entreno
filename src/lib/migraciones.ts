import { db, nuevoId, type Ejercicio } from './db';
import { desplegar } from './carga';
import { fechaLocal } from './calculos';
import { interpretar } from './prescripcion';
import { DOSIS_MINIMA, FLEXIONES, PRESS_KETTLEBELL, SQ_ALTA, SQ_ALTA_DIA2, cargarDosisMinima, reordenarDosisMinima } from './semilla';

/**
 * Correcciones a datos ya cargados en un dispositivo. Cada una corre una sola vez: su nombre queda
 * anotado en el ajuste `migraciones`. La semilla cubre las instalaciones nuevas; esto, las viejas.
 */
const MIGRACIONES: { nombre: string; correr: () => Promise<void> }[] = [
  {
    // Los fondos van en superserie con las flexiones (Contexto de entrenamiento).
    nombre: '2026-10-09-flexiones-con-fondos',
    async correr() {
      const ejs = await db.ejercicios.toArray();
      const fondos = ejs.find((e) => e.nombre === 'Fondos en paralelas');
      const flexiones = ejs.find((e) => e.nombre === 'Flexiones');
      if (!fondos || !flexiones) return;
      for (const p of await db.programas.toArray()) {
        let cambio = false;
        for (const t of p.plantillas) {
          const i = t.slots.findIndex((s) => s.ejercicioId === fondos.id);
          if (i < 0 || t.slots.some((s) => s.ejercicioId === flexiones.id)) continue;
          t.slots.splice(i + 1, 0, { id: nuevoId(), ejercicioId: flexiones.id, prescripcion: FLEXIONES, superserie: true });
          cambio = true;
        }
        if (cambio) await db.programas.put(p);
      }
    },
  },
  {
    // Descansos más largos. Solo se pisan si siguen siendo los defaults viejos: si se tocaron a mano, quedan.
    nombre: '2026-10-09-descansos-largos',
    async correr() {
      const fila = await db.ajustes.get('ajustes');
      const v = fila?.valor as { descanso?: Record<string, number> } | undefined;
      const d = v?.descanso;
      if (!v || !d) return; // sin ajustes guardados ya rigen los defaults nuevos
      const viejos = { basico: 180, secundario: 150, accesorio: 90, superserie: 30 };
      if (Object.entries(viejos).every(([k, x]) => d[k] === x)) {
        delete v.descanso;
        await db.ajustes.put({ clave: 'ajustes', valor: v });
      }
    },
  },
  {
    // Programa nuevo, que queda activo; el bloque anterior se conserva con su historial.
    nombre: '2026-10-29-dosis-minima',
    correr: cargarDosisMinima,
  },
  {
    // Superseries que no obligan a mover el banco ni la barra (un solo rack, un solo banco, una sola barra).
    nombre: '2026-11-02-superseries-sin-mover-equipo',
    correr: reordenarDosisMinima,
  },
  {
    // Técnicas por sesión (AMRAP con tiempo, clusters, drop, myo) y pausa de superserie del libro (20-30 s).
    nombre: '2026-11-02-tecnicas-por-dia',
    async correr() {
      await reordenarDosisMinima();
      const kb = (await db.ejercicios.toArray()).find((e) => e.nombre === PRESS_KETTLEBELL);
      if (kb?.e1rmRef === 27.5) await db.ejercicios.put({ ...kb, e1rmRef: 22.5 });
      const fila = await db.ajustes.get('ajustes');
      const v = fila?.valor as { descanso?: Record<string, number> } | undefined;
      if (v?.descanso?.superserie === 60) {
        v.descanso.superserie = 30;
        await db.ajustes.put({ clave: 'ajustes', valor: v });
      }
    },
  },
  {
    // Día 4: búlgaras goblet en el circuito y fondos en lugar del press con kettlebell.
    nombre: '2026-11-06-dia4-bulgaras-fondos',
    correr: reordenarDosisMinima,
  },
  {
    // Día 2: el remo sin superserie y, en lugar del press con kettlebell, flexiones al fallo tras la banca.
    nombre: '2026-11-22-dia2-sin-kettlebell',
    correr: reordenarDosisMinima,
  },
  {
    // Día 2: sentadilla de barra alta con pausa en lugar del remo, en el programa y en la sesión de ese día.
    nombre: '2026-12-02-dia2-sentadilla-por-remo',
    correr: sentadillaPorRemo,
  },
];

/** Lo que se hizo el 2026-12-02 en lugar del remo, en orden: kilos y RPE, todas a 6 repeticiones. */
const HECHO_2026_12_02 = [[95, 8], [95, 9], [85, 7], [85, 8]];

/** Toca solo ese slot del Día 2 y ese ítem de la sesión: lo editado a mano en el resto queda. */
async function sentadillaPorRemo() {
  const programa = (await db.programas.toArray()).find((p) => p.nombre === DOSIS_MINIMA);
  const dia2 = programa?.plantillas.find((t) => t.nombre === 'Día 2');
  if (!programa || !dia2) return;
  const ejs = await db.ejercicios.toArray();
  const buscar = (nombre: string) => ejs.find((e) => e.nombre === nombre && !e.archivado);
  const remo = buscar('Remo Pendlay');
  let sq = buscar(SQ_ALTA);
  if (!sq) {
    const nuevo: Ejercicio = {
      id: nuevoId(), nombre: SQ_ALTA, nivel: 'secundario', padreId: buscar('Sentadilla')?.id ?? null,
      variantes: ['barra alta', 'pausa'], corporal: false, e1rmRef: 122.5,
      musculos: { cuádriceps: 1, glúteos: 1, aductores: 1, 'espalda baja': 0.5 },
    };
    await db.ejercicios.add(nuevo);
    sq = nuevo;
  }

  let slot = dia2.slots.find((s) => s.ejercicioId === sq.id);
  if (!slot) {
    slot = { id: nuevoId(), ejercicioId: sq.id, prescripcion: SQ_ALTA_DIA2, superserie: false };
    const i = dia2.slots.findIndex((s) => s.ejercicioId === remo?.id);
    dia2.slots.splice(i >= 0 ? i : 1, i >= 0 ? 1 : 0, slot);
    await db.programas.put(programa);
  }

  const r = interpretar(slot.prescripcion);
  const p = interpretar(SQ_ALTA_DIA2);
  if (!r.ok || !p.ok) return;
  for (const s of await db.sesiones.toArray()) {
    if (s.plantillaId !== dia2.id || fechaLocal(new Date(s.inicio)) !== '2026-12-02') continue;
    if (s.items.some((it) => it.ejercicioId === sq.id)) continue;
    const i = s.items.findIndex((it) => it.ejercicioId === remo?.id);
    const ts = s.items[i]?.series.find((x) => x.hecho)?.hecho?.ts ?? s.fin ?? s.inicio;
    const series = desplegar(p.valor).map((d, n) => {
      const [peso, rpe] = HECHO_2026_12_02[n];
      return { ...d, objetivo: { ...d.objetivo, peso }, hecho: { peso, reps: 6, rpe, ts: ts + n } };
    });
    const item = { slotId: slot.id, ejercicioId: sq.id, prescripcion: SQ_ALTA_DIA2, superserie: false, series };
    s.items.splice(i >= 0 ? i : 1, i >= 0 ? 1 : 0, item);
    await db.sesiones.put(s);
  }
}

export async function migrar(instalacionNueva = false) {
  const hechas = new Set(((await db.ajustes.get('migraciones'))?.valor as string[]) ?? []);
  for (const m of MIGRACIONES) {
    if (hechas.has(m.nombre)) continue;
    if (!instalacionNueva) await m.correr();
    hechas.add(m.nombre);
    await db.ajustes.put({ clave: 'migraciones', valor: [...hechas] });
  }
}
