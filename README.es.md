# Entreno

[English](README.md) · **Español**

Programación y registro de fuerza por RPE, sin conexión y sin cuenta. App de Android y PWA.

El programa se escribe como en una planilla y la app lo interpreta:

```
1x3@8, 3x5 -10%        un triple a RPE 8 y tres series de cinco con 10 % menos
2x8@8, 2x8@70%         dos series a RPE 8 y dos al 70 % del e1RM del día
3x12-20@8 # lento      un rango de repeticiones, un RPE máximo y una nota
```

## Por qué existe

Programaba mis entrenamientos en un Excel con una pestaña por día. Llenarlo se volvió incómodo y no encontré una app que cubriera lo que hacía la planilla: rangos de repeticiones, back-offs relativos al top set, porcentajes del e1RM y variantes de los básicos. Las que conocía, además, trataban todos los ejercicios igual, como si una sentadilla pesada y una extensión en camilla merecieran el mismo detalle.

Entreno parte de tres decisiones:

- **La próxima sesión es la que toca.** El programa es una rotación. Si faltás un día, el orden no cambia. En Android se puede pasar a días fijos de la semana.
- **Cada variante tiene su historial.** Una sentadilla con pausa y una con cinto son de la misma familia, pero cada una lleva su propio e1RM (el máximo estimado para una repetición).
- **Los datos quedan en el dispositivo.** No hay servidor, y el APK no pide permiso de internet.

No te va a servir si buscás una rutina ya hecha, videos de cada ejercicio o una red social. Hace falta saber programar un entrenamiento, o que alguien te lo programe.

## Qué hace

- **Catálogo de ejercicios.** En Android, 30 de fuerza con barra o con el cuerpo, 37 posturas de yoga y 18 estiramientos, con buscador por nombre o músculo. Podés sumar los tuyos, por ejemplo drills de jiu-jitsu.
- **Sugerencia de carga.** Sube, repite o baja según lo que anotaste la vez anterior en ese mismo lugar del programa. Usa la tabla de RPE de RTS (Mike Tuchscherer) y la regla de progresión de *Train Smarter, Not Longer*.
- **Volumen por fatiga** (Android). Después de la serie principal el peso baja un porcentaje y se agregan series de a una hasta que la fuerza estimada cae ese porcentaje (*load drop* de RTS).
- **Sesión.** Serie actual, descanso y calentamiento sugerido antes de la primera serie de trabajo.
- **Series especiales.** AMRAP, clusters, drop sets, myo-reps, superseries y posiciones sostenidas por tiempo.
- **Progreso.** e1RM por ejercicio, en curva y en tabla.
- **Carrera.** Importa archivos FIT del reloj (probado con un export real de un Amazfit). El plan de carrera que trae es el mío. En Android también podés armar tus propias salidas, paso por paso.
- **Respaldo.** Todo en un JSON que leen tanto la app de Android como la PWA. También exporta un registro en Markdown para pegar en un chat de IA.

## Android o PWA

| | Android | PWA |
|---|---|---|
| Aviso del descanso con el teléfono bloqueado | Exacto, con la serie que sigue en la notificación | Depende del navegador |
| Programas con semanas y descargas | Sí | No |
| Catálogo de ejercicios, días fijos | Sí | No |
| Guía de voz para cardio | Sí | No |
| Respaldo automático en una carpeta | Sí | No, se exporta a mano |
| Arranca con | Un programa vacío | Mi rutina, como ejemplo |

La app de Android es la que uso y la que recibe las funciones nuevas. La interfaz está solo en español en las dos.

## Instalación

**Android.** Hace falta Android 12 o posterior y un teléfono arm64. Bajá el APK de la [última versión](https://github.com/ImJustDoingMyPart/entreno/releases/latest) o agregá este repo a [Obtainium](https://github.com/ImranR98/Obtainium) para recibir las actualizaciones.

**PWA.** No hay una instancia pública. Se compila y se publica `dist/` en cualquier servidor estático con HTTPS:

```sh
npm ci
npm run build
```

## Desarrollo

```sh
npm run dev      # servidor de desarrollo
npm test         # lógica y migraciones
npm run check    # tipos
cd android && ./gradlew :nucleo:jvmTest :datos:jvmTest
```

La PWA usa Svelte 5, TypeScript y Dexie. La app de Android usa Kotlin, Compose Multiplatform y Room.

Los cálculos están en `src/lib` como funciones puras, y `android/nucleo` los repite en Kotlin. Para que no se separen, `scripts/vectores.test.ts` genera casos con los resultados de la PWA y los tests de Kotlin se comparan contra ellos. El código y los comentarios están en español.

## Licencia

[MIT](LICENSE)
