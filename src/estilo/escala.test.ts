import { describe, expect, it } from 'vitest';

// La escala cerrada de base.css: fuera de su :root no van números sueltos de espacio, radio, tipo u
// opacidad, ni colores a mano, ni tokens que no existen. temas.css es donde viven los colores.
const hojas = import.meta.glob<string>(['/src/**/*.svelte', '/src/estilo/base.css', '/src/estilo/temas.css'], {
  query: '?raw',
  import: 'default',
  eager: true,
});

const PROPS = /^(gap|row-gap|column-gap|padding(-[a-z-]+)?|margin(-[a-z-]+)?|border(-[a-z]+)*-radius|font|font-size|opacity)$/;

function css(archivo: string, codigo: string): string {
  const bruto = archivo.endsWith('.css') ? codigo : [...codigo.matchAll(/<style>([\s\S]*?)<\/style>/g)].map((m) => m[1]).join('\n');
  return bruto.replace(/\/\*[\s\S]*?\*\//g, '');
}

export function faltas(archivo: string, codigo: string, tokens: Set<string>): string[] {
  const out: string[] = [];
  let hoja = css(archivo, codigo);
  if (archivo.endsWith('base.css')) hoja = hoja.replace(/:root\s*\{[^}]*\}/, '').replace(/@font-face\s*\{[^}]*\}/g, '');
  for (const m of hoja.matchAll(/(?<=[;{]\s*)([a-z-]+)\s*:\s*([^;{}]+)(?=[;}])/g)) {
    const [, prop, valor] = m;
    if (/#[0-9a-f]{3,8}\b|\b(rgba?|hsla?)\(/i.test(valor)) out.push(`${archivo}: color a mano en ${prop}: ${valor}`);
    // Un clamp() calcula la letra según el ancho: se permite.
    if (!PROPS.test(prop) || valor.includes('clamp(') || (prop === 'opacity' && valor.trim() === '1')) continue;
    const suelto = valor.replace(/var\([^()]*\)/g, '').match(/(?<![\w-])(?!0(?![.\d]))\d*\.?\d+(px|rem|em|pt)?\b/);
    // Dentro de calc() los multiplicadores sin unidad no son medidas.
    if (suelto && (suelto[1] || !valor.includes('calc('))) out.push(`${archivo}: número suelto en ${prop}: ${valor}`);
  }
  for (const m of hoja.matchAll(/var\((--[\w-]+)\s*\)/g)) if (!tokens.has(m[1])) out.push(`${archivo}: no existe ${m[1]}`);
  return out;
}

const tokens = new Set(Object.values(hojas).flatMap((c) => [...c.matchAll(/(--[\w-]+)\s*:/g)].map((m) => m[1])));

describe('escala de estilos', () => {
  it('detecta lo que tiene que detectar', () => {
    const mala = '<style>.a { padding: 7px; color: #fff; border-radius: var(--r-inventado); }</style>';
    expect(faltas('x.svelte', mala, tokens)).toHaveLength(3);
  });

  it('ninguna hoja se sale de la escala', () => {
    expect(Object.keys(hojas).length).toBeGreaterThan(8);
    expect(tokens.has('--sp-4') && tokens.has('--primary')).toBe(true);
    expect(Object.entries(hojas).filter(([f]) => !f.endsWith('temas.css')).flatMap(([f, c]) => faltas(f, c, tokens))).toEqual([]);
  });
});
