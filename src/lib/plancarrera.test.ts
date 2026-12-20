import { describe, expect, it } from 'vitest';
import { cola, ESCALONES, estadoRotacion, propuestas } from './plancarrera';
import type { Carrera, SaltoCarrera } from './db';

const jueves = new Date('2026-11-05T08:00:00');
const libre = { sinExigentePorGuardia: false, sinExigentePorAgujetas: false, noSeEntrena: false };
const c = (fecha: string, tipo: Carrera['tipo'], min = 30, extra: Partial<Carrera> = {}): Carrera =>
  ({ id: fecha + tipo, fecha, tipo, distancia: 5000, tiempo: min * 60, intervalos: '', nota: '', ...extra });
const salto = (tipo: SaltoCarrera['tipo'], fecha: string): SaltoCarrera => ({ tipo, ts: new Date(fecha + 'T20:00:00').getTime() });

describe('la rotación', () => {
  it('sin nada registrado arranca por la larga', () => {
    expect(cola([])).toEqual(['larga', 'especifica', 'facil', 'umbral']);
  });

  it('lo del plan anterior no cuenta', () => {
    expect(cola([c('2026-10-27', 'facil'), c('2026-10-22', 'calidad')])[0]).toBe('larga');
  });

  it('sigue la secuencia y vuelve a empezar', () => {
    const hechas = [c('2026-11-01', 'larga'), c('2026-11-03', 'especifica'), c('2026-11-05', 'facil'), c('2026-11-07', 'umbral')];
    expect(cola(hechas)[0]).toBe('larga');
    expect(cola(hechas.slice(0, 2))[0]).toBe('facil');
  });

  it('el test ocupa el lugar de la específica', () => {
    expect(cola([c('2026-11-01', 'larga'), c('2026-11-03', 'test')])[0]).toBe('facil');
  });

  it('un salto la saca como si se hubiera hecho', () => {
    expect(cola([c('2026-11-01', 'larga')], [salto('especifica', '2026-11-02')])[0]).toBe('facil');
  });

  it('la suave hecha en lugar de la exigente deja a la exigente primera', () => {
    expect(cola([c('2026-11-01', 'larga'), c('2026-11-03', 'facil')])).toEqual(['especifica', 'umbral', 'larga', 'especifica']);
  });
});

describe('qué toca hoy', () => {
  it('la primera de la cola', () => {
    expect(estadoRotacion([c('2026-11-02', 'larga')], [], libre, jueves).sugerida).toBe('especifica');
  });

  it('con agujetas, la exigente cede a la suave que sigue', () => {
    const s = estadoRotacion([c('2026-11-02', 'larga')], [], { ...libre, sinExigentePorAgujetas: true }, jueves);
    expect(s.bloqueo).toBe('agujetas de 6/10 o más');
    expect(s.sugerida).toBe('facil');
  });

  it('si ya corrió hoy o no se entrena, nada', () => {
    expect(estadoRotacion([c('2026-11-05', 'larga')], [], libre, jueves).sugerida).toBeNull();
    expect(estadoRotacion([], [], { ...libre, noSeEntrena: true }, jueves).sugerida).toBeNull();
  });

  it('cuenta las salidas de la semana y el último salto', () => {
    const s = estadoRotacion([c('2026-10-30', 'larga'), c('2026-11-03', 'especifica')], [salto('facil', '2026-11-04')], libre, jueves);
    expect(s.enLaSemana).toBe(1);
    expect(s.ultimoSalto?.tipo).toBe('facil');
    expect(s.cola[0]).toBe('umbral');
  });
});

describe('progresiones', () => {
  const conTest = [c('2026-11-01', 'test', 15)];

  it('sin test registrado, la específica es el test', () => {
    expect(propuestas([], false, jueves).especifica.tipo).toBe('test');
  });

  it('la específica arranca en 400 m y sube de escalón al completar la meta', () => {
    expect(propuestas(conTest, false, jueves).especifica.tramos).toEqual({ metros: 400, reps: 6, pausa: 120 });
    const cinco = c('2026-11-03', 'especifica', 30, { tramos: { metros: 400, reps: 5, pausa: 120 } });
    expect(propuestas([...conTest, cinco], false, jueves).especifica.tramos?.metros).toBe(400);
    const seis = c('2026-11-04', 'especifica', 30, { tramos: { metros: 400, reps: 6, pausa: 120 } });
    expect(propuestas([...conTest, cinco, seis], false, jueves).especifica.tramos).toEqual({ metros: 600, reps: 4, pausa: 120 });
  });

  it('los escalones suman 2.400 m', () => {
    for (const e of ESCALONES) expect(e.metros * e.meta).toBe(2400);
  });

  it('las sesiones de cinta van cortas, como en la nota del 2026-11-11', () => {
    const p = propuestas(conTest, false, jueves);
    expect(p.especifica.contenido).toMatch(/Rampa de 2, 2 y 2 min a 7, 8 y 8,5 km\/h/);
    expect(p.especifica.contenido).toMatch(/una pasada de 20 s/i);
    expect(p.especifica.contenido).toMatch(/3 min de vuelta a la calma/);
    expect(p.umbral.contenido).toMatch(/Rampa de 2, 2 y 2 min.*3 min de vuelta a la calma/);
  });

  it('a las 6 semanas del último test vuelve a tocar', () => {
    expect(propuestas(conTest, false, new Date('2026-12-14T08:00:00')).especifica.tipo).toBe('test');
  });

  it('la larga arranca en 40 min y suma 5', () => {
    expect(propuestas([], false, jueves).larga.contenido).toMatch(/^40 min/);
    expect(propuestas([c('2026-11-01', 'larga', 41)], false, jueves).larga.contenido).toMatch(/^45 min/);
  });

  it('la fácil suma 5 cada dos vueltas', () => {
    expect(propuestas([c('2026-11-01', 'facil', 30)], false, jueves).facil.contenido).toMatch(/^30 min/);
    expect(propuestas([c('2026-11-01', 'facil', 30), c('2026-11-03', 'facil', 30)], false, jueves).facil.contenido).toMatch(/^35 min/);
  });

  it('la progresiva va la tercera de cada tres umbrales y no avanza la progresión', () => {
    const u = (fecha: string, intervalos = '') => ({ ...c(fecha, 'umbral'), intervalos });
    expect(propuestas([u('2026-11-01')], false, jueves).umbral.nombre).toBe('Umbral');
    const dos = [u('2026-11-08'), u('2026-11-01')];
    const p = propuestas(dos, false, jueves).umbral;
    expect(p.nombre).toBe('Progresiva');
    expect(p.intervalos).toMatch(/^Progresiva: 30 min/);
    expect(p.progresion).toMatch(/el próximo umbral es 2 × 12 min/);
    // Hecha la progresiva, vuelve el umbral con el paso que tocaba.
    const despues = propuestas([u('2026-11-15', p.intervalos), ...dos], false, jueves).umbral;
    expect(despues.nombre).toBe('Umbral');
    expect(despues.intervalos).toMatch(/^2 × 12 min/);
  });

  it('el umbral sube un paso por cada umbral hecho', () => {
    expect(propuestas([], false, jueves).umbral.intervalos).toMatch(/^2 × 8 min/);
    expect(propuestas([c('2026-11-01', 'umbral')], false, jueves).umbral.intervalos).toMatch(/^2 × 10 min/);
  });

  it('después de la guardia, todo acortado', () => {
    expect(propuestas([], true, jueves).larga.contenido).toMatch(/^30 min.*acortada/);
  });
});
