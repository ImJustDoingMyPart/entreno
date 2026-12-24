import type { Carrera, Chequeo, DiaEstres, Ejercicio, ItemSesion, Programa, SerieRegistro, Sesion } from './db';
import { e1rmDeSerie, fechaLocal, totalHecho } from './calculos';
import { enTabla, rpeEsperado } from './rpe';
import { fmt, interpretar, rol, type Carga, type Grupo } from './prescripcion';
import { kg, reloj, ritmo } from './formato';

/**
 * Registro en Markdown para pegarle a una IA. A diferencia de `exportarTexto` (compacto, para
 * Obsidian), acá nada se deja a la interpretación: una línea por serie que se entiende sola, cada
 * número con su unidad pegada, lo pedido y lo hecho siempre juntos, y la prescripción traducida a
 * palabras porque el lector no conoce la gramática. Los calculados van marcados como tales.
 */

export type DatosIA = {
  sesiones: Sesion[];
  ejercicios: Map<string, Ejercicio>;
  carreras: Carrera[];
  estres: DiaEstres[];
  chequeos: Chequeo[];
  programa: Programa | null;
  pesoCorporal: number;
  /** 'aaaa-mm-dd' inclusive; null = todo el historial. */
  desde: string | null;
  hoy: Date;
};

const NIVEL = { basico: 'básico', secundario: 'secundario', accesorio: 'accesorio' } as const;
const TIPO_CARRERA = { larga: 'larga', especifica: 'específica de 2.400 m', facil: 'fácil', umbral: 'umbral', test: 'test de 2.400 m', calidad: 'calidad', libre: 'libre' } as const;
const DIAS = ['domingo', 'lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado'];

const diaDe = (iso: string) => DIAS[new Date(iso + 'T00:00:00').getDay()];
const plural = (n: number, uno: string, varios: string) => `${fmt(n)} ${n === 1 ? uno : varios}`;
const textoRango = (r: { min: number; max: number }) => (r.min === r.max ? fmt(r.min) : `${fmt(r.min)} a ${fmt(r.max)}`);

const CONVENCIONES = `## Convenciones
- Pesos en kg. Las fechas van en formato año-mes-día.
- RPE (esfuerzo percibido, escala 1–10): 10 = máximo esfuerzo manteniendo la técnica, no fallo absoluto. 9 = quedaba 1 repetición, 8 = quedaban 2, etc.
- Cada ejercicio tiene un nivel. Básico: levantamiento principal con barra, se registra peso, reps y RPE de cada serie. Secundario: variante o ejercicio con barra menos pesado, el RPE es opcional. Accesorio: a veces solo se registran las reps.
- "Top" es la serie principal del ejercicio en esa sesión; las "back-off" son las series que vienen después, más livianas, con la carga calculada a partir del top.
- "Pedido" es lo que prescribía el programa para esa serie y "hecho" lo que efectivamente se levantó. La diferencia entre ambos es información, no un error de registro.
- Ejercicios con peso corporal (dominadas, fondos): el peso registrado es el lastre agregado (negativo si es asistido). El e1RM de esos ejercicios se calcula sobre peso corporal + lastre.
- e1RM = 1RM estimado. Lo calcula la app con la tabla RPE de RTS (Tuchscherer) a partir de peso, reps y RPE; no es un dato medido. Más allá de 12 reps la tabla se extrapola y el valor se marca como estimado.
- Las series de calentamiento no se registran.
- "No registrada" = la serie estaba prescrita pero no se cargó (puede haberse hecho o no). "Saltada" = se decidió no hacerla.`;

/** El sentido de una carga prescrita, en palabras. */
function cargaEnPalabras(c: Carga, corporal: boolean): string {
  if (c.tipo === 'kg') return corporal ? `con ${fmt(c.valor)} kg de lastre` : `con ${fmt(c.valor)} kg`;
  if (c.tipo === 'rel')
    return `con un peso ${fmt(Math.abs(c.valor))} % ${c.valor < 0 ? 'menor' : 'mayor'} que el del top de ese día`;
  return c.base === 'ref'
    ? `al ${fmt(c.valor)} % del e1RM de referencia del ejercicio`
    : `al ${fmt(c.valor)} % del e1RM calculado con el top de ese día`;
}

function grupoEnPalabras(g: Grupo, papel: string, corporal: boolean): string {
  const reps = g.tiempo ? `tantas reps como se pueda en ${g.tiempo / 60} min, con las pausas que hagan falta (AMRAP; el total va como una sola serie)` : g.reps ? `${textoRango(g.reps)}${g.alMenos ? ' o más' : ''} ${g.segundos ? 'segundos sosteniendo la posición' : 'reps'}` : 'tantas reps como se pueda (AMRAP)';
  const partes = [`${papel ? papel + ': ' : ''}${plural(g.series, 'serie', 'series')} de ${reps}`];
  if (g.rpe) partes.push(`a RPE ${textoRango(g.rpe)}`);
  if (g.carga) partes.push(cargaEnPalabras(g.carga, corporal));
  if (g.extra?.tipo === 'myo') partes.push(`seguida de ${g.extra.series} miniseries de ${g.extra.reps} reps con el mismo peso (myo-reps)`);
  if (g.extra?.tipo === 'drop') partes.push(`seguida de ${g.extra.veces} bajadas de ${fmt(g.extra.pct)} % del peso cada una, al fallo técnico (dropset)`);
  if (g.extra?.tipo === 'cluster') partes.push(`con pausas de ${g.extra.pausa} s dentro de la serie (cluster)`);
  return partes.join(' ');
}

function prescripcionEnPalabras(texto: string, corporal: boolean): string {
  const r = interpretar(texto);
  if (!r.ok) return `\`${texto}\``;
  const p = r.valor;
  const grupos = p.grupos.map((g, i) => {
    const papel = rol(p, i);
    return grupoEnPalabras(g, papel === 'series' ? '' : papel, corporal);
  });
  return `\`${texto}\` (${grupos.join('; ')}${p.nota ? `; nota: ${p.nota}` : ''})`;
}

function pesoEnPalabras(peso: number | null, corporal: boolean, pc: number): string | null {
  if (peso == null) return corporal ? `sin lastre (peso corporal ${kg(pc)} kg)` : null;
  if (!corporal) return `${kg(peso)} kg`;
  if (peso === 0) return `sin lastre (peso corporal ${kg(pc)} kg)`;
  return `lastre ${peso > 0 ? '+' : '−'}${kg(Math.abs(peso))} kg (total ${kg(pc + peso)} kg con el peso corporal)`;
}

function pedido(o: SerieRegistro['objetivo'], corporal: boolean, pc: number): string {
  const partes: string[] = [];
  partes.push(o.tiempo ? `AMRAP de ${o.tiempo / 60} min` : o.reps ? `${textoRango(o.reps)}${o.alMenos ? ' o más' : ''} ${o.segundos ? 'segundos' : 'reps'}` : 'AMRAP');
  if (o.rpe) partes.push(`RPE ${textoRango(o.rpe)}`);
  const p = o.peso == null ? null : pesoEnPalabras(o.peso, corporal, pc);
  if (p) partes.push(p);
  return partes.join(', ');
}

function lineaSerie(s: SerieRegistro, n: number, papel: string, ej: Ejercicio, pc: number, e1Dia: number): string {
  const etiqueta = s.tipo === 'myo' ? 'miniserie de myo-reps' : s.tipo === 'drop' ? 'bajada de dropset' : papel;
  const cabeza = `- Serie ${n}${etiqueta ? ` · ${etiqueta}` : ''} · pedido: ${pedido(s.objetivo, ej.corporal, pc)}`;
  if (!s.hecho) return `${cabeza} · hecho: ${s.saltada ? 'saltada' : 'no registrada'}`;

  const h = s.hecho;
  const partes = [pesoEnPalabras(h.peso, ej.corporal, pc), `${h.reps} ${s.objetivo.segundos ? 'segundos' : 'reps'}`, h.rpe != null ? `RPE ${fmt(h.rpe)}` : 'sin RPE'];
  let linea = `${cabeza} · hecho: ${partes.filter(Boolean).join(', ')}`;

  const e1 = e1rmDeSerie(s, ej, pc);
  if (e1 != null) linea += ` · e1RM calculado ${kg(Math.round(e1))} kg${enTabla(h.reps, h.rpe!) ? '' : ' (estimado, fuera de tabla)'}`;
  // En las back-offs, el RPE que la tabla predice con el e1RM del top del día (el desvío de la sección 6.4).
  const total = totalHecho(s, ej, pc);
  if (s.grupo > 0 && !s.tipo && e1Dia > 0 && total && !s.objetivo.segundos && h.rpe != null)
    linea += ` · RPE que predice la tabla para esta carga: ${fmt(rpeEsperado(total, h.reps, e1Dia))}`;
  return linea;
}

function bloqueEjercicio(item: ItemSesion, anterior: ItemSesion | undefined, ejercicios: Map<string, Ejercicio>, pc: number): string[] {
  const ej = ejercicios.get(item.ejercicioId);
  if (!ej) return [`### Ejercicio desconocido (${item.ejercicioId})`];
  const datos: string[] = [NIVEL[ej.nivel]];
  const padre = ej.padreId ? ejercicios.get(ej.padreId) : null;
  if (padre) datos.push(`variante de ${padre.nombre}`);
  if (ej.variantes.length) datos.push(`modificadores: ${ej.variantes.join(', ')}`);
  if (ej.corporal) datos.push('con peso corporal');
  if (item.superserie && anterior) datos.push(`en superserie con ${ejercicios.get(anterior.ejercicioId)?.nombre ?? 'el anterior'}`);

  const r = interpretar(item.prescripcion);
  const p = r.ok ? r.valor : null;
  const e1Dia = Math.max(0, ...item.series.filter((s) => s.grupo === 0).map((s) => e1rmDeSerie(s, ej, pc) ?? 0));
  const delTop = item.series.find((s) => s.grupo === 0)?.ejercicioId;

  const lineas = [`### ${ej.nombre} (${datos.join(' · ')})`, `Prescripción: ${prescripcionEnPalabras(item.prescripcion, ej.corporal)}`];
  item.series.forEach((s, i) => {
    const papel = p ? rol(p, Math.min(s.grupo, p.grupos.length - 1)) : 'series';
    // El e1RM del top no predice nada de otra combinación.
    const linea = lineaSerie(s, i + 1, papel === 'series' ? '' : papel, ej, pc, s.ejercicioId === delTop ? e1Dia : 0);
    lineas.push(s.ejercicioId ? `${linea} · como ${ejercicios.get(s.ejercicioId)?.nombre ?? 'otra variante'}` : linea);
  });
  return lineas;
}

function bloqueSesion(s: Sesion, datos: DatosIA): string {
  const iso = fechaLocal(new Date(s.inicio));
  const pc = s.pesoCorporal ?? datos.pesoCorporal;
  const lineas = [`## ${iso} (${diaDe(iso)}) · fuerza · ${s.nombre} · peso corporal ${kg(pc)} kg`];
  if (s.fin) lineas.push(`Duración: ${reloj((s.fin - s.inicio) / 1000)}.`);
  s.items.forEach((item, i) => lineas.push('', ...bloqueEjercicio(item, s.items[i - 1], datos.ejercicios, pc)));
  if (s.nota) lineas.push('', `Nota de la sesión: ${s.nota}`);
  return lineas.join('\n');
}

function bloqueCarrera(c: Carrera): string {
  const lineas = [`## ${c.fecha} (${diaDe(c.fecha)}) · carrera · ${TIPO_CARRERA[c.tipo]}`];
  const partes = [`distancia ${fmt(Math.round(c.distancia / 10) / 100)} km`, `tiempo ${reloj(c.tiempo)}`, `ritmo medio ${ritmo(c.distancia, c.tiempo)}`];
  if (c.fc) partes.push(`pulso medio ${c.fc.media} lpm`, `pulso máximo ${c.fc.max} lpm`);
  if (c.rpe != null) partes.push(`RPE de la sesión ${fmt(c.rpe)}`);
  lineas.push(`- ${partes.join(' · ')}`);
  if (c.tramos) lineas.push(`- Tramos a ritmo objetivo: ${c.tramos.reps} × ${c.tramos.metros} m con ${c.tramos.pausa} s de pausa`);
  if (c.intervalos) lineas.push(`- Intervalos: ${c.intervalos}`);
  c.vueltas?.forEach((v, i) =>
    lineas.push(`- Vuelta ${i + 1}: ${fmt(Math.round(v.distancia))} m en ${reloj(v.tiempo)} (${ritmo(v.distancia, v.tiempo)})${v.fc ? `, pulso medio ${v.fc} lpm` : ''}`),
  );
  if (c.nota) lineas.push(`- Nota: ${c.nota}`);
  return lineas.join('\n');
}

function bloqueEstres(d: DiaEstres): string {
  const partes = [`${fmt(d.horas)} h de estrés sostenido (guardia o jornada larga)`];
  if (d.sueno != null) partes.push(`${fmt(d.sueno)} h de sueño`);
  return `## ${d.fecha} (${diaDe(d.fecha)}) · día estresante\n- ${partes.join(' · ')}${d.nota ? `\n- Nota: ${d.nota}` : ''}`;
}

function bloqueChequeo(c: Chequeo): string {
  const partes: string[] = [];
  if (c.recuperacion != null) partes.push(`recuperación ${fmt(c.recuperacion)}/10 (0 destruido, 10 como nuevo)`);
  if (c.agujetas != null) partes.push(`agujetas ${fmt(c.agujetas)}/10`);
  if (c.zonas.length) partes.push(`zonas con agujetas: ${c.zonas.join(', ')}`);
  return `## ${c.fecha} (${diaDe(c.fecha)}) · cómo amaneció al día siguiente de entrenar\n- ${partes.join(' · ')}${c.nota ? `\n- Nota: ${c.nota}` : ''}`;
}

function bloquePrograma(prog: Programa, ejercicios: Map<string, Ejercicio>): string {
  const lineas = [
    `# Programa vigente: ${prog.nombre}`,
    'Rotación por secuencia, no por calendario: se hace el día que sigue (Día 1 → 2 → 3 → 1…) cuando se puede entrenar.',
  ];
  for (const pl of prog.plantillas) {
    lineas.push('', `## ${pl.nombre}`);
    pl.slots.forEach((slot, i) => {
      const ej = ejercicios.get(slot.ejercicioId);
      const ss = slot.superserie && i > 0 ? ` (en superserie con ${ejercicios.get(pl.slots[i - 1].ejercicioId)?.nombre ?? 'el anterior'})` : '';
      lineas.push(`- ${ej?.nombre ?? '?'} (${ej ? NIVEL[ej.nivel] : '?'})${ss}: ${prescripcionEnPalabras(slot.prescripcion, !!ej?.corporal)}`);
    });
  }
  const refs = [...ejercicios.values()].filter((e) => !e.archivado && e.e1rmRef != null);
  if (refs.length) {
    lineas.push('', '## e1RM de referencia fijados a mano');
    for (const e of refs) lineas.push(`- ${e.nombre}: ${kg(e.e1rmRef)} kg${e.corporal ? ' (peso corporal + lastre)' : ''}`);
  }
  return lineas.join('\n');
}

export function exportarMarkdown(datos: DatosIA): string {
  const enRango = (iso: string) => datos.desde == null || iso >= datos.desde;
  const hoy = fechaLocal(datos.hoy);

  // Todo lo que pasó, en un solo orden cronológico: así se ve qué vino antes de qué (guardia → sesión).
  const eventos: { fecha: string; orden: number; texto: string }[] = [];
  for (const s of datos.sesiones) {
    const iso = fechaLocal(new Date(s.inicio));
    if (s.fin != null && enRango(iso)) eventos.push({ fecha: iso, orden: s.inicio, texto: bloqueSesion(s, datos) });
  }
  for (const c of datos.carreras) if (enRango(c.fecha)) eventos.push({ fecha: c.fecha, orden: 1, texto: bloqueCarrera(c) });
  for (const d of datos.estres) if (enRango(d.fecha)) eventos.push({ fecha: d.fecha, orden: 0, texto: bloqueEstres(d) });
  for (const c of datos.chequeos)
    if (!c.descartado && enRango(c.fecha) && (c.recuperacion != null || c.agujetas != null || c.nota))
      eventos.push({ fecha: c.fecha, orden: 0, texto: bloqueChequeo(c) });
  eventos.sort((a, b) => a.fecha.localeCompare(b.fecha) || a.orden - b.orden);

  const titulo = datos.desde ? `del ${datos.desde} al ${hoy}` : `completo, exportado el ${hoy}`;
  const partes = [`# Registro de entrenamiento ${titulo}`, CONVENCIONES];
  partes.push(eventos.length ? eventos.map((e) => e.texto).join('\n\n') : '_No hay nada registrado en este período._');
  if (datos.programa) partes.push(bloquePrograma(datos.programa, datos.ejercicios));
  return partes.join('\n\n') + '\n';
}
