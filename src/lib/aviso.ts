/**
 * Recordatorio de la serie pendiente: mientras hay una sesión abierta y la app pasa a segundo plano
 * (pantalla bloqueada, otra app), queda una notificación con la próxima serie sin registrar y, si toca,
 * el calentamiento que va antes. Tocarla abre la app en el play (el manejo del toque está en
 * `public/sw.js`). No registra nada: lo hecho se carga en la app, con reps y RPE reales. Se apaga desde
 * Ajustes y se retira al cerrar la sesión.
 *
 * No es silenciosa porque Android esconde las silenciosas de la pantalla de bloqueo. Para que suene una
 * sola vez por sesión, no se retira al volver a la app: al salir de nuevo se reemplaza la misma (mismo
 * `tag`, `renotify: false`), y un reemplazo no vuelve a sonar. Solo suena de nuevo si se la descartó.
 *
 * La muestra el service worker (`registration.showNotification`), porque en Android `new Notification()`
 * no existe. El registro se busca de antemano: al ocultarse la página Android la congela enseguida, y
 * la llamada tiene que salir en el mismo tick del `visibilitychange`.
 */
import type { Ejercicio, Sesion } from './db';
import { orden } from './sesion';
import { carga, kg, objetivo } from './formato';
import { calentamientoAntes } from './calentamiento';

const TAG = 'entreno-pendiente';
let registro: ServiceWorkerRegistration | null = null;

export function prepararAvisos() {
  if (!('serviceWorker' in navigator) || !('Notification' in window)) return;
  navigator.serviceWorker.ready.then((r) => (registro = r)).catch(() => {});
}

export type EstadoPermiso = NotificationPermission | 'sin soporte';

export function estadoPermiso(): EstadoPermiso {
  return 'Notification' in window && 'serviceWorker' in navigator ? Notification.permission : 'sin soporte';
}

/** Pide el permiso; tiene que llamarse dentro de un toque (los navegadores lo exigen). */
export async function pedirPermisoAvisos(): Promise<EstadoPermiso> {
  if (estadoPermiso() !== 'default') return estadoPermiso();
  try {
    return await Notification.requestPermission();
  } catch {
    return estadoPermiso();
  }
}

type Texto = { titulo: string; cuerpo: string };

type Contexto = {
  ejercicio: (id: string) => Ejercicio | undefined;
  ajustes: { barra: number; discoCalentamiento: number; avisoCalentamiento: boolean };
  /** Series de calentamiento ya tildadas, por slot. */
  calentadas: Record<string, number>;
};

/** Título y cuerpo de la notificación para la primera serie sin registrar, o null si no queda ninguna. */
export function textoPendiente(s: Sesion, c: Contexto): Texto | null {
  const p = orden(s).find((p) => {
    const x = s.items[p.item].series[p.serie];
    return !x.hecho && !x.saltada;
  });
  if (!p) return null;
  const it = s.items[p.item];
  const x = it.series[p.serie];
  const ej = c.ejercicio(it.ejercicioId);
  const suya = (x.ejercicioId && c.ejercicio(x.ejercicioId)) || ej;
  const nombre = suya?.nombre ?? '¿ejercicio borrado?';
  const corporal = ej?.corporal ?? false;
  const trabajo = objetivo(x.objetivo, corporal);

  if (ej && c.ajustes.avisoCalentamiento) {
    const cal = calentamientoAntes(ej, it, x, c.ajustes, suya ?? ej);
    const hechas = c.calentadas[it.slotId] ?? 0;
    const faltan = cal.slice(hechas);
    if (faltan.length) {
      const serieCal = (k: (typeof cal)[number]) => `${k.porLado ? kg(k.peso) + ' kg' : 'barra'} × ${k.reps}${k.cinto ? ' (cinturón)' : ''}`;
      return {
        titulo: `Calentamiento: ${nombre}, ${hechas + 1} de ${cal.length}`,
        cuerpo: `${faltan.map(serieCal).join(' · ')}\nDespués: ${trabajo}`,
      };
    }
  }

  const comunes = it.series.filter((y) => !y.tipo);
  const cual = x.tipo ? (x.tipo === 'myo' ? 'myo-rep' : 'drop') : `serie ${comunes.indexOf(x) + 1} de ${comunes.length}`;
  return { titulo: `Pendiente: ${nombre}, ${cual}`, cuerpo: `${trabajo} · tocá para registrarla` };
}

function mostrar(t: Texto, tag = TAG): Promise<void> {
  if (!registro || estadoPermiso() !== 'granted') return Promise.resolve();
  // `renotify` todavía no está en los tipos del DOM de TypeScript.
  const opciones = { body: t.cuerpo, tag, renotify: false, icon: './icono-192.png', badge: './icono-192.png' } as NotificationOptions;
  return registro.showNotification(t.titulo, opciones);
}

export function avisar(t: Texto) {
  void mostrar(t).catch(() => {});
}

export function retirar() {
  void registro
    ?.getNotifications({ tag: TAG })
    .then((ns) => ns.forEach((n) => n.close()))
    .catch(() => {});
}

/** Para Ajustes: muestra una notificación de prueba ya mismo y devuelve el error, si lo hubo. */
export async function probarAviso(): Promise<string | null> {
  const permiso = await pedirPermisoAvisos();
  if (permiso !== 'granted') return `permiso: ${permiso}`;
  registro ??= await navigator.serviceWorker.ready;
  try {
    await mostrar({ titulo: 'Entreno: prueba', cuerpo: `${carga(100, false)} × 5 · así se ve el recordatorio` }, 'entreno-prueba');
    return null;
  } catch (e) {
    return (e as Error).message;
  }
}
