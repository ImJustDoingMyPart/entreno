import { defineConfig } from 'vite';
import { svelte } from '@sveltejs/vite-plugin-svelte';

export default defineConfig({
  plugins: [svelte()],
  // Rutas relativas: la app se puede servir desde cualquier subcarpeta (o abrir el build tal cual).
  base: './',
  // El compresor de CSS (lightningcss) corta el build con `select::picker(select)::-webkit-scrollbar`,
  // la única forma de estilar la barra de la lista de un desplegable. La hoja es chica: va sin comprimir.
  build: { cssMinify: false },
  // Fecha del build, visible en Ajustes: es la forma de saber qué versión corre en el celular.
  define: { __VERSION__: JSON.stringify(new Date().toLocaleString('sv-SE', { timeZone: 'America/Argentina/Buenos_Aires' }).slice(0, 16)) },
  // css: sin esto Vitest entrega vacíos los .css y escala.test.ts no ve base.css ni temas.css.
  test: { environment: 'node', css: true },
});
