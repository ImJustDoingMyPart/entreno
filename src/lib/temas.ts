/** Modos de color; los roles viven en src/estilo/temas.css. 'sistema' sigue a prefers-color-scheme. */
export const TEMAS = [
  { id: 'sistema', nombre: 'Sistema', icono: 'brightness_auto' },
  { id: 'claro', nombre: 'Claro', icono: 'light_mode' },
  { id: 'oscuro', nombre: 'Oscuro', icono: 'dark_mode' },
] as const;

export type Tema = (typeof TEMAS)[number]['id'];

/** Los temas viejos (Gruvbox, Catppuccin) ya no existen: caen en 'sistema'. */
export function temaVigente(id: string): Tema {
  return TEMAS.find((t) => t.id === id)?.id ?? 'sistema';
}

const oscuro = typeof matchMedia === 'function' ? matchMedia('(prefers-color-scheme: dark)') : null;

function pintarBarra() {
  // La barra del navegador y la de estado de Android toman el color de la superficie.
  const fondo = getComputedStyle(document.documentElement).getPropertyValue('--surface').trim();
  if (fondo) document.querySelector('meta[name="theme-color"]')?.setAttribute('content', fondo);
}
oscuro?.addEventListener('change', pintarBarra);

export function aplicarTema(id: string) {
  const t = temaVigente(id);
  if (t === 'sistema') delete document.documentElement.dataset.tema;
  else document.documentElement.dataset.tema = t;
  pintarBarra();
}
