import { db, type Ejercicio, type Sesion } from './db';
import { fecha, hecha } from './formato';

/** Respaldo completo en JSON: es lo que se vuelve a importar. */
export async function exportarJSON(): Promise<string> {
  const [ejercicios, programas, sesiones, estres, carreras, ajustes, chequeos] = await Promise.all([
    db.ejercicios.toArray(),
    db.programas.toArray(),
    db.sesiones.toArray(),
    db.estres.toArray(),
    db.carreras.toArray(),
    db.ajustes.toArray(),
    db.chequeos.toArray(),
  ]);
  return JSON.stringify({ formato: 'entreno', version: 1, exportado: new Date().toISOString(), ejercicios, programas, sesiones, estres, carreras, ajustes, chequeos }, null, 1);
}

/** Reemplaza todo con el contenido de un respaldo. */
export async function importarJSON(texto: string) {
  const d = JSON.parse(texto);
  if (d?.formato !== 'entreno') throw new Error('no es un respaldo de esta app');
  await db.transaction('rw', [db.ejercicios, db.programas, db.sesiones, db.estres, db.carreras, db.ajustes, db.chequeos], async () => {
    for (const t of [db.ejercicios, db.programas, db.sesiones, db.estres, db.carreras, db.ajustes, db.chequeos]) await t.clear();
    await db.ejercicios.bulkAdd(d.ejercicios ?? []);
    await db.programas.bulkAdd(d.programas ?? []);
    await db.sesiones.bulkAdd(d.sesiones ?? []);
    await db.estres.bulkAdd(d.estres ?? []);
    await db.carreras.bulkAdd(d.carreras ?? []);
    await db.ajustes.bulkAdd(d.ajustes ?? []);
    await db.chequeos.bulkAdd(d.chequeos ?? []);
  });
}

/**
 * El registro en texto plano, legible desde Obsidian (especificación, sección 10). Una sesión por
 * bloque, la prescripción entre corchetes y debajo lo hecho. Por ahora es solo de salida.
 */
export function exportarTexto(sesiones: Sesion[], ejercicios: Map<string, Ejercicio>): string {
  const iso = (t: number) => new Date(t).toISOString().slice(0, 10);
  return sesiones
    .filter((s) => s.fin != null)
    .sort((a, b) => a.inicio - b.inicio)
    .map((s) => {
      const lineas = [`${iso(s.inicio)} ${s.nombre}${s.pesoCorporal ? ` · PC ${s.pesoCorporal}` : ''}  ; ${fecha(s.inicio)}`];
      for (const it of s.items) {
        const ej = ejercicios.get(it.ejercicioId);
        lineas.push(`  ${ej?.nombre ?? '?'} [${it.prescripcion}]`);
        for (const x of it.series) {
          const aparte = [x.tipo, x.ejercicioId ? (ejercicios.get(x.ejercicioId)?.nombre ?? '?') : null].filter(Boolean).join(' · ');
          lineas.push(`    ${x.hecho ? hecha(x.hecho, !!ej?.corporal, !!x.objetivo.segundos) : x.saltada ? '(saltada)' : '(sin registrar)'}${aparte ? '  ; ' + aparte : ''}`);
        }
      }
      if (s.nota) lineas.push(`  ; ${s.nota}`);
      return lineas.join('\n');
    })
    .join('\n\n');
}

export function descargar(nombre: string, contenido: string, tipo: string) {
  const url = URL.createObjectURL(new Blob([contenido], { type: tipo }));
  const a = Object.assign(document.createElement('a'), { href: url, download: nombre });
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
