"""Genera los sonidos de la app (res/raw): el triple pitido de la PWA (src/lib/dispositivo.ts) y un tic.

pitido: tres tonos de 0,18 s cada 0,22 s, 880, 880 y 1320 Hz, con subida y caída exponenciales.
tic: un tono de 880 Hz de 0,08 s, para los tres últimos segundos del descanso.
Se corre a mano si cambian: python3 app/sonidos.py
"""
import math, struct, wave, pathlib

TASA = 44100
destino = pathlib.Path(__file__).parent / "src/main/res/raw"

def tono(f, dur, pico=0.3):
    n = int(TASA * dur)
    out = []
    for i in range(n):
        t = i / TASA
        sube = min(1.0, t / 0.02)
        cae = math.exp(-max(0.0, t - 0.02) * 25)
        out.append(pico * sube * cae * math.sin(2 * math.pi * f * t))
    return out

def escribir(nombre, muestras):
    with wave.open(str(destino / nombre), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(TASA)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, m * 3)) * 32767)) for m in muestras))

pitido = [0.0] * int(TASA * 0.7)
for i, f in enumerate([880, 880, 1320]):
    inicio = int(TASA * 0.22 * i)
    for j, m in enumerate(tono(f, 0.18)):
        pitido[inicio + j] += m
escribir("pitido.wav", pitido)
escribir("tic.wav", tono(880, 0.08))
