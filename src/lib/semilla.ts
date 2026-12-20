import { db, nuevoId, type Ejercicio, type Plantilla, type Slot } from './db';
import { derivar, nombrar, resolver } from './variantes';

/**
 * Datos de arranque: la rutina de las semanas 1–4 tal como se hace, según
 * "Contexto de entrenamiento" (vault conocimiento, 02-Vida/Entrenamiento). Los e1RM de referencia
 * son los de la semana 4 de la planilla; los de dominadas usan peso corporal + lastre.
 *
 * No se inventa historial: la planilla no está acá, y la app empieza a contar desde la primera
 * sesión registrada. Los estímulos por músculo son heurísticas declaradas como tales (sección 3).
 */

type Def = Omit<Ejercicio, 'id' | 'padreId'> & { clave: string; padre?: string };

const DEFS: Def[] = [
  { clave: 'sq', nombre: 'Sentadilla', nivel: 'basico', variantes: ['barra baja', 'cinto'], corporal: false, e1rmRef: 190,
    musculos: { cuádriceps: 1, glúteos: 1, aductores: 1, 'espalda baja': 0.5 } },
  { clave: 'bp', nombre: 'Press banca', nivel: 'basico', variantes: ['pausa'], corporal: false, e1rmRef: 125,
    musculos: { pecho: 1, tríceps: 0.5, 'deltoides anterior': 0.5 } },
  { clave: 'dl', nombre: 'Peso muerto', nivel: 'basico', variantes: [], corporal: false, e1rmRef: 257.5,
    musculos: { glúteos: 1, 'espalda baja': 1, isquiotibiales: 0.5, aductores: 0.5, cuádriceps: 0.5 } },

  { clave: 'sq-alta', padre: 'sq', nombre: 'Sentadilla barra alta con pausa', nivel: 'secundario', variantes: ['barra alta', 'pausa'],
    corporal: false, e1rmRef: 122.5, musculos: { cuádriceps: 1, glúteos: 1, aductores: 1, 'espalda baja': 0.5 } },
  { clave: 'sq-pines', padre: 'sq', nombre: 'Sentadilla con pines', nivel: 'secundario', variantes: ['barra baja', 'pines'],
    corporal: false, e1rmRef: 127.5, musculos: { cuádriceps: 1, glúteos: 1, aductores: 1, 'espalda baja': 0.5 } },
  { clave: 'bp-cerrado', padre: 'bp', nombre: 'Press banca agarre cerrado con pausa', nivel: 'secundario', variantes: ['agarre cerrado', 'pausa'],
    corporal: false, e1rmRef: 122.5, musculos: { pecho: 1, tríceps: 1, 'deltoides anterior': 0.5 } },
  { clave: 'rdl', padre: 'dl', nombre: 'Peso muerto piernas rígidas', nivel: 'secundario', variantes: ['piernas rígidas'],
    corporal: false, e1rmRef: 202.5, musculos: { isquiotibiales: 1, glúteos: 0.5, 'espalda baja': 0.5 } },
  { clave: 'ohp', nombre: 'Press militar', nivel: 'secundario', variantes: [], corporal: false, e1rmRef: null,
    musculos: { deltoides: 1, tríceps: 0.5 } },

  { clave: 'chin', nombre: 'Dominadas supinas', nivel: 'accesorio', variantes: ['supinas'], corporal: true, e1rmRef: 125,
    musculos: { dorsales: 1, bíceps: 0.5 } },
  { clave: 'curl', nombre: 'Curl de bíceps', nivel: 'accesorio', variantes: [], corporal: false, e1rmRef: 25, musculos: { bíceps: 1 } },
  { clave: 'dip', nombre: 'Fondos en paralelas', nivel: 'accesorio', variantes: [], corporal: true, e1rmRef: null,
    musculos: { pecho: 1, tríceps: 1, 'deltoides anterior': 0.5 } },
  { clave: 'push', nombre: 'Flexiones', nivel: 'accesorio', variantes: [], corporal: true, e1rmRef: null,
    musculos: { pecho: 1, tríceps: 0.5 } },
];

/** Prescripción de las flexiones en superserie con los fondos (provisoria: no figura en la planilla). */
export const FLEXIONES = '3x12-20@8';

export async function sembrarSiVacia() {
  if ((await db.programas.count()) > 0) return;

  const ids = new Map(DEFS.map((d) => [d.clave, nuevoId()]));
  const ejercicios: Ejercicio[] = DEFS.map(({ clave, padre, ...d }) => ({
    ...d,
    id: ids.get(clave)!,
    padreId: padre ? ids.get(padre)! : null,
  }));

  const slot = (clave: string, prescripcion: string, superserie = false): Slot => ({
    id: nuevoId(),
    ejercicioId: ids.get(clave)!,
    prescripcion,
    superserie,
  });
  const plantillas: Plantilla[] = [
    { id: nuevoId(), nombre: 'Día 1', slots: [
      slot('sq', '6-8@7, 2x8@65%'),
      slot('bp-cerrado', '8@8, 3x8@60%'),
      slot('chin', '8@8, 2x6-8@8'),
      slot('curl', '3x6-8@8', true),
    ] },
    { id: nuevoId(), nombre: 'Día 2', slots: [
      slot('bp', '6-8@8, 3x8@65%'),
      slot('sq-alta', '8@8, 2x8@65%'),
      slot('rdl', '8@8, 2x8@70%'),
    ] },
    { id: nuevoId(), nombre: 'Día 3', slots: [
      slot('dl', '5-8@8, 2x8@62.5%'),
      slot('sq-pines', '8@8, 2x8@67.5%'),
      slot('dip', '3x12-20@8'),
      slot('push', FLEXIONES, true),
    ] },
  ];

  await db.transaction('rw', db.ejercicios, db.programas, async () => {
    await db.ejercicios.bulkAdd(ejercicios);
    await db.programas.add({ id: nuevoId(), nombre: 'Bloque de mantenimiento (oct. 2026)', activo: true, plantillas });
  });
  await cargarDosisMinima();
}

export const DOSIS_MINIMA = 'Dosis mínima (Dr. Pak, nov. 2026)';

type Fila = { ej: Ejercicio; prescripcion: string; superserie?: boolean; opcional?: boolean };

/**
 * El programa de dosis mínima de Androulakis Korakakis, *Train Smarter, Not Longer* (Human Kinetics):
 * sentadilla, banca y peso muerto con la pauta del avanzado SBD (cap. 4: 4–6 series semanales, 60–70 %
 * en 1–3 reps, el resto en 3–6, variantes 2–3 series aparte) y el resto con la del avanzado "barbell
 * enthusiast" (barra en 3–5, multiarticulares en 5–8). RIR 1–3 en lo pesado (@7-9) y 1–2 en los
 * accesorios (@8-9). El armado en cuatro días es de Claude; razonamiento en el chat del 2026-10-29.
 *
 * Las superseries nunca van con sentadilla ni peso muerto (cap. 5) y, además, no pueden obligar a mover
 * nada: hay un solo rack, un solo banco y una sola barra. Con la barra en los ganchos no se puede colgar
 * de la barra fija, así que las dominadas van al final, con el rack libre. Las paralelas, el piso y la
 * kettlebell quedan siempre a mano, y la barra del curl va en el piso (chat del 2026-11-02).
 *
 * El press militar con barra salió mientras no dé buenas sensaciones; se reemplaza a mano en Programa
 * cuando se quiera volver. El Día 4 son rondas sin rack con técnicas para el músculo: drop sin lastre,
 * AMRAP y myo-reps, más AMRAP de 7 min de flexiones. Clusters en la banca del Día 3. El libro solo
 * trata superseries y drop sets; lo demás es criterio de Claude (chat del 2026-11-02).
 *
 * El 2026-11-06 el Día 4 sumó búlgaras goblet (para repartir el volumen de piernas en una sesión más) y
 * cambió el press con kettlebell por fondos, que con las dominadas forman el par empuje-tirón; el press
 * con kettlebell sigue en el Día 2. Las búlgaras van en el circuito porque no compiten con el torso.
 *
 * El 2026-11-22 el press con kettlebell salió también del Día 2: en superserie con el remo cansaba el
 * torso antes de la banca cerrada. El remo va solo y, después de la banca, una serie de flexiones al
 * fallo repone ese volumen de empuje (chat del 2026-11-22).
 *
 * El 2026-12-02 el remo del Día 2 dejó su lugar a la sentadilla de barra alta con pausa (decisión del
 * autor, que ya la hizo ese día): el remo queda solo en el Día 3 y la sentadilla suma volumen.
 */
function disposicion(e: Record<'sq' | 'sqPausa' | 'sqAlta' | 'bp' | 'bpCerrado' | 'dl' | 'ohp' | 'remo' | 'chin' | 'curl' | 'dip' | 'push' | 'kb' | 'bulg', Ejercicio>): { nombre: string; filas: Fila[] }[] {
  return [
    { nombre: 'Día 1', filas: [
      { ej: e.sq, prescripcion: '3x1-3@7-9' },
      { ej: e.bp, prescripcion: '3x1-3@7-9' },
      { ej: e.chin, prescripcion: '2x5-8@8-9' },
      { ej: e.dip, prescripcion: '2x5-8@8-9', superserie: true, opcional: true },
    ] },
    { nombre: 'Día 2', filas: [
      { ej: e.dl, prescripcion: '2x1-3@7-9, 2x3-5@7-9' },
      { ej: e.sqAlta, prescripcion: SQ_ALTA_DIA2 },
      { ej: e.bpCerrado, prescripcion: '2x3-6@7-9' },
      { ej: e.push, prescripcion: 'amrap' },
    ] },
    { nombre: 'Día 3', filas: [
      { ej: e.sq, prescripcion: '2x3-6@7-9' },
      { ej: e.sqPausa, prescripcion: '2x3-6@7-9' },
      { ej: e.bp, prescripcion: '2x6@7-9 +cluster 20s # de a 2' },
      { ej: e.remo, prescripcion: '2x3-5@7-9' },
    ] },
    { nombre: 'Día 4', filas: [
      { ej: e.chin, prescripcion: '5-8@8-9, 5-8@9-10 +drop 1x100%' },
      { ej: e.bulg, prescripcion: '2x6-10@8', superserie: true },
      { ej: e.dip, prescripcion: '5-8@8-9, amrap', superserie: true },
      { ej: e.curl, prescripcion: '6-10@8-9, 6-10@9 +myo 2x4', superserie: true },
      { ej: e.push, prescripcion: '7min amrap', opcional: true },
    ] },
  ];
}

/** Los ejercicios del programa: reusa los que hay por nombre y devuelve aparte los que hay que crear. */
async function ejerciciosDosisMinima() {
  const todos = await db.ejercicios.toArray();
  const nuevos: Ejercicio[] = [];
  const buscar = (nombre: string) => [...todos, ...nuevos].find((e) => e.nombre === nombre && !e.archivado);
  const desdeDef = (clave: string): Ejercicio => {
    const { clave: _, padre, ...d } = DEFS.find((x) => x.clave === clave)!;
    const padreId = padre ? asegurar(DEFS.find((x) => x.clave === padre)!.nombre, padre).id : null;
    return { ...d, id: nuevoId(), padreId };
  };
  function asegurar(nombre: string, clave?: string, crear?: () => Ejercicio): Ejercicio {
    const e = buscar(nombre);
    if (e) return e;
    const n = crear ? crear() : desdeDef(clave!);
    nuevos.push(n);
    return n;
  }

  const sq = asegurar('Sentadilla', 'sq');
  const conPausa = [...sq.variantes, 'pausa'];
  const e = {
    sq,
    sqPausa: resolver(sq, conPausa, [...todos, ...nuevos]) ?? asegurar(nombrar(sq, conPausa), undefined, () => derivar(sq, conPausa, nuevoId())),
    sqAlta: asegurar(SQ_ALTA, 'sq-alta'),
    bp: asegurar('Press banca', 'bp'),
    bpCerrado: asegurar('Press banca agarre cerrado con pausa', 'bp-cerrado'),
    dl: asegurar('Peso muerto', 'dl'),
    ohp: asegurar('Press militar', 'ohp'),
    chin: asegurar('Dominadas supinas', 'chin'),
    curl: asegurar('Curl de bíceps', 'curl'),
    dip: asegurar('Fondos en paralelas', 'dip'),
    push: asegurar('Flexiones', 'push'),
    remo: asegurar('Remo Pendlay', undefined, () => ({
      id: nuevoId(), nombre: 'Remo Pendlay', nivel: 'secundario', padreId: null, variantes: [], corporal: false, e1rmRef: null,
      musculos: { 'espalda alta': 1, dorsales: 1, bíceps: 0.5, 'espalda baja': 0.5 },
    })),
    // Referencia: 18 kg × 7 por lado, cerca del fallo y fatigado (sesión del 2026-11-02).
    kb: asegurar(PRESS_KETTLEBELL, undefined, () => ({
      id: nuevoId(), nombre: PRESS_KETTLEBELL, nivel: 'accesorio', padreId: null, variantes: [], corporal: false, e1rmRef: 22.5, cargaFija: 18,
      musculos: { deltoides: 1, tríceps: 0.5 },
    })),
    // Sin e1RM de referencia: la primera vez arranca en el piso del rango y progresa en repeticiones.
    bulg: asegurar(BULGARAS, undefined, () => ({
      id: nuevoId(), nombre: BULGARAS, nivel: 'accesorio', padreId: null, variantes: [], corporal: false, e1rmRef: null, cargaFija: 18,
      musculos: { cuádriceps: 1, glúteos: 1, aductores: 0.5 },
    })),
  };
  return { e, nuevos };
}

export const PRESS_KETTLEBELL = 'Press estricto con kettlebell (por brazo)';
export const SQ_ALTA = 'Sentadilla barra alta con pausa';
/** Dos series pesadas y dos back-offs, cada grupo con su propia progresión. */
export const SQ_ALTA_DIA2 = '2x3-6@7-9, 2x3-6@7-9';
export const BULGARAS = 'Sentadilla búlgara goblet con kettlebell (por pierna)';

/** Crea el programa, activo. Idempotente: si ya existe, no hace nada. */
export async function cargarDosisMinima() {
  if ((await db.programas.toArray()).some((p) => p.nombre === DOSIS_MINIMA)) return;
  const { e, nuevos } = await ejerciciosDosisMinima();
  const plantillas: Plantilla[] = disposicion(e).map(({ nombre, filas }) => ({
    id: nuevoId(),
    nombre,
    slots: filas.map((f) => aSlot(f, nuevoId())),
  }));

  await db.transaction('rw', db.ejercicios, db.programas, async () => {
    if (nuevos.length) await db.ejercicios.bulkAdd(nuevos);
    for (const p of await db.programas.toArray()) if (p.activo) await db.programas.put({ ...p, activo: false });
    await db.programas.add({ id: nuevoId(), nombre: DOSIS_MINIMA, activo: true, plantillas });
  });
}

const aSlot = (f: Fila, id: string): Slot => ({
  id, ejercicioId: f.ej.id, prescripcion: f.prescripcion, superserie: !!f.superserie, ...(f.opcional ? { opcional: true } : {}),
});

/**
 * Lleva un programa ya cargado a la disposición actual. Conserva el id de cada slot que sigue, porque la
 * sugerencia busca la vez anterior por slot, y deja al final lo que el autor haya agregado a mano.
 */
export async function reordenarDosisMinima() {
  const programa = (await db.programas.toArray()).find((p) => p.nombre === DOSIS_MINIMA);
  if (!programa) return;
  const { e, nuevos } = await ejerciciosDosisMinima();
  const delPrograma = new Set(Object.values(e).map((x) => x.id));
  for (const { nombre, filas } of disposicion(e)) {
    const t = programa.plantillas.find((p) => p.nombre === nombre);
    if (!t) continue;
    const libres = [...t.slots];
    const slots = filas.map((f) => {
      const i = libres.findIndex((s) => s.ejercicioId === f.ej.id);
      return aSlot(f, i >= 0 ? libres.splice(i, 1)[0].id : nuevoId());
    });
    t.slots = [...slots, ...libres.filter((s) => !delPrograma.has(s.ejercicioId))];
  }
  await db.transaction('rw', db.ejercicios, db.programas, async () => {
    if (nuevos.length) await db.ejercicios.bulkAdd(nuevos);
    await db.programas.put(programa);
  });
}
