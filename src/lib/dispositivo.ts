/** Lo que la sesión le pide al teléfono: pantalla encendida, sonido y vibración. */

let ctx: AudioContext | null = null;

/** Tres pitidos cortos. El AudioContext se crea en el primer toque (los navegadores lo exigen). */
export function pitar() {
  try {
    ctx ??= new AudioContext();
    const t0 = ctx.currentTime;
    for (let i = 0; i < 3; i++) {
      const osc = ctx.createOscillator();
      const gan = ctx.createGain();
      osc.frequency.value = i === 2 ? 1320 : 880;
      gan.gain.setValueAtTime(0.0001, t0 + i * 0.22);
      gan.gain.exponentialRampToValueAtTime(0.3, t0 + i * 0.22 + 0.02);
      gan.gain.exponentialRampToValueAtTime(0.0001, t0 + i * 0.22 + 0.16);
      osc.connect(gan).connect(ctx.destination);
      osc.start(t0 + i * 0.22);
      osc.stop(t0 + i * 0.22 + 0.18);
    }
  } catch {
    /* sin audio: no pasa nada */
  }
}

/** Despierta el AudioContext dentro de un gesto del usuario, para que el pitido posterior suene. */
export function prepararAudio() {
  try {
    ctx ??= new AudioContext();
    if (ctx.state === 'suspended') void ctx.resume();
  } catch {
    /* idem */
  }
}

/** En iOS no existe: la llamada simplemente no hace nada. */
export function vibrar() {
  navigator.vibrate?.([200, 100, 200]);
}

/** Pantalla encendida mientras dure la sesión; se vuelve a pedir al volver a la pestaña. */
export function mantenerPantalla(): () => void {
  let lock: WakeLockSentinel | null = null;
  const pedir = async () => {
    try {
      if (document.visibilityState === 'visible') lock = await navigator.wakeLock?.request('screen');
    } catch {
      /* sin permiso o sin soporte */
    }
  };
  void pedir();
  document.addEventListener('visibilitychange', pedir);
  return () => {
    document.removeEventListener('visibilitychange', pedir);
    void lock?.release().catch(() => {});
  };
}
