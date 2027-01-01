# ![Entreno](docs/banner.svg)

[English](README.md) · **Español**

Programación y registro de entrenamiento de fuerza, sin conexión y sin cuenta. App de Android y PWA.

Sirve para armar desde una rutina de tres series de diez hasta un bloque con semanas, porcentajes y back-offs. En Android se programa con botones, y la pantalla muestra las opciones del nivel elegido:

| Nivel | Qué se puede poner en un ejercicio |
|---|---|
| **Inicial** | Series, repeticiones y esfuerzo (RPE) |
| **Intermedio** | Suma rangos, kilos fijos, variantes, superseries y ejercicios salteables |
| **Avanzado** | Suma porcentajes, AMRAP y series al fallo o por tiempo, técnicas como el dropset y la escritura como texto |

El nivel Personalizado permite prender y apagar opciones sueltas. Si una rutina usa algo que está apagado, ese ejercicio lo muestra igual.

La escritura como texto se parece a una celda de planilla:

```
3x10@7                 tres series de diez a RPE 7
1x3@8, 3x5 -10%        un triple a RPE 8 y tres series de cinco con 10 % menos
2x8@8, 2x8@70%         dos series a RPE 8 y dos al 70 % del e1RM del día (el máximo estimado)
3x12-20@8 # lento      un rango de repeticiones, un RPE máximo y una nota
```

## Por qué existe

Programaba mis entrenamientos en un Excel con una pestaña por día. Llenarlo se volvió incómodo y no encontré una app que cubriera lo que hacía la planilla: rangos de repeticiones, back-offs relativos al top set, porcentajes del e1RM y variantes de los básicos. Las que conocía, además, trataban todos los ejercicios igual, como si una sentadilla pesada y una extensión en camilla merecieran el mismo detalle.

Entreno parte de cuatro decisiones:

- **La app no impone un método.** El peso puede calcularlo la app, ir fijo en kilos o salir de un porcentaje. La progresión puede ser de una sesión a la otra o por semanas.
- **La próxima sesión es la que toca.** El programa es una rotación. Si faltás un día, el orden no cambia. En Android se puede pasar a días fijos de la semana.
- **Cada variante tiene su historial.** Una sentadilla con pausa y una con cinto son de la misma familia, pero cada una lleva su propio e1RM (el máximo estimado para una repetición).
- **Los datos quedan en el dispositivo.** No hay servidor, y el APK no pide permiso de internet.

No te va a servir si buscás una rutina ya hecha, videos de cada ejercicio o una red social. No hace falta saber programar: la app arma un pedido para que una IA te haga la rutina, y después la pegás.

## Qué hace

- **Semanas** (Android). La rutina puede repetir la misma semana o tener un ciclo de varias. En cada ejercicio se elige qué sube (series, repeticiones, RPE o peso) y si la última descarga, o se escribe cada semana a mano.
- **Rutinas** (Android). Se pueden tener varias, duplicarlas e importar una desde un archivo sin tocar el historial.
- **Armar con una IA** (Android). Copiás un pedido con la notación, tus ejercicios y, si querés, lo que entrenaste en las últimas ocho semanas. Lo pegás en el chat que uses y la respuesta se importa pegándola. Ofrece las opciones de tu nivel, y si algo no se entiende copiás la corrección para devolvérsela. La app sigue sin usar internet.
- **Catálogo de ejercicios.** En Android, 30 de fuerza con barra o con el cuerpo, 37 posturas de yoga y 18 estiramientos, con buscador por nombre o músculo. Podés sumar los tuyos, por ejemplo drills de jiu-jitsu.
- **Sugerencia de carga.** Si el ejercicio no tiene un peso escrito, sube, repite o baja según lo que anotaste la vez anterior en ese mismo lugar del programa. Usa la tabla de RPE de RTS (Mike Tuchscherer) y la regla de progresión de *Train Smarter, Not Longer*.
- **Volumen por fatiga** (Android). Después de la serie principal el peso baja un porcentaje y se agregan series de a una hasta que la fuerza estimada cae ese porcentaje (*load drop* de RTS).
- **Sesión.** Serie actual, descanso y calentamiento sugerido antes de la primera serie de trabajo.
- **Series especiales.** AMRAP, clusters, drop sets, myo-reps, superseries y posiciones sostenidas por tiempo.
- **Progreso.** e1RM por ejercicio, en curva y en tabla.
- **Carrera.** Importa archivos FIT del reloj (probado con un export real de un Amazfit). El plan de carrera que trae es el mío. En Android también podés armar tus propias salidas, paso por paso.
- **Respaldo.** Todo en un JSON que leen tanto la app de Android como la PWA. La PWA además exporta el registro en Markdown para pegar en un chat de IA.

## Android o PWA

| | Android | PWA |
|---|---|---|
| Aviso del descanso con el teléfono bloqueado | Exacto, con la serie que sigue en la notificación | Depende del navegador |
| Programar con botones y por niveles | Sí | No, solo texto |
| Armar una rutina con una IA | Sí | No |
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
