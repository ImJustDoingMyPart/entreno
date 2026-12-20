import { db, type Carrera, type SaltoCarrera } from './db';
import { fechaLocal, semanaDe } from './calculos';

/**
 * El programa de running vigente desde el 2026-11-02, con las sesiones de cinta acortadas el 2026-11-11, tal como está en "Programa de running" (vault
 * conocimiento, 02-Vida/Entrenamiento). Dos salidas por semana con una rotación de cuatro sesiones que
 * alterna suave y exigente: larga → específica → fácil → umbral. Secuencia, no calendario, como la
 * rotación de fuerza.
 *
 * La rotación es una cola. Cada carrera (o salto) saca de la cola la primera sesión de su tipo, así que
 * si se hace la suave en lugar de la exigente postergada, la exigente queda primera: "pasa al lugar
 * siguiente". Lo perdido no se recupera: un salto la saca igual que si se hubiera hecho.
 */

export type TipoRot = SaltoCarrera['tipo'];
export const ROTACION: TipoRot[] = ['larga', 'especifica', 'facil', 'umbral'];
export const EXIGENTE: Record<TipoRot, boolean> = { larga: false, especifica: true, facil: false, umbral: true };

/** Lo anterior es del plan de tres sesiones y no cuenta para la rotación. */
export const INICIO = '2026-10-29';

/** Escalones de la específica: se pasa al siguiente al completar la meta de tramos a ritmo. */
export const ESCALONES = [
  { metros: 400, pausa: 120, meta: 6 },
  { metros: 600, pausa: 120, meta: 4 },
  { metros: 800, pausa: 120, meta: 3 },
  { metros: 800, pausa: 90, meta: 3 },
  { metros: 800, pausa: 60, meta: 3 },
];

/** La progresiva reemplaza al umbral la tercera de cada tres ("Programa de running", 2026-12-07). */
export const UMBRALES_POR_PROGRESIVA = 2;

/** Una progresiva se registra como umbral y se reconoce por sus intervalos. */
export const esProgresiva = (c: Carrera) => c.tipo === 'umbral' && /^progresiva/i.test(c.intervalos ?? '');

export const PASOS_UMBRAL = ['2 × 8 min', '2 × 10 min', '2 × 12 min', '3 × 10 min', '20 min continuos', '25 min continuos'];

/** Cada cuántos días toca el test de 2.400 m en lugar de la específica. */
export const DIAS_TEST = 42;

const RITMO_OBJETIVO = '5:50/km (10,3 km/h)';
/** La rampa en cinta de la específica y del umbral. */
const RAMPA = 'Rampa de 2, 2 y 2 min a 7, 8 y 8,5 km/h (si 8,5 ya cuesta, terminá en 8)';

export type Propuesta = {
  /** Lo que se registra: la específica se vuelve `test` cuando toca. */
  tipo: Carrera['tipo'];
  nombre: string;
  donde: string;
  contenido: string;
  progresion: string;
  /** Para precargar el formulario de registro. */
  intervalos: string;
  km: number | null;
  tramos: { metros: number; reps: number; pausa: number } | null;
};

const tipoRot = (c: Carrera): TipoRot | null =>
  c.tipo === 'test' ? 'especifica' : (ROTACION as string[]).includes(c.tipo) ? (c.tipo as TipoRot) : null;
const desde = (carreras: Carrera[]) => carreras.filter((c) => c.fecha >= INICIO && tipoRot(c));
const delTipo = (carreras: Carrera[], t: Carrera['tipo']) =>
  desde(carreras).filter((c) => c.tipo === t).sort((a, b) => b.fecha.localeCompare(a.fecha));
const minutos = (c: Carrera) => Math.round(c.tiempo / 60 / 5) * 5;
const mmss = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
const km = (m: number) => (m / 1000).toLocaleString('es-AR', { maximumFractionDigits: 2 });

type Evento = { tipo: TipoRot; t: number; salto: SaltoCarrera | null };

function eventos(carreras: Carrera[], saltos: SaltoCarrera[]): Evento[] {
  // La carrera solo tiene fecha: cuenta al mediodía, que ordena bien contra los saltos de ese día.
  const ev: Evento[] = desde(carreras).map((c) => ({ tipo: tipoRot(c)!, t: new Date(c.fecha + 'T12:00:00').getTime(), salto: null }));
  for (const s of saltos) if (fechaLocal(new Date(s.ts)) >= INICIO) ev.push({ tipo: s.tipo, t: s.ts, salto: s });
  return ev.sort((a, b) => a.t - b.t);
}

/** Las próximas cuatro sesiones de la rotación, en orden. */
export function cola(carreras: Carrera[], saltos: SaltoCarrera[] = []): TipoRot[] {
  const q = [...ROTACION];
  for (const e of eventos(carreras, saltos)) {
    if (q.length < 8) q.push(...ROTACION);
    q.splice(q.indexOf(e.tipo), 1);
  }
  if (q.length < 4) q.push(...ROTACION);
  return q.slice(0, 4);
}

export type EstadoRotacion = {
  cola: TipoRot[];
  /** La que conviene hoy, o null si hoy ya se corrió o no se entrena. */
  sugerida: TipoRot | null;
  /** Por qué las exigentes no van hoy, si no van. */
  bloqueo: string | null;
  /** Salidas de la rotación en la semana (lunes a domingo); la meta son dos. */
  enLaSemana: number;
  /** El salto más reciente, si es lo último que movió la rotación: se puede deshacer. */
  ultimoSalto: SaltoCarrera | null;
};

/**
 * Qué toca hoy: la primera de la cola, salvo que sea exigente y haya bloqueo (menos de 48 h desde la
 * guardia, o agujetas de 6 o más); entonces, la primera suave de la cola.
 */
export function estadoRotacion(
  carreras: Carrera[],
  saltos: SaltoCarrera[],
  opts: { sinExigentePorGuardia: boolean; sinExigentePorAgujetas: boolean; noSeEntrena: boolean },
  hoy = new Date(),
): EstadoRotacion {
  const q = cola(carreras, saltos);
  const bloqueo = opts.sinExigentePorGuardia ? 'menos de 48 h desde la guardia' : opts.sinExigentePorAgujetas ? 'agujetas de 6/10 o más' : null;
  const yaHoy = carreras.some((c) => c.fecha === fechaLocal(hoy));
  const sugerida = opts.noSeEntrena || yaHoy ? null : (q.find((t) => !(EXIGENTE[t] && bloqueo)) ?? null);
  const semana = semanaDe(hoy.getTime());
  const enLaSemana = desde(carreras).filter((c) => semanaDe(new Date(c.fecha + 'T12:00:00').getTime()) === semana).length;
  return { cola: q, sugerida, bloqueo, enLaSemana, ultimoSalto: eventos(carreras, saltos).at(-1)?.salto ?? null };
}

/** La sesión de cada tipo con su progresión, a partir de lo registrado desde el inicio del programa. */
export function propuestas(carreras: Carrera[], guardiaReciente: boolean, hoy = new Date()): Record<TipoRot, Propuesta> {
  const acortada = guardiaReciente ? ', acortada por la guardia' : '';

  // Larga: 40 min la primera vez y +5 cada vez, hasta 75.
  const larga = delTipo(carreras, 'larga')[0];
  const minLarga = guardiaReciente ? 30 : larga ? Math.min(75, minutos(larga) + 5) : 40;

  // Fácil: 30 min, +5 cada dos vueltas (cuando las dos últimas duraron lo mismo).
  const [f1, f2] = delTipo(carreras, 'facil');
  const minFacil = guardiaReciente ? 20 : !f1 ? 30 : f2 && minutos(f1) === minutos(f2) ? minutos(f1) + 5 : minutos(f1);

  // Específica: el escalón de la última; si completó la meta, el siguiente.
  const esp = delTipo(carreras, 'especifica').find((c) => c.tramos);
  let i = esp ? Math.max(0, ESCALONES.findIndex((e) => e.metros === esp.tramos!.metros && e.pausa === esp.tramos!.pausa)) : 0;
  if (esp && esp.tramos!.reps >= ESCALONES[i].meta && i < ESCALONES.length - 1) i++;
  const e = ESCALONES[i];
  const sig = ESCALONES[i + 1];

  // Test: cada 6 semanas en el lugar de la específica (y el primero, si no hay ninguno).
  const test = [...carreras].filter((c) => c.tipo === 'test').sort((a, b) => b.fecha.localeCompare(a.fecha))[0];
  const diasTest = test ? Math.round((hoy.getTime() - new Date(test.fecha + 'T12:00:00').getTime()) / 86_400_000) : null;
  const tocaTest = diasTest == null || diasTest >= DIAS_TEST;

  // Umbral: un paso por cada umbral hecho; la progresiva no avanza. Va la tercera de cada tres, o sea
  // cuando los dos últimos umbrales fueron con tramos.
  const umbrales = delTipo(carreras, 'umbral');
  const paso = PASOS_UMBRAL[Math.min(umbrales.filter((c) => !esProgresiva(c)).length, PASOS_UMBRAL.length - 1)];
  const ultimaProgresiva = umbrales.findIndex(esProgresiva);
  const tocaProgresiva = (ultimaProgresiva === -1 ? umbrales.length : ultimaProgresiva) >= UMBRALES_POR_PROGRESIVA;

  return {
    larga: {
      tipo: 'larga',
      nombre: 'Larga',
      donde: 'aire libre',
      contenido: `${minLarga} min @ RPE 6 por la prueba del habla (oraciones completas), con los primeros 5 min más lentos y caminando si hace falta${acortada}. Registrá el pulso; no hay tope.`,
      progresion: `+5 min cada vez hasta 60–75; el progreso es más distancia con el mismo tiempo y RPE${larga ? ` (la última, ${km(larga.distancia)} km en ${minutos(larga)} min)` : ''}.`,
      intervalos: '',
      km: null,
      tramos: null,
    },
    especifica: tocaTest
      ? {
          tipo: 'test',
          nombre: 'Test de 2.400 m',
          donde: 'siempre en el mismo lugar',
          contenido: `Toca el test en el lugar de la específica (${test ? `el último fue hace ${Math.round(diasTest! / 7)} semanas` : 'no hay ninguno registrado'}). Rampa corta y 2.400 m a fondo.`,
          progresion: 'Cada 6 semanas, en el lugar de la específica.',
          intervalos: '',
          km: 2.4,
          tramos: null,
        }
      : {
          tipo: 'especifica',
          nombre: 'Específica',
          donde: 'cinta, 1 %',
          contenido: `${RAMPA}. Una pasada de 20 s a 10,3 km/h y 2 min a 6 km/h o menos. Después tramos de ${e.metros} m a ${RITMO_OBJETIVO} con ${mmss(e.pausa)} a 6 km/h o menos, hasta que uno cueste RPE 9 (ese cuenta) o no sostengas el ritmo, con tope de ${e.meta}. 3 min de vuelta a la calma${acortada}.`,
          progresion: `${esp ? `La última: ${esp.tramos!.reps} × ${esp.tramos!.metros} m. ` : ''}${sig ? `Con ${e.meta} × ${e.metros} m completos pasa a ${sig.metros} m con ${mmss(sig.pausa)} de pausa.` : `Último escalón: ${e.meta} × ${e.metros} m con ${mmss(e.pausa)} de pausa.`}`,
          intervalos: `${e.metros} m a 5:50/km, ${mmss(e.pausa)} de pausa`,
          km: null,
          tramos: { metros: e.metros, reps: e.meta, pausa: e.pausa },
        },
    facil: {
      tipo: 'facil',
      nombre: 'Fácil',
      donde: 'aire libre (o cinta)',
      contenido: `${minFacil} min @ RPE 6, con los primeros 5 min más lentos, y 1–2 min caminando. Después 4–6 aceleraciones de unos 20 s (5–8 s para llegar, 10 s rápido y suelto, 3–5 s para soltar), con 60–90 s suaves entre una y otra${acortada}.`,
      progresion: '+5 min de trote cada dos vueltas. Las aceleraciones se cortan si el aductor avisa.',
      intervalos: '',
      km: null,
      tramos: null,
    },
    umbral: tocaProgresiva
      ? {
          tipo: 'umbral',
          nombre: 'Progresiva',
          donde: 'cinta, 1 % (o afuera, por RPE)',
          contenido: `${minFacil} min sin rampa ni pausas: los primeros 5 más lentos, el trote @ RPE 6 y los últimos 10 @ RPE 7 (oraciones cortas). Después, 3 min de vuelta a la calma (5 afuera)${acortada}.`,
          progresion: `Va la tercera de cada tres umbrales y no avanza la progresión: el próximo umbral es ${paso}.`,
          intervalos: `Progresiva: ${minFacil} min con los últimos 10 @ RPE 7`,
          km: null,
          tramos: null,
        }
      : {
          tipo: 'umbral',
          nombre: 'Umbral',
          donde: 'cinta, 1 % (o afuera, por RPE)',
          contenido: `${RAMPA}. ${paso} @ RPE 7 (oraciones cortas)${paso.includes('×') ? ', con 2 min a 6 km/h o menos entre tramos' : ''}. 3 min de vuelta a la calma. Afuera, 10 min de rampa y 5 de vuelta a la calma.`,
          progresion: `Pasos: ${PASOS_UMBRAL.join(', ')}. Cada tres umbrales, una progresiva.`,
          intervalos: `${paso} @ RPE 7`,
          km: null,
          tramos: null,
        },
  };
}

/** Saltear una sesión: la rotación sigue con la próxima. Se guardan los últimos 30, que alcanzan. */
export async function saltearCarrera(tipo: TipoRot, saltos: SaltoCarrera[]) {
  await db.ajustes.put({ clave: 'saltosCarrera', valor: [...saltos, { tipo, ts: Date.now() }].slice(-30) });
}

export async function deshacerSaltoCarrera(salto: SaltoCarrera, saltos: SaltoCarrera[]) {
  await db.ajustes.put({ clave: 'saltosCarrera', valor: saltos.filter((s) => s.ts !== salto.ts) });
}
