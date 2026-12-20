/**
 * Tabla RPE de RTS (Mike Tuchscherer): qué fracción del 1RM se mueve para N repeticiones a un RPE.
 *
 * La tabla publicada (1–12 reps, RPE 6,5–10) es una sola sucesión: bajar medio punto de RPE
 * equivale a sumar media repetición. Por eso se guarda como una lista indexada en medios pasos,
 *   índice = 2·(reps − 1) + 2·(10 − RPE),
 * y cada celda de la tabla sale de ahí (8 @ 8 → índice 18 → 73,9 %).
 *
 * Valores cotejados el 2026-10-08 contra dos implementaciones independientes
 * (kammeph/progress-go-htmx-v2, internal/lookups/rpe.go; Sean-Hastings/Program-Generation,
 * src/utils/rpe_chart.py). Coinciden en todo menos en el tercer decimal de la columna de 12 reps,
 * donde se usa la primera.
 *
 * Más allá del índice 29 (12 reps @ 6,5) la tabla no existe: se extrapola en línea recta con el
 * paso del tramo final (≈ 1,35 % por medio paso, ≈ 2,7 % por repetición) y el resultado se marca
 * como estimado. Las series de 15–20 reps de fondos caen ahí.
 */
const SUCESION = [
  1.0, 0.978, 0.955, 0.939, 0.922, 0.907, 0.892, 0.878, 0.863, 0.85,
  0.837, 0.824, 0.811, 0.799, 0.786, 0.774, 0.762, 0.751, 0.739, 0.723,
  0.707, 0.694, 0.68, 0.667, 0.653, 0.64, 0.626, 0.613, 0.599, 0.586,
];

const PASO_EXTRAPOLADO = 0.0135;
const PISO = 0.2;

function indice(reps: number, rpe: number): number {
  return 2 * (reps - 1) + 2 * (10 - rpe);
}

/** ¿El par (reps, RPE) cae dentro de la tabla publicada? */
export function enTabla(reps: number, rpe: number): boolean {
  const i = indice(reps, rpe);
  return reps >= 1 && rpe <= 10 && i >= 0 && i <= SUCESION.length - 1;
}

/** Fracción del 1RM para `reps` a `rpe`. Interpola índices no enteros (RPE en cuartos). */
export function fraccion(reps: number, rpe: number): number {
  const i = Math.max(0, indice(Math.max(1, reps), Math.min(10, rpe)));
  const ultimo = SUCESION.length - 1;
  if (i > ultimo) return Math.max(PISO, SUCESION[ultimo] - (i - ultimo) * PASO_EXTRAPOLADO);
  const a = Math.floor(i);
  const b = Math.min(ultimo, a + 1);
  return SUCESION[a] + (SUCESION[b] - SUCESION[a]) * (i - a);
}

/** e1RM a partir de una serie. `peso` es la carga total movida (en los corporales, peso + lastre). */
export function e1rm(peso: number, reps: number, rpe: number): number {
  return peso / fraccion(reps, rpe);
}

/** RPE que predice la tabla para mover `peso` por `reps` con un 1RM dado (para los desvíos). */
export function rpeEsperado(peso: number, reps: number, unoRM: number): number {
  const objetivo = peso / unoRM;
  // Búsqueda por medios puntos entre RPE 1 y 10: alcanza para mostrar un desvío.
  let mejor = 10;
  let error = Infinity;
  for (let r = 10; r >= 1; r -= 0.5) {
    const d = Math.abs(fraccion(reps, r) - objetivo);
    if (d < error) {
      error = d;
      mejor = r;
    }
  }
  return mejor;
}
