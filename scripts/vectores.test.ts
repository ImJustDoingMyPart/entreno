/**
 * Vectores dorados para el port a Kotlin (PLAN-nativo.md, "Port de la lógica"). Corre cada función
 * pública de la lógica sobre una grilla de entradas y escribe el resultado en JSON, en la carpeta de
 * recursos de los tests de `:nucleo`. Los tests de Kotlin leen esos archivos y tienen que dar lo mismo:
 * si la PWA cambia una regla, el vector cambia y el test de Kotlin falla hasta que el port la siga.
 *
 * La simulación de sesiones (`sesiones.json`) es la misma en los dos lenguajes: se siembra la base,
 * se arman seis sesiones seguidas de la rotación y cada serie se registra con una regla fija. El
 * respaldo que queda (`respaldo.json`) es además el de la prueba de ida y vuelta de `:datos`.
 */
import 'fake-indexeddb/auto';
import { afterAll, beforeAll, expect, test, vi } from 'vitest';
import { mkdirSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import * as rpe from '../src/lib/rpe';
import { describir, interpretar, rol } from '../src/lib/prescripcion';
import { asignarCargas, desplegar, redondear } from '../src/lib/carga';
import { calentamiento } from '../src/lib/calentamiento';
import { aSegundos, carga, fecha, hecha, kg, objetivo, reloj, ritmo, signo } from '../src/lib/formato';
import { desvios, semanaDe, senalesFatiga, serieE1rm, volumenSemanal } from '../src/lib/calculos';
import { actividadDeAyer, avisos, toca } from '../src/lib/chequeo';
import { cola, estadoRotacion, propuestas } from '../src/lib/plancarrera';
import { alternar, casillas, derivar, mismas, nombrar, resolver } from '../src/lib/variantes';
import { resaltar } from '../src/lib/resaltar';
import { exportarMarkdown } from '../src/lib/paraIA';
import { db } from '../src/lib/db';
import type { Carrera, Chequeo, Ejercicio, SaltoCarrera, SerieRegistro, Sesion } from '../src/lib/db';
import { sugerir } from '../src/lib/sugerencia';
import { sembrarSiVacia } from '../src/lib/semilla';
import { AJUSTES_INICIALES, armarSesion, combinacionesNuevas, orden, recalcular, siguientePlantilla, sinOpcionales } from '../src/lib/sesion';
import { exportarJSON, exportarTexto } from '../src/lib/respaldo';
import { evaluar } from '../src/lib/estres';
import { Encoder, Profile } from '@garmin/fitsdk';
import { leerFit } from '../src/lib/reloj';

// Las fechas locales de los vectores son las de Buenos Aires en cualquier máquina; Kotlin usa la misma zona.
process.env.TZ = 'America/Argentina/Buenos_Aires';

const OUT = fileURLToPath(new URL('../android/nucleo/src/jvmTest/resources/vectores/', import.meta.url));
const escribir = (nombre: string, v: unknown) => writeFileSync(OUT + nombre, JSON.stringify(v, null, 1) + '\n');

/** Inicio de la primera sesión simulada: lunes 2026-11-02, 10:00 en Buenos Aires. */
const BASE = Date.UTC(2026, 10, 2, 13, 0, 0);
const DIA = 86_400_000;

beforeAll(() => {
  mkdirSync(OUT, { recursive: true });
  // Ids y relojes fijos: el respaldo sale igual en cada corrida y el diff de git muestra solo cambios reales.
  let n = 0;
  vi.spyOn(crypto, 'randomUUID').mockImplementation(() => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}` as `${string}-${string}-${string}-${string}-${string}`);
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(BASE);
});
afterAll(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

test('rpe', () => {
  const v: unknown[] = [];
  for (let reps = 1; reps <= 20; reps++)
    for (let r = 4; r <= 10; r += 0.25) {
      v.push({ reps, rpe: r, enTabla: rpe.enTabla(reps, r), fraccion: rpe.fraccion(reps, r), e1rm100: rpe.e1rm(100, reps, r) });
    }
  const esperados: unknown[] = [];
  for (const peso of [60, 100, 137.5, 180]) for (let reps = 1; reps <= 12; reps++) esperados.push({ peso, reps, unoRM: 190, rpe: rpe.rpeEsperado(peso, reps, 190) });
  escribir('rpe.json', { tabla: v, esperados });
  expect(v.length).toBeGreaterThan(400);
});

test('prescripcion', () => {
  const lineas = [
    '8@7, 62.5% x8', '6@7, 67.5% x6', '1x6-8@9, 3x8@70%', '2x1-3@7-9, 2x3-5@7-9', '2x3-5@7-9', '2x3-6@7-9', '2x5-8@8-9',
    '2x6-10@8', '2x6@7-9 +cluster 20s # de a 2', '3x1-3@7-9', '5-8@8-9, 5-8@9-10 +drop 1x100%', '5-8@8-9, amrap',
    '6-10@8-9, 6-10@9 +myo 2x4', '7min amrap', 'amrap', '8@7 # sin cinto', '3x5@70%', '3x5@70%ref', '3x5 -10%', '4x8 20kg',
    '3x5 62,5%', '8+@9', '1@8; 3x3 -12%', 'x5', '3X5 @ 8', '1@8, 2x3 +5%', '3x12-20@8', '2x5@8 # nota # con almohadilla',
    '5@8,62,5%x5', '1@9.5', '3x5@8.5-9.5', '4x6 2,5kg', '1x1@10, 3x3@80%ref',
    '4x40s@8', '3x20-40s@7-8', '3x20-40 seg', '30s+', '3x30s 10kg', '40s@8, 2x30s', '3x5@8s', '3x30s +myo 2x5', '3x30s@70%', '3x30s@80%ref',
    '', '3x', '@', 'hola', '3x5 -10%, 1@8', '1@8, -12% 3x3', '1@8, 3x3 @+5%', '3x5@11', '3x8-5@8', '0x5@8', '3x5@8@9', '3x5 20kg 30kg', '-10%', '3x5 x5', '5 6',
  ];
  const v = lineas.map((l) => {
    const r = interpretar(l);
    return {
      linea: l,
      resultado: r,
      describir: r.ok ? r.valor.grupos.map(describir) : null,
      roles: r.ok ? r.valor.grupos.map((_, i) => rol(r.valor, i)) : null,
    };
  });
  escribir('prescripcion.json', v);
});

test('carga', () => {
  const redondeos: unknown[] = [];
  for (const kgs of [0, 1.2, 61.24, 61.25, 61.26, 99.99, 137.5, 142.3, -3.7]) for (const inc of [1, 2.5, 5]) redondeos.push({ kg: kgs, inc, r: redondear(kgs, inc) });

  // Asignación de cargas a una sesión a medio hacer: el top ya registrado mueve las back-offs.
  const casos: unknown[] = [];
  const lineas = ['6-8@7, 2x8@65%', '1@8, -12% 3x3', '2x6-10@8', '5-8@8-9, 5-8@9-10 +drop 1x100%', '6-10@8-9, 6-10@9 +myo 2x4', '3x5@70%ref', '4x8 20kg', '3x5@80%', '5-8@8-9, amrap', '4x40s@8', '8@8, 2x30s@8'];
  for (const linea of lineas)
    for (const corporal of [false, true])
      for (const hechoTop of [null, { peso: corporal ? 10 : 140, reps: 6, rpe: 8.5, ts: 0 }]) {
        const r = interpretar(linea);
        if (!r.ok) throw new Error(r.error);
        const series = desplegar(r.valor).map((d) => ({ ...d, hecho: null as null | typeof hechoTop }));
        if (hechoTop) series[0].hecho = hechoTop;
        const ctx = { e1rmRef: 190, e1rmUltimo: 180, corporal, pesoCorporal: 79, incremento: 2.5 };
        const e1rmDe = (s: (typeof series)[number]) => {
          const h = s.hecho;
          if (!h || h.rpe == null || s.tipo) return null;
          return rpe.e1rm(corporal ? 79 + (h.peso ?? 0) : (h.peso ?? 0), h.reps, h.rpe);
        };
        casos.push({ linea, corporal, hechoTop, series: asignarCargas(r.valor, series, ctx, e1rmDe) });
      }
  escribir('carga.json', { redondeos, casos });
});

test('calentamiento y formato', () => {
  const cal: unknown[] = [];
  for (const top of [20, 35, 60, 100, 140, 142.5, 190, 230])
    for (const prioritario of [true, false])
      for (const conCinto of [false, true])
        for (const desde of [null, 60])
          cal.push({ top, prioritario, conCinto, desde, r: calentamiento(top, { barra: 20, disco: 10, desde, conCinto, prioritario }) });

  const nums = [null, 0, 1, 2.5, 62.5, 137.5, 1234.5, 0.125, 10.005, -7.5, 99.999];
  const formato = {
    kg: nums.map((n) => ({ n, r: kg(n) })),
    carga: nums.flatMap((n) => [false, true].map((corporal) => ({ n, corporal, r: carga(n, corporal) }))),
    hecha: [
      { h: { peso: 140, reps: 5, rpe: 8.5, ts: 0 }, corporal: false },
      { h: { peso: null, reps: 12, rpe: null, ts: 0 }, corporal: false },
      { h: { peso: 0, reps: 8, rpe: 9, ts: 0 }, corporal: true },
      { h: { peso: -10, reps: 6, rpe: 7.5, ts: 0 }, corporal: true },
      { h: { peso: null, reps: 30, rpe: null, ts: 0 }, corporal: true },
    ].map((x) => ({ ...x, r: hecha(x.h, x.corporal) })),
    hechaSegundos: [
      { h: { peso: 0, reps: 40, rpe: 8, ts: 0 }, corporal: true },
      { h: { peso: 10, reps: 30, rpe: null, ts: 0 }, corporal: true },
      { h: { peso: 20, reps: 30, rpe: 7.5, ts: 0 }, corporal: false },
      { h: { peso: null, reps: 30, rpe: 7, ts: 0 }, corporal: false },
    ].map((x) => ({ ...x, r: hecha(x.h, x.corporal, true) })),
    objetivo: [
      { o: { reps: { min: 6, max: 8 }, alMenos: false, rpe: { min: 7, max: 7 }, peso: 142.5 }, corporal: false },
      { o: { reps: { min: 8, max: 8 }, alMenos: true, rpe: { min: 9, max: 9 }, peso: null }, corporal: false },
      { o: { reps: null, alMenos: false, tiempo: 420, rpe: null, peso: 0 }, corporal: true },
      { o: { reps: null, alMenos: false, rpe: null, peso: 15 }, corporal: true },
      { o: { reps: { min: 40, max: 40 }, alMenos: false, segundos: true as const, rpe: { min: 8, max: 8 }, peso: 0 }, corporal: true },
      { o: { reps: { min: 20, max: 40 }, alMenos: true, segundos: true as const, rpe: null, peso: 10 }, corporal: true },
      { o: { reps: { min: 3, max: 6 }, alMenos: false, rpe: { min: 7, max: 9 }, peso: 62.5 }, corporal: false },
    ].map((x) => ({ ...x, r: objetivo(x.o, x.corporal) })),
    reloj: [0, 0.4, 59.6, 61, 240, 3599, 3600, 3725.2, -5].map((s) => ({ s, r: reloj(s) })),
  };
  escribir('calentamiento.json', cal);
  escribir('formato.json', formato);
});

test('estrés', () => {
  // Hoy fijo: miércoles 2026-11-11. Cada caso es una lista de días y si hubo fuerza después.
  const hoy = new Date(2026, 10, 11, 12);
  const casos = [
    { estres: [{ fecha: '2026-11-11', horas: 24, sueno: null, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-10', horas: 24, sueno: 4, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-09', horas: 24, sueno: null, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-08', horas: 24, sueno: null, nota: '' }], fuerza: ['2026-11-10'] },
    { estres: [{ fecha: '2026-11-11', horas: 12, sueno: null, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-10', horas: 12, sueno: 6, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-10', horas: 12, sueno: 8, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-02', horas: 24, sueno: null, nota: '' }], fuerza: [] },
    { estres: [{ fecha: '2026-11-06', horas: 22, sueno: null, nota: '' }, { fecha: '2026-11-09', horas: 21, sueno: null, nota: '' }], fuerza: [] },
  ];
  const v = casos.map((c) => {
    const sesiones = c.fuerza.map((f, i) => ({ id: `f${i}`, inicio: new Date(f + 'T10:00:00').getTime(), fin: new Date(f + 'T11:00:00').getTime() }) as Sesion);
    return { ...c, hoy: '2026-11-11', r: evaluar(c.estres, sesiones, hoy) };
  });
  escribir('estres.json', v);
});

/**
 * La sugerencia sobre una grilla: ejercicio (con o sin referencia, corporal, carga fija), una vez
 * anterior del mismo slot (o ninguna, o una de otro slot con más repeticiones, que fuerza el descuento
 * por repetición) y lo hecho hoy (nada, una serie dentro del RPE o una pasada).
 */
test('sugerencia', () => {
  const ejs: Ejercicio[] = [
    { id: 'e1', nombre: 'Barra', nivel: 'basico', padreId: null, variantes: [], corporal: false, musculos: {}, e1rmRef: 190 },
    { id: 'e2', nombre: 'Sin ref', nivel: 'secundario', padreId: null, variantes: [], corporal: false, musculos: {}, e1rmRef: null },
    { id: 'e3', nombre: 'Corporal', nivel: 'accesorio', padreId: null, variantes: [], corporal: true, musculos: {}, e1rmRef: 125 },
    { id: 'e4', nombre: 'Fija', nivel: 'accesorio', padreId: null, variantes: [], corporal: false, musculos: {}, e1rmRef: 22.5, cargaFija: 18 },
  ];
  const lineas = ['3x1-3@7-9', '2x6-10@8', '2x3-5@8-9', 'amrap', '7min amrap', '3x5@70%', '5-8@8-9, 5-8@9-10 +drop 1x100%', '3x5-15s@7-8', '4x40s@8', '1x10s'];
  const serie = (grupo: number, peso: number | null, reps: number, r: number | null, tipo?: 'drop'): SerieRegistro => ({
    grupo, ...(tipo ? { tipo } : {}), objetivo: { reps: { min: 1, max: 10 }, alMenos: false, rpe: null, peso: null }, hecho: { peso, reps, rpe: r, ts: 1 },
  });
  const casos: unknown[] = [];
  for (const ej of ejs)
    for (const linea of lineas) {
      const p = interpretar(linea);
      if (!p.ok) throw new Error(p.error);
      const peso = ej.corporal ? 10 : ej.cargaFija ?? 100;
      const historias: Record<string, Sesion[]> = {
        nada: [],
        mismoSlot: [0, 1].map((k) => ({
          id: `h${k}`, programaId: 'p', plantillaId: 'd', nombre: 'D', inicio: 1000 * (k + 1), fin: 1000 * (k + 1) + 1, pesoCorporal: 80, nota: '',
          items: [{ slotId: 'slot', ejercicioId: ej.id, prescripcion: linea, superserie: false, series: [
            serie(0, peso, k === 0 ? 3 : 10, k === 0 ? 8 : 9.5), serie(0, peso, 10, 8), serie(1, peso, 6, 10), serie(1, peso / 2, 9, null, 'drop'),
          ] }],
        })),
        otroSlot: [{
          id: 'h9', programaId: 'p', plantillaId: 'd', nombre: 'D', inicio: 5000, fin: 5001, pesoCorporal: null, nota: '',
          items: [{ slotId: 'otro', ejercicioId: ej.id, prescripcion: '8@8', superserie: false, series: [serie(0, peso, 8, 7.5)] }],
        }],
        // Tope del rango en todas las series, sin pasar el RPE: la que sube la carga.
        tope: [{
          id: 'h7', programaId: 'p', plantillaId: 'd', nombre: 'D', inicio: 7000, fin: 7001, pesoCorporal: 79, nota: '',
          items: [{ slotId: 'slot', ejercicioId: ej.id, prescripcion: linea, superserie: false, series: [
            serie(0, peso, 12, 7), serie(0, peso, 12, 7), serie(1, peso, 12, 7), serie(1, peso, 12, 7),
          ] }],
        }],
        incompleta: [{
          id: 'h8', programaId: 'p', plantillaId: 'd', nombre: 'D', inicio: 6000, fin: 6001, pesoCorporal: 79, nota: '',
          items: [{ slotId: 'slot', ejercicioId: ej.id, prescripcion: linea, superserie: false, series: [
            serie(0, peso, 2, 9), { grupo: 0, objetivo: { reps: null, alMenos: false, rpe: null, peso: null }, hecho: null },
          ] }],
        }],
      };
      const hoys: Record<string, SerieRegistro[]> = { nada: [], bien: [serie(0, peso, 3, 8)], pasada: [serie(0, peso, 3, 10)] };
      for (const [h, sesiones] of Object.entries(historias))
        for (const [hh, hoy] of Object.entries(hoys))
          p.valor.grupos.forEach((g, grupo) => {
            const d = { ej, slotId: 'slot', prescripcion: linea, grupo, g, hoy, sesionId: 'hoy', sesiones, pesoCorporal: 79, incremento: 2.5 };
            casos.push({ ej: ej.id, linea, historia: h, hoy: hh, grupo, r: sugerir(d) });
          });
    }
  escribir('sugerencia.json', { ejercicios: ejs, casos });
});

/**
 * La regla fija con que se registra cada serie en la simulación. Kotlin la repite tal cual
 * (`SimulacionTest.kt`): cualquier diferencia en lo armado viene de la lógica, no de la prueba.
 */
function registrar(s: Sesion, k: number, idx: number, item: number, serie: number, corporal: boolean) {
  const x = s.items[item].series[serie];
  if (k === 3 && idx % 5 === 4) {
    x.saltada = true;
    return;
  }
  const o = x.objetivo;
  const peso = o.peso ?? (corporal ? 0 : 40);
  const reps = o.reps ? (k % 2 === 0 ? o.reps.max : o.reps.min) : o.tiempo ? 50 : 12;
  const rpeHecho = o.rpe ? Math.min(10, o.rpe.max + (idx % 3 === 0 ? 0.5 : 0)) : x.tipo ? null : 8;
  x.hecho = { peso, reps, rpe: rpeHecho, ts: s.inicio + (idx + 1) * 60_000 };
}

test('sesiones simuladas y respaldo', async () => {
  await sembrarSiVacia();
  const ejercicios = new Map((await db.ejercicios.toArray()).map((e) => [e.id, e]));
  const programa = (await db.programas.toArray()).find((p) => p.activo)!;
  const ajustes = AJUSTES_INICIALES;
  const sesiones: Sesion[] = [];
  const pasos: unknown[] = [];

  for (let k = 0; k < 6; k++) {
    const plantilla = siguientePlantilla(programa, sesiones)!;
    const pl = k % 2 === 0 ? sinOpcionales(plantilla) : plantilla;
    const s = armarSesion(programa, pl, ejercicios, sesiones, ajustes, k === 4);
    s.inicio = BASE + k * 2 * DIA;
    const armada = structuredClone(s.items);
    const ord = orden(s);
    ord.forEach((p, idx) => {
      const ej = ejercicios.get(s.items[p.item].ejercicioId)!;
      registrar(s, k, idx, p.item, p.serie, ej.corporal);
      if (s.items[p.item].series[p.serie].hecho) recalcular(s, p.item, ej, sesiones, ajustes);
    });
    s.fin = s.inicio + 3_600_000;
    pasos.push({ k, plantillaId: pl.id, recortar: k === 4, orden: ord, armada, final: s.items });
    sesiones.push(s);
  }
  escribir('sesiones.json', { ajustes, pasos });

  await db.sesiones.bulkAdd(sesiones);
  await db.estres.add({ fecha: '2026-11-05', horas: 24, sueno: 5, nota: 'guardia' });
  await db.ajustes.put({ clave: 'saltos', valor: [] });
  await db.carreras.add({ id: 'c1', fecha: '2026-11-03', tipo: 'facil', distancia: 6000, tiempo: 2160, intervalos: '', nota: '', rpe: 4, fc: { media: 142, max: 158 }, vueltas: [{ distancia: 1000, tiempo: 362, fc: 138 }] });
  await db.chequeos.add({ fecha: '2026-11-03', recuperacion: 7, agujetas: 3, zonas: ['aductores'], nota: '' });
  writeFileSync(OUT + 'respaldo.json', await exportarJSON());
});

/** Instante local: mes de 1 a 12. */
const t = (mes: number, dia: number, hora = 8) => new Date(2026, mes - 1, dia, hora).getTime();

const carrera = (fecha: string, tipo: Carrera['tipo'], min = 30, extra: Partial<Carrera> = {}): Carrera =>
  ({ id: fecha + tipo, fecha, tipo, distancia: 5000, tiempo: min * 60, intervalos: '', nota: '', ...extra });

test('formato: fechas, ritmo y signo', () => {
  escribir('formato2.json', {
    fecha: ['2026-11-01', '2026-11-02', '2026-12-31', '2027-01-09'].map((f) => ({ f, r: fecha(f) })),
    aSegundos: ['14:30', '1:02:10', '90', ' 5:00 ', '', '5:', 'a:10', '-1:00', '12,5'].map((s) => ({ s, r: aSegundos(s) })),
    ritmo: [[5000, 1800], [2400, 840], [1000, 359.6], [0, 100], [100, 0], [21097.5, 7200]].map(([m, s]) => ({ m, s, r: ritmo(m, s) })),
    signo: [null, 0, 0.05, 0.15, 0.25, 0.35, 0.75, 1, -0.25, -0.35, 1.45, 2.55, -3.05, 12.349, 1 / 3, -2 / 3].map((n) => ({ n, r: signo(n) })),
  });
});

test('cálculos del historial', async () => {
  const ejercicios = await db.ejercicios.toArray();
  const mapa = new Map(ejercicios.map((e) => [e.id, e]));
  const sesiones = await db.sesiones.toArray();
  // Un historial armado para que salten las dos señales de fatiga: top con la misma carga y RPE que sube.
  const cansado: Sesion[] = [7, 7.5, 8.5, 9.5].map((r, i) => ({
    id: `c${i}`, programaId: 'p', plantillaId: 'd', nombre: 'D', inicio: t(11, 2 + i), fin: t(11, 2 + i, 9), pesoCorporal: null, nota: '',
    items: [{ slotId: 's', ejercicioId: ejercicios[0].id, prescripcion: '5@8, 2x5@70%', superserie: false, series: [
      { grupo: 0, objetivo: { reps: { min: 5, max: 5 }, alMenos: false, rpe: { min: 8, max: 8 }, peso: 100 }, hecho: { peso: 100, reps: 5, rpe: r, ts: 1 } },
      { grupo: 1, objetivo: { reps: { min: 5, max: 5 }, alMenos: false, rpe: null, peso: 80 }, hecho: { peso: 80, reps: 5, rpe: r - 1, ts: 2 } },
    ] }],
  }));
  const semanas = [t(11, 1), t(11, 2, 0), t(11, 8, 23), t(11, 9), t(1, 1), t(12, 31)].map((x) => ({ t: x, r: semanaDe(x) }));
  const historias = [sesiones, cansado].map((h) => ({
    sesiones: h,
    porEjercicio: ejercicios.map((ej) => ({
      id: ej.id, puntos: serieE1rm(ej, h, 79), desvios: desvios(ej, h, 79), senales: senalesFatiga(ej, h, 79),
    })),
    volumen: [...new Set(h.map((s) => semanaDe(s.inicio)))].map((semana) => ({ semana, r: volumenSemanal(h, mapa, semana) })),
  }));
  expect(historias[1].porEjercicio[0].senales).toHaveLength(2);
  escribir('calculos.json', { ejercicios, semanas, historias });
});

test('chequeo', () => {
  const sesiones = [{ id: 's', programaId: 'p', plantillaId: 'd', nombre: 'Día 1', inicio: t(11, 8, 23), fin: t(11, 8, 23) + 1, pesoCorporal: null, nota: '', items: [] }] as Sesion[];
  const carreras = (['facil', 'larga', 'especifica', 'test'] as const).map((tipo, i) => carrera(`2026-11-0${5 + i}`, tipo));
  const ch = (x: Partial<Chequeo>): Chequeo => ({ fecha: '2026-11-09', recuperacion: 7, agujetas: 0, zonas: [], nota: '', ...x });
  const listas: Chequeo[][] = [
    [], [ch({})], [ch({ descartado: true, agujetas: 9 })], [ch({ agujetas: 6, zonas: ['aductores'] })], [ch({ agujetas: 5.5, recuperacion: 3 })],
    [ch({ agujetas: null, recuperacion: null })], [ch({ agujetas: 2, zonas: ['pecho', 'aductores'], recuperacion: 3.5 })],
  ];
  const casos = listas.flatMap((chequeos) =>
    [t(11, 6, 0), t(11, 8, 12), t(11, 9, 1), t(11, 12)].map((hoy) => ({
      chequeos, hoy, ayer: actividadDeAyer(sesiones, carreras, new Date(hoy)), toca: toca(chequeos, sesiones, carreras, new Date(hoy)), dia: avisos(chequeos, new Date(hoy)),
    })),
  );
  escribir('chequeo.json', { sesiones, carreras, casos });
});

test('plan de carrera', () => {
  const tr = (metros: number, reps: number, pausa: number) => ({ tramos: { metros, reps, pausa } });
  const salto = (tipo: SaltoCarrera['tipo'], dia: number): SaltoCarrera => ({ tipo, ts: t(11, dia, 20) });
  const historias: { carreras: Carrera[]; saltos: SaltoCarrera[] }[] = [
    { carreras: [], saltos: [] },
    { carreras: [carrera('2026-10-20', 'facil'), carrera('2026-10-22', 'calidad'), carrera('2026-11-01', 'calidad')], saltos: [] },
    { carreras: [carrera('2026-11-01', 'larga', 41, { distancia: 6005 })], saltos: [salto('especifica', 2)] },
    { carreras: [carrera('2026-11-01', 'test', 15), carrera('2026-11-03', 'especifica', 30, tr(400, 5, 120)), carrera('2026-11-04', 'facil', 30), carrera('2026-11-06', 'facil', 31)], saltos: [] },
    { carreras: [carrera('2026-11-01', 'test', 15), carrera('2026-11-04', 'especifica', 30, tr(400, 6, 120)), carrera('2026-11-05', 'umbral'), carrera('2026-11-06', 'facil', 30), carrera('2026-11-07', 'facil', 40)], saltos: [salto('larga', 8)] },
    { carreras: [carrera('2026-11-01', 'test'), carrera('2026-11-04', 'especifica', 30, tr(800, 3, 60)), carrera('2026-11-05', 'larga', 74)], saltos: [] },
    { carreras: [carrera('2026-11-01', 'test'), carrera('2026-11-04', 'especifica', 30, tr(500, 2, 100)), ...Array.from({ length: 9 }, (_, i) => carrera(`2026-11-${10 + i}`, 'umbral'))], saltos: [] },
    { carreras: Array.from({ length: 7 }, (_, i) => carrera(`2026-11-${10 + i}`, 'larga', 38 + i)), saltos: [salto('umbral', 9), salto('facil', 20)] },
    // La progresiva: la tercera de cada tres umbrales, marcada en los intervalos, no avanza el paso.
    { carreras: [carrera('2026-11-05', 'umbral'), carrera('2026-11-09', 'umbral')], saltos: [] },
    { carreras: [carrera('2026-11-05', 'umbral'), carrera('2026-11-09', 'umbral'), carrera('2026-11-13', 'umbral', 30, { intervalos: 'Progresiva: 30 min con los últimos 10 @ RPE 7' })], saltos: [] },
  ];
  const opciones = [
    { sinExigentePorGuardia: false, sinExigentePorAgujetas: false, noSeEntrena: false },
    { sinExigentePorGuardia: true, sinExigentePorAgujetas: true, noSeEntrena: false },
    { sinExigentePorGuardia: false, sinExigentePorAgujetas: true, noSeEntrena: false },
    { sinExigentePorGuardia: false, sinExigentePorAgujetas: false, noSeEntrena: true },
  ];
  const casos = historias.map((h) => ({
    ...h,
    cola: cola(h.carreras, h.saltos),
    // El 13/12 a las 0 y a las 23 caen de un lado y otro del redondeo de los 42 días del test.
    hoys: [t(11, 4), t(11, 5), t(11, 16, 23), t(12, 12, 23), t(12, 13, 1), t(12, 20)].map((hoy) => ({
      hoy,
      estados: opciones.map((o) => ({ opciones: o, r: estadoRotacion(h.carreras, h.saltos, o, new Date(hoy)) })),
      propuestas: [false, true].map((guardia) => ({ guardia, r: propuestas(h.carreras, guardia, new Date(hoy)) })),
    })),
  }));
  escribir('plancarrera.json', casos);
});

test('variantes y resaltado', () => {
  const ej = (id: string, nombre: string, variantes: string[], padreId: string | null = null, extra: Partial<Ejercicio> = {}): Ejercicio =>
    ({ id, nombre, nivel: padreId ? 'secundario' : 'basico', padreId, variantes, corporal: false, musculos: { cuádriceps: 1 }, e1rmRef: null, ...extra });
  const raiz = ej('sq', 'Sentadilla', ['barra baja', 'cinto'], null, { calentarDesde: 40 });
  const todos = [raiz, ej('pines', 'Sentadilla con pines', ['barra baja', 'pines'], 'sq'), ej('alta', 'Alta', ['barra alta', 'pausa', 'piernas juntas'], 'sq'), ej('vieja', 'Vieja', ['pausa'], 'sq', { archivado: true })];
  const combos = [[], ['barra baja'], ['Barra  Baja', 'cinturón'], ['pausa'], ['barra baja', 'cinto', 'pausa'], ['barra baja', 'pausa', 'tempo 0-0-2', 'pines'], ['barra alta', 'cinto'], ['pines', 'barra baja'], ['barra alta', 'pausa', 'piernas juntas'], ['tempo 3-1-0', 'agarre cerrado']];
  const alternadas = combos.flatMap((vs) => ['cinturón', 'pines', 'tempo', 'barra alta', 'barra baja'].flatMap((c) => ['', ' 0-0-2 '].map((valor) => ({ vs, c, valor, r: alternar(vs, c, valor) }))));
  escribir('variantes.json', {
    todos,
    combos: combos.map((vs) => ({ vs, resuelve: resolver(raiz, vs, todos)?.id ?? null, nombre: nombrar(raiz, vs), derivada: derivar(raiz, vs, 'nueva'), mismas: mismas(vs, raiz.variantes) })),
    alternadas,
    casillas: casillas(todos),
  });

  const lineas = ['3 x 5 @ 8', '2x1-3@7-9, 2x3-5@7-9', '62.5% x8', '-10% 2x8', '+ 5% x3', '15@9 +myo 4x5', '7min amrap', '7 MIN AMRAP', '1xAMRAP@9 # sin cinto', '3x8 @100kg # a # b', '3x5@80%ref', '3x5+ @ 7,5', '3X5 @', '3x', 'cualquier cosa <b> & más', '', '8@7, 62,5% x8', '8@9 +drop 2x20%', '4x40s@8', '3x20-40 seg+ 10kg', '3x5 sin cinto'];
  escribir('resaltar.json', lineas.map((linea) => ({ linea, tramos: resaltar(linea) })));
});

test('texto para IA y texto plano', async () => {
  const ejercicios = await db.ejercicios.toArray();
  const mapa = new Map(ejercicios.map((e) => [e.id, e]));
  const programa = (await db.programas.toArray()).find((p) => p.activo)!;
  const sesiones = await db.sesiones.toArray();
  // Casos que la simulación no tiene: ejercicio borrado, corporal asistido, nota, serie saltada y una
  // sesión de la noche (en UTC ya es el día siguiente).
  const corporal = ejercicios.find((e) => e.corporal)!;
  const obj = { reps: null, alMenos: false, tiempo: 420, rpe: null, peso: null };
  sesiones.push({
    id: 'extra', programaId: programa.id, plantillaId: 'x', nombre: 'Suelta', inicio: t(11, 20, 22), fin: t(11, 20, 23), pesoCorporal: null, nota: 'terminé tarde',
    items: [
      { slotId: 'a', ejercicioId: corporal.id, prescripcion: 'no se entiende', superserie: false, series: [
        { grupo: 0, objetivo: obj, hecho: { peso: -10, reps: 40, rpe: null, ts: 1 } },
        { grupo: 0, objetivo: { reps: { min: 8, max: 10 }, alMenos: true, rpe: null, peso: 0 }, hecho: { peso: 0, reps: 20, rpe: 9, ts: 2 } },
        { grupo: 0, objetivo: obj, hecho: null, saltada: true },
        { grupo: 0, tipo: 'drop', objetivo: { reps: null, alMenos: false, rpe: null, peso: null }, hecho: { peso: null, reps: 5, rpe: null, ts: 3 } },
      ] },
      { slotId: 'b', ejercicioId: 'borrado', prescripcion: '5@8', superserie: true, series: [{ grupo: 0, objetivo: obj, hecho: null }] },
    ],
  });
  const carreras = [
    ...(await db.carreras.toArray()),
    carrera('2026-11-04', 'especifica', 31, { distancia: 4805, tramos: { metros: 400, reps: 6, pausa: 120 }, intervalos: '400 m', nota: 'cinta', fc: { media: 150, max: 171 }, vueltas: [{ distancia: 999.6, tiempo: 359.5, fc: null }] }),
  ];
  const estres = [...(await db.estres.toArray()), { fecha: '2026-11-04', horas: 12.5, sueno: null, nota: '' }];
  const chequeos: Chequeo[] = [
    ...(await db.chequeos.toArray()),
    { fecha: '2026-11-04', recuperacion: null, agujetas: null, zonas: [], nota: 'solo nota' },
    { fecha: '2026-11-05', recuperacion: 5, agujetas: 4, zonas: [], nota: '', descartado: true },
    { fecha: '2026-11-06', recuperacion: null, agujetas: null, zonas: [], nota: '' },
  ];
  const datos = { sesiones, carreras, estres, chequeos, pesoCorporal: 79 };
  const hoy = new Date(t(11, 21));
  const markdown = [
    { desde: null, conPrograma: true },
    { desde: '2026-11-05', conPrograma: false },
    { desde: '2027-01-01', conPrograma: false },
  ].map((c) => ({ ...c, r: exportarMarkdown({ ...datos, ejercicios: mapa, programa: c.conPrograma ? programa : null, desde: c.desde, hoy }) }));
  escribir('texto.json', { ...datos, ejercicios, programa, hoy: '2026-11-21', markdown, plano: exportarTexto([...sesiones], mapa) });
});

test('combinaciones: variantes por grupo', () => {
  const sq: Ejercicio = { id: 'sq', nombre: 'Sentadilla', nivel: 'basico', padreId: null, variantes: ['barra baja', 'cinto'], corporal: false, musculos: { cuádriceps: 1 }, e1rmRef: 190 };
  const todos = new Map([[sq.id, sq]]);
  const lineas = [
    '1x3 @8 cinto, 3x5 -10% pausa', '1x1 @9 cinto, 2x3 @8 sin cinto', '3x5 @7 tempo 0-0-2', '3x5@70% pines barra alta',
    '2x5@8 agarre cerrado sin barra baja', '8@8 Cinturon', '3x5 sumo', '3x5 pausa @8', '3x5 sin', '3x5 tempo', '3x5@80%ref pausa # nota',
  ];
  const casos = lineas.map((linea) => {
    const programa = { id: 'p', nombre: 'P', activo: true, plantillas: [{ id: 'd1', nombre: 'D', slots: [{ id: 's1', ejercicioId: 'sq', prescripcion: linea, superserie: false }] }] };
    const r = interpretar(linea);
    const nuevas = combinacionesNuevas(programa.plantillas[0], todos);
    const sesion = armarSesion(programa, programa.plantillas[0], todos, [], AJUSTES_INICIALES, false);
    return { linea, resultado: r, describir: r.ok ? r.valor.grupos.map(describir) : null, resaltado: resaltar(linea), nuevas, items: sesion.items };
  });
  escribir('combinaciones.json', { ejercicio: sq, casos });
});

/**
 * FIT sintéticos (ningún FIT real entra al repo) con lo que resume la PWA. Kotlin los lee con el SDK de
 * Java y tiene que dar lo mismo (`LectorFitTest`). Los bytes van en base64.
 */
test('fit', async () => {
  const fit = (o: { sport?: string; subSport?: string; gps?: boolean; sesion?: boolean; fc?: boolean; cadencia?: number }) => {
    const e = new Encoder();
    const w = (m: Record<string, unknown>) => e.writeMesg(m as unknown as Parameters<typeof e.writeMesg>[0]);
    const inicio = new Date('2026-12-03T10:12:05Z');
    const t = (s: number) => new Date(inicio.getTime() + s * 1000);
    w({ mesgNum: Profile.MesgNum.FILE_ID, type: 'activity', manufacturer: 'zepp', timeCreated: inicio });
    for (let s = 0; s < 5; s++)
      w({ mesgNum: Profile.MesgNum.RECORD, timestamp: t(s), heartRate: 120 + s, distance: s * 2.5, ...(o.gps ? { positionLat: 100, positionLong: 100 } : {}) });
    const vueltas = [[1000, 452.4, 148], [1000, 441, 155], [312.5, 140, null]] as const;
    let acum = 0;
    for (const [d, s, fc] of vueltas) {
      w({ mesgNum: Profile.MesgNum.LAP, timestamp: t(acum + s), startTime: t(acum), totalDistance: d, totalTimerTime: s, totalElapsedTime: s + 3, ...(fc != null ? { avgHeartRate: fc } : {}) });
      acum += s;
    }
    if (o.sesion !== false)
      w({
        mesgNum: Profile.MesgNum.SESSION, timestamp: t(acum), startTime: inicio, sport: o.sport ?? 'running', subSport: o.subSport ?? 'street',
        totalDistance: 2312.5, totalTimerTime: 1033.4, totalElapsedTime: 1050,
        ...(o.fc !== false ? { avgHeartRate: 151, maxHeartRate: 172 } : {}),
        ...(o.cadencia ? { avgCadence: o.cadencia } : {}),
      });
    return e.close();
  };
  const casos = [
    { nombre: 'calle', bytes: fit({ gps: true, cadencia: 82 }) },
    { nombre: 'cinta', bytes: fit({ subSport: 'treadmill', gps: false }) },
    { nombre: 'sin pulso', bytes: fit({ gps: true, fc: false }) },
    { nombre: 'bici', bytes: fit({ sport: 'cycling', subSport: 'road', gps: true }) },
    { nombre: 'sin sesion', bytes: fit({ sesion: false }) },
  ];
  const salida = [];
  for (const c of casos) {
    let r: unknown;
    try {
      r = { ok: await leerFit(c.bytes) };
    } catch (err) {
      r = { error: (err as Error).message };
    }
    salida.push({ nombre: c.nombre, fit: Buffer.from(c.bytes).toString('base64'), ...(r as object) });
  }
  expect(salida.filter((x) => 'ok' in x)).toHaveLength(3);
  escribir('fit.json', salida);
});
