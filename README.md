# Entreno

Progressive web app for strength programming and logging, built around RPE. It suggests the load for the next set from your history, keeps everything on the device (IndexedDB, no server, no account) and works offline.

App de programación y registro de fuerza por RPE. Sugiere la carga de la próxima serie a partir de tu historial, guarda todo en el dispositivo (IndexedDB, sin servidor ni cuenta) y funciona sin conexión.

## Qué hace

- **Programa** con prescripciones por rango de repeticiones y RPE máximo: series rectas, AMRAP, clusters, drop sets y myo-reps, con variantes de cada ejercicio (cada combinación tiene su propio e1RM e historial).
- **Sugerencia de carga** por slot: sube, repite o baja según el registro anterior, con la tabla RPE de RTS (Mike Tuchscherer) y la regla de progresión de *Train Smarter, Not Longer*.
- **Play de sesión**: serie actual, descanso y calentamiento sugerido antes de la primera serie de trabajo.
- **Progreso**: e1RM por ejercicio, curva y tabla.
- **Carreras**: plan de carrera e importación desde el reloj en formato FIT (probado con un export real de un Amazfit).
- **Respaldo** completo en JSON y exportación a texto plano; la exportación "para IA" arma un registro en Markdown listo para pegar en un chat.
- **PWA instalable** con service worker propio, sin Workbox.

## Stack

Svelte 5 (runes) · TypeScript · Vite · Dexie (IndexedDB) · Vitest · `@garmin/fitsdk`.

La lógica de negocio (cálculos, progresión, prescripción, migraciones) vive en `src/lib` como funciones puras con sus tests al lado. Las migraciones del esquema de IndexedDB también están probadas.

## Correr

```sh
npm ci
npm run dev      # servidor de desarrollo
npm test         # 158 tests
npm run check    # svelte-check
npm run build    # build de producción en dist/
```

## App nativa (en desarrollo)

`android/` contiene un port a Kotlin con Compose Multiplatform y Room, pensado para lo que el navegador no permite: avisos exactos al terminar el descanso con el teléfono bloqueado. El módulo `:nucleo` replica las reglas de `src/lib` y se controla contra vectores dorados que genera `scripts/vectores.test.ts`: si una regla cambia en la PWA, el vector cambia y los tests de Kotlin fallan hasta que el port la siga.

```sh
cd android && ./gradlew :nucleo:jvmTest :datos:jvmTest
```

Está en construcción: todavía no se probó en un dispositivo real.

## Licencia

MIT
