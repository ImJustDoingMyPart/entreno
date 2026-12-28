import Dexie, { type EntityTable } from 'dexie';

/**
 * Modelo de datos. Regla de la especificación (principio 4): solo se guardan hechos. Nada de e1RM,
 * porcentajes ni volúmenes acá: todo eso se calcula en `calculos.ts` a partir de las series.
 */

export type Nivel = 'basico' | 'secundario' | 'accesorio';

export type Ejercicio = {
  id: string;
  nombre: string;
  nivel: Nivel;
  /** Secundario o variante que cuelga de un básico (sentadilla con pines → sentadilla). */
  padreId: string | null;
  /** Modificadores: pausa, tempo 0-0-2, pines, agarre cerrado, cinto… */
  variantes: string[];
  /** Peso corporal + lastre: la carga registrada es el lastre (negativa si es asistido). */
  corporal: boolean;
  /** Estímulo por músculo, con conteo fraccional: 1 el objetivo, 0,5 los indirectos. */
  musculos: Record<string, number>;
  /** e1RM de referencia fijado a mano; si es null, se toma del historial. */
  e1rmRef: number | null;
  /** La única carga que hay (la kettlebell de 18 kg): se progresa solo en repeticiones. */
  cargaFija?: number | null;
  /** Primera carga del calentamiento; sin valor, la barra vacía (peso muerto: la altura de los discos grandes). */
  calentarDesde?: number | null;
  archivado?: boolean;
  /** Las posturas de yoga van aparte en las listas. */
  clase?: 'yoga' | 'estiramiento' | 'jiujitsu' | 'otro' | null;
  /** Cómo se hace, para leer antes de la serie. */
  indicaciones?: string | null;
  /** Solo en un básico: la combinación de la familia que da el registro general. Ausente, él mismo. */
  referenciaId?: string | null;
};

export type Slot = {
  id: string;
  ejercicioId: string;
  prescripcion: string;
  /** En superserie con el slot anterior: el play alterna entre los dos. */
  superserie: boolean;
  /** Se puede dejar afuera desde Hoy sin tocar la plantilla. */
  opcional?: boolean;
  /** App nativa: la prescripción de cada semana del ciclo. La PWA la conserva sin usarla (toma `prescripcion`, la primera). */
  semanas?: string[] | null;
};

export type Plantilla = { id: string; nombre: string; slots: Slot[] };

export type Programa = {
  id: string;
  nombre: string;
  activo: boolean;
  /** La rotación: Día 1 → 2 → 3 → 1… Secuencia, no calendario. */
  plantillas: Plantilla[];
  /** App nativa: semanas del ciclo y último ciclo revisado. */
  semanas?: number | null;
  revisado?: number | null;
};

/**
 * Un día de la rotación que se salteó a propósito: corre la secuencia como si se hubiera hecho, sin
 * dejar una sesión. Se guarda en el ajuste `saltos`.
 */
export type Salto = { programaId: string; plantillaId: string; ts: number; semana?: number | null; ciclo?: number | null };

/** Una sesión de la rotación de running que se salteó a propósito. Se guarda en el ajuste `saltosCarrera`. */
export type SaltoCarrera = { tipo: 'larga' | 'especifica' | 'facil' | 'umbral'; ts: number };

export type SerieHecha ={ peso: number | null; reps: number; rpe: number | null; ts: number };

/** Lo prescrito y lo hecho, por separado (principio 5). */
export type SerieRegistro = {
  grupo: number;
  /** La combinación de esta serie, si no es la del ítem. */
  ejercicioId?: string;
  /** Miniserie de myo-reps o bajada de un dropset; ausente en una serie común. */
  tipo?: 'myo' | 'drop';
  /** Fotografía del objetivo al momento de prescribirlo. `peso` es el lastre en un corporal. */
  objetivo: {
    reps: { min: number; max: number } | null;
    alMenos: boolean;
    /** AMRAP con tiempo, en segundos. */
    tiempo?: number;
    /** Isométrica: `reps`, acá y en `hecho`, son segundos sosteniendo la posición. */
    segundos?: true;
    rpe: { min: number; max: number } | null;
    peso: number | null;
  };
  hecho: SerieHecha | null;
  /** Saltada a propósito (al cerrar, las no registradas quedan sin `hecho` y sin `saltada`). */
  saltada?: boolean;
};

export type ItemSesion = {
  slotId: string;
  ejercicioId: string;
  prescripcion: string;
  superserie: boolean;
  series: SerieRegistro[];
};

export type Sesion = {
  id: string;
  programaId: string;
  plantillaId: string;
  nombre: string;
  inicio: number;
  fin: number | null;
  /** Peso corporal del día, si se cargó: hace falta para el e1RM de los corporales. */
  pesoCorporal: number | null;
  nota: string;
  items: ItemSesion[];
  /** App nativa: la semana y el ciclo, en un programa con semanas. */
  semana?: number | null;
  ciclo?: number | null;
};

/** Día estresante (sección 7): horas de estrés sostenido y, opcional, de sueño. */
export type DiaEstres = { fecha: string; horas: number; sueno: number | null; nota: string };

export type Carrera = {
  id: string;
  fecha: string;
  /** `calidad` es del plan del 2026-10-05; desde el 2026-10-29 la rotación usa larga, específica, fácil y umbral. */
  /** `libre` es un guion propio u otro cardio de la app nativa: no cuenta para la rotación. */
  tipo: 'larga' | 'especifica' | 'facil' | 'umbral' | 'test' | 'calidad' | 'libre';
  distancia: number;
  tiempo: number;
  intervalos: string;
  /** Tramos a ritmo objetivo de la específica: metros de cada uno, cuántos salieron y segundos de pausa. */
  tramos?: { metros: number; reps: number; pausa: number } | null;
  nota: string;
  /** RPE de la sesión entera (0–10), el esfuerzo percibido de la carrera completa. Opcional. */
  rpe?: number | null;
  /** Pulso de la carrera entera, si se importó del reloj. */
  fc?: { media: number; max: number } | null;
  /** Vueltas del reloj (automáticas por km o marcadas a mano), si se importó. */
  vueltas?: Vuelta[];
};

/** Una vuelta tal como la cerró el reloj: metros, segundos de cronómetro y pulso medio. */
export type Vuelta = { distancia: number; tiempo: number; fc: number | null };

/** Zonas de agujetas que se preguntan; aductores primero (Contexto de entrenamiento). */
export const ZONAS = ['aductores', 'isquiotibiales', 'cuádriceps', 'glúteos', 'espalda baja', 'pecho', 'brazos'] as const;

/**
 * Cómo se amaneció al día siguiente de entrenar. Las dos escalas son 0–10 propias: recuperación
 * (0 destruido, 10 como nuevo) y agujetas (la escala que ya usa el autor; 6 o más posterga la calidad).
 */
export type Chequeo = {
  fecha: string;
  recuperacion: number | null;
  agujetas: number | null;
  zonas: string[];
  nota: string;
  /** Se cerró la tarjeta sin contestar: no se vuelve a preguntar ese día. */
  descartado?: boolean;
};

export type Ajuste = { clave: string; valor: unknown };

export class Base extends Dexie {
  ejercicios!: EntityTable<Ejercicio, 'id'>;
  programas!: EntityTable<Programa, 'id'>;
  sesiones!: EntityTable<Sesion, 'id'>;
  estres!: EntityTable<DiaEstres, 'fecha'>;
  carreras!: EntityTable<Carrera, 'id'>;
  chequeos!: EntityTable<Chequeo, 'fecha'>;
  ajustes!: EntityTable<Ajuste, 'clave'>;

  constructor(nombre = 'entreno') {
    super(nombre);
    this.version(1).stores({
      ejercicios: 'id, nombre, nivel, padreId',
      programas: 'id, activo',
      sesiones: 'id, inicio, fin, plantillaId',
      estres: 'fecha',
      carreras: 'id, fecha',
      ajustes: 'clave',
    });
    this.version(2).stores({ chequeos: 'fecha' });
  }
}

export const db = new Base();

// randomUUID solo existe en contexto seguro (HTTPS o localhost); abierta por la IP de la red local,
// por http, no está, y getRandomValues sí.
export const nuevoId = (): string =>
  crypto.randomUUID?.() ??
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');
