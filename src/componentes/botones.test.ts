import { describe, expect, it } from 'vitest';
import { parse } from 'svelte/compiler';

// Botón de sello: todo .btn lleva su ícono primero. Sin él queda distinto de los demás.
const fuentes = import.meta.glob<string>('/src/**/*.svelte', { query: '?raw', import: 'default', eager: true });

type Nodo = { type: string; name?: string; data?: string; start: number; attributes?: any[]; fragment?: { nodes: Nodo[] } };

function recorrer(n: any, ver: (n: Nodo) => void) {
  if (Array.isArray(n)) return n.forEach((x) => recorrer(x, ver));
  if (!n || typeof n !== 'object') return;
  if (typeof n.type === 'string') ver(n);
  for (const [k, v] of Object.entries(n)) if (k !== 'parent') recorrer(v, ver);
}

describe('botones', () => {
  it('todo .btn empieza con su ícono', () => {
    const sin: string[] = [];
    let vistos = 0;
    for (const [archivo, codigo] of Object.entries(fuentes)) {
      recorrer(parse(codigo, { modern: true }).fragment, (n) => {
        if (n.type !== 'RegularElement') return;
        const clase = n.attributes?.find((a) => a.type === 'Attribute' && a.name === 'class')?.value;
        const texto = Array.isArray(clase) ? clase.map((c: any) => c.data ?? '').join(' ') : '';
        if (!/(^|\s)btn(\s|$)/.test(texto)) return;
        vistos++;
        const primero = n.fragment!.nodes.find((h) => !(h.type === 'Text' && !h.data!.trim()));
        if (primero?.type !== 'RegularElement' || primero.name !== 'i') {
          sin.push(`${archivo}:${codigo.slice(0, n.start).split('\n').length}`);
        }
      });
    }
    expect(vistos).toBeGreaterThan(30);
    expect(sin).toEqual([]);
  });
});
