import { liveQuery } from 'dexie';
import { db, type Carrera, type Chequeo, type DiaEstres, type Ejercicio, type Programa, type Salto, type SaltoCarrera, type Sesion } from './db';
import { sembrarSiVacia } from './semilla';
import { migrar } from './migraciones';
import { AJUSTES_INICIALES, leerAjustes, type Ajustes } from './sesion';
import { aplicarTema } from './temas';

export type Vista = 'hoy' | 'play' | 'programa' | 'progreso' | 'carreras' | 'ajustes';

/** El estado de la app: un espejo de IndexedDB que se actualiza solo (liveQuery). */
export const app = $state({
  listo: false,
  vista: 'hoy' as Vista,
  ejercicios: [] as Ejercicio[],
  programas: [] as Programa[],
  sesiones: [] as Sesion[],
  estres: [] as DiaEstres[],
  carreras: [] as Carrera[],
  chequeos: [] as Chequeo[],
  saltos: [] as Salto[],
  saltosCarrera: [] as SaltoCarrera[],
  ajustes: AJUSTES_INICIALES as Ajustes,
});

/** Series de calentamiento tildadas en el play, por slot. Efímero: no es un hecho del entrenamiento. */
export const calentadas = $state<Record<string, number>>({});

export const porId = {
  get ejercicios() {
    return new Map(app.ejercicios.map((e) => [e.id, e]));
  },
};

export function programaActivo(): Programa | null {
  return app.programas.find((p) => p.activo) ?? app.programas[0] ?? null;
}

export function sesionEnCurso(): Sesion | null {
  return app.sesiones.find((s) => s.fin == null) ?? null;
}

/** Suscribe una consulta en vivo y resuelve cuando llega el primer resultado. */
function vigilar<T>(consulta: () => Promise<T>, asignar: (x: T) => void): Promise<void> {
  return new Promise((listo) => {
    liveQuery(consulta).subscribe({
      next: (x) => {
        asignar(x);
        listo();
      },
      error: (e) => {
        console.error(e);
        listo();
      },
    });
  });
}

export async function iniciar() {
  // Una instalación nueva nace con los datos al día: las migraciones se marcan hechas sin correr.
  const nueva = (await db.programas.count()) === 0;
  await sembrarSiVacia();
  await migrar(nueva);
  // Si quedó una sesión abierta (se cerró la pestaña a mitad), se vuelve directo al play.
  const abierta = await db.sesiones.filter((s) => s.fin == null).first();
  if (abierta) app.vista = 'play';
  // Pedirle al navegador que no borre los datos por falta de uso (Safari lo hace).
  navigator.storage?.persist?.().catch(() => {});

  await Promise.all([
    vigilar(() => db.ejercicios.orderBy('nombre').toArray(), (x) => (app.ejercicios = x)),
    vigilar(() => db.programas.toArray(), (x) => (app.programas = x)),
    vigilar(() => db.sesiones.orderBy('inicio').reverse().toArray(), (x) => (app.sesiones = x)),
    vigilar(() => db.estres.orderBy('fecha').reverse().toArray(), (x) => (app.estres = x)),
    vigilar(() => db.carreras.orderBy('fecha').reverse().toArray(), (x) => (app.carreras = x)),
    vigilar(() => db.chequeos.orderBy('fecha').reverse().toArray(), (x) => (app.chequeos = x)),
    vigilar(async () => ((await db.ajustes.get('saltos'))?.valor as Salto[]) ?? [], (x) => (app.saltos = x)),
    vigilar(async () => ((await db.ajustes.get('saltosCarrera'))?.valor as SaltoCarrera[]) ?? [], (x) => (app.saltosCarrera = x)),
    vigilar(leerAjustes, (x) => {
      app.ajustes = x;
      aplicarTema(x.tema);
    }),
  ]);

  app.listo = true;
}

/** Copia plana de algo que puede ser un proxy de $state, para guardarlo en IndexedDB. */
export function plano<T>(x: T): T {
  return $state.snapshot(x) as T;
}
