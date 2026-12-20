// Google Sans Flex, la tipografía de Material 3 Expressive (OFL 1.1), variable en peso; la misma
// que maestro. El navegador baja solo el subconjunto que usa (latín).
import '@fontsource-variable/google-sans-flex/wght.css';
import './estilo/temas.css';
import './estilo/base.css';
import { mount } from 'svelte';
import App from './App.svelte';

mount(App, { target: document.getElementById('app')! });

// El service worker solo en el build: en desarrollo cachearía el código que se está editando.
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  navigator.serviceWorker.register('./sw.js').catch(() => {});
}
