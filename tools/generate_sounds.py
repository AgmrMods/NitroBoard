#!/usr/bin/env python3
"""NitroBoard mekanik klavye seslerini sentezler (harici ses dosyası gerekmez).

Çıktı: app/src/main/res/raw/key_click.wav, key_space.wav, key_special.wav
Çalıştır:  python3 tools/generate_sounds.py
Sesi değiştirmek için aşağıdaki SOUNDS tablosundaki frekans/sönüm değerlerini oynat.
"""
import math
import os
import random
import struct
import wave

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def render(length_ms, click_hz, click_tau, thock_hz, thock_tau, thock_delay_ms,
           noise_amp, thock_amp, click_amp, seed):
    rnd = random.Random(seed)
    n = int(RATE * length_ms / 1000)
    out = [0.0] * n
    prev_noise = 0.0
    for i in range(n):
        t = i / RATE
        # 1) Anahtarın "tık"ı: yüksek geçiren gürültü patlaması + rezonans.
        noise = rnd.uniform(-1, 1)
        hp = noise - prev_noise          # basit yüksek geçiren filtre
        prev_noise = noise
        v = noise_amp * hp * math.exp(-t / click_tau)
        v += click_amp * math.sin(2 * math.pi * click_hz * t) * math.exp(-t / (click_tau * 1.8))
        # 2) Tuşun dibe vurması: düşen frekanslı alçak "thock".
        td = t - thock_delay_ms / 1000
        if td > 0:
            f = thock_hz * (1.0 + 0.35 * math.exp(-td / 0.006))
            v += thock_amp * math.sin(2 * math.pi * f * td) * math.exp(-td / thock_tau)
        out[i] = v
    # Sonda tık sesi olmasın: son 6 ms'de yumuşak sönüm; başta 0.3 ms yükseliş.
    fade = int(RATE * 0.006)
    for i in range(fade):
        out[n - 1 - i] *= i / fade
    rise = int(RATE * 0.0003)
    for i in range(rise):
        out[i] *= i / rise
    peak = max(abs(x) for x in out) or 1.0
    return [x / peak * 0.88 for x in out]


# length, click_hz, click_tau, thock_hz, thock_tau, thock_delay, noise_amp, thock_amp, click_amp, seed
SOUNDS = {
    "key_click":   (70, 3100, 0.0030, 210, 0.0120, 4, 0.55, 0.60, 0.30, 11),
    "key_space":   (95, 1700, 0.0045, 120, 0.0200, 5, 0.35, 0.95, 0.20, 23),
    "key_special": (80, 2300, 0.0035, 160, 0.0150, 4, 0.45, 0.75, 0.25, 37),
}

os.makedirs(OUT, exist_ok=True)
for name, params in SOUNDS.items():
    samples = render(*params)
    path = os.path.join(OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x)) * 32767)) for x in samples))
    print(path, os.path.getsize(path), "bytes")
