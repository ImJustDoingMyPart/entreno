/**
 * Parte una línea de prescripción en tramos para colorearla mientras se escribe. No valida (eso lo
 * hace prescripcion.ts): solo mira la forma, así que anda con la línea a medio escribir. Los tramos
 * juntos dan siempre la línea original, carácter por carácter, porque se dibujan debajo del texto.
 */
export type TipoTramo = 'series' | 'reps' | 'intensidad' | 'nota' | 'signo';
export type Tramo = { tipo: TipoTramo; texto: string };

const D = String.raw`\d+(?:[.,]\d+)?`;

// Se prueban en este orden en cada posición.
const REGLAS: [TipoTramo, RegExp][] = [
  ['nota', /#.*/y],
  // Las variantes van como las series, en el color del texto: así "tempo 0-0-2" no se lee como reps.
  ['series', /(?:sin\s+)?(?:cinto|cinturón|cinturon|pines|bloques|pausa|tempo(?:\s*\d+(?:-\d+)*)?|barra\s+alta|barra\s+baja|agarre\s+cerrado)/iy],
  ['intensidad', new RegExp(String.raw`@(?:\s*${D}(?:\s*-\s*${D})?(?:\s*(?:%(?:\s*ref)?|kg))?)?`, 'iy')],
  ['intensidad', new RegExp(String.raw`(?:[+-]\s*)?${D}\s*(?:%(?:\s*ref)?|kg)`, 'iy')],
  ['series', /\d+(?=\s*x)/iy],
  ['reps', /\d+\s*min\s*amrap|amrap|\d+(?:\s*-\s*\d+(?!\d|\s*(?:%|kg)))?(?:\s*s(?:eg)?(?![a-záéíóúñ]))?\+?/iy],
];

export function resaltar(linea: string): Tramo[] {
  const out: Tramo[] = [];
  let i = 0;
  while (i < linea.length) {
    let tramo: Tramo | null = null;
    for (const [tipo, re] of REGLAS) {
      re.lastIndex = i;
      const m = re.exec(linea);
      if (m) {
        tramo = { tipo, texto: m[0] };
        break;
      }
    }
    tramo ??= { tipo: 'signo', texto: linea[i] };
    const ultimo = out.at(-1);
    if (tramo.tipo === 'signo' && ultimo?.tipo === 'signo') ultimo.texto += tramo.texto;
    else out.push(tramo);
    i += tramo.texto.length;
  }
  return out;
}
