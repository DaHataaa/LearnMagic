"""Generates simple placeholder SFX/music for the Learn Magic combat sandbox.

These are intentionally basic synthesized sounds: the real sound design is
handled by the project owner later. Replace WAV files in assets/sounds with the
same names to swap them in-game (or point the audio manager at new files).

Requires: numpy, standard library wave module.
"""
from __future__ import annotations

import os
import wave
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "assets", "sounds")
os.makedirs(OUT, exist_ok=True)
SR = 44100
rng = np.random.default_rng(1234)


def t(dur):
    return np.arange(int(SR * dur), dtype=np.float64) / SR


def env(dur, attack=0.005, decay=None, power=1.0):
    n = int(SR * dur)
    x = np.linspace(0.0, 1.0, n)
    a = max(1, int(SR * attack))
    e = np.ones(n)
    e[:a] = np.linspace(0.0, 1.0, a)
    if decay is None:
        decay = dur
    e *= np.exp(-x * (dur / max(decay, 1e-4)) * 3.0)
    return e ** power


def sine(freq, dur, phase=0.0):
    tt = t(dur)
    if np.isscalar(freq):
        return np.sin(2 * np.pi * freq * tt + phase)
    # frequency sweep: array of freq or tuple (start, end)
    f = np.interp(np.linspace(0, 1, len(tt)), [0, 1], [freq[0], freq[1]])
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph + phase)


def noise(dur):
    return rng.uniform(-1.0, 1.0, int(SR * dur))


def lowpass(x, alpha):
    """one-pole low-pass, alpha in (0,1] (small = smoother)."""
    y = np.empty_like(x)
    acc = 0.0
    for i, v in enumerate(x):
        acc += alpha * (v - acc)
        y[i] = acc
    return y


def highpass(x, alpha):
    return x - lowpass(x, alpha)


def norm(x, peak=0.85):
    m = np.max(np.abs(x))
    if m < 1e-9:
        return x
    return x / m * peak


def mix(*parts):
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[:len(p)] += p
    return out


def delay(part, seconds, gain=1.0):
    d = int(SR * seconds)
    out = np.zeros(len(part) + d)
    out[:len(part)] += part
    out[d:d + len(part)] += part * gain
    return out


def save(name, x, peak=0.85):
    x = norm(x, peak)
    data = (np.clip(x, -1.0, 1.0) * 32767.0).astype(np.int16)
    path = os.path.join(OUT, name)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data.tobytes())
    print("wrote", name, f"{len(x) / SR:.2f}s")


def main():
    # --- casts -----------------------------------------------------------
    dur = 0.16
    crackle = highpass(noise(dur), 0.25) * env(dur, 0.002, 0.05)
    body = sine((900, 420), dur) * env(dur, 0.002, 0.06)
    save("cast_quick.wav", mix(crackle * 0.7, body * 0.8), 0.7)

    dur = 0.42
    rise = sine((160, 520), dur) * env(dur, 0.08, 0.35) * 0.5
    airy = highpass(noise(dur), 0.18) * env(dur, 0.10, 0.3) * 0.8
    pop = np.concatenate([np.zeros(int(SR * 0.36)), sine(660, 0.06) * env(0.06, 0.002, 0.04)])
    save("cast_charged.wav", mix(rise, airy, pop * 0.45), 0.75)

    dur = 0.6
    hum = sine((110, 330), dur) * env(dur, 0.12, 0.45) * 0.35
    shimmer = sine((1320, 1760), dur) * env(dur, 0.15, 0.35) * 0.12
    save("charge_up.wav", mix(hum, shimmer), 0.55)

    dur = 0.62
    boom = sine((130, 38), dur) * env(dur, 0.003, 0.25) * 1.1
    blast = lowpass(noise(dur), 0.10) * env(dur, 0.002, 0.15) * 1.6
    crack = highpass(noise(0.12), 0.4) * env(0.12, 0.001, 0.03) * 0.6
    save("explosion.wav", mix(boom, blast, crack), 0.9)

    # --- hits & entities ---------------------------------------------------
    dur = 0.09
    thud = sine((190, 70), dur) * env(dur, 0.001, 0.035)
    tick = highpass(noise(dur), 0.5) * env(dur, 0.001, 0.015) * 0.5
    save("hit_enemy.wav", mix(thud, tick), 0.75)

    dur = 0.32
    puff = lowpass(noise(dur), 0.22) * env(dur, 0.005, 0.16)
    fall = sine((320, 90), dur) * env(dur, 0.005, 0.12) * 0.5
    save("enemy_die.wav", mix(puff * 0.9, fall), 0.7)

    dur = 0.24
    thud = sine((150, 55), dur) * env(dur, 0.002, 0.08) * 1.1
    sting = (sine(392, dur) + sine(370, dur) * 0.6) * env(dur, 0.004, 0.08) * 0.25
    save("player_hurt.wav", mix(thud, sting), 0.8)

    dur = 0.2
    whoosh = highpass(noise(dur), 0.12) * np.sin(np.linspace(0, np.pi, int(SR * dur))) ** 1.5
    sweep = sine((700, 240), dur) * env(dur, 0.02, 0.09) * 0.25
    save("dash.wav", mix(whoosh, sweep), 0.65)

    # --- runes -------------------------------------------------------------
    dur = 0.9
    tt = t(dur)
    pad = (
        np.sin(2 * np.pi * 523.25 * tt) * 0.35
        + np.sin(2 * np.pi * 784.0 * tt + 0.4) * 0.22
        + np.sin(2 * np.pi * 1046.5 * tt + 1.1) * 0.16
    )
    trem = 0.8 + 0.2 * np.sin(2 * np.pi * 7.0 * tt)
    pad_env = np.sin(np.linspace(0, np.pi, len(tt))) ** 0.8
    sparkle = highpass(noise(dur), 0.5) * (0.4 + 0.6 * np.abs(np.sin(2 * np.pi * 11 * tt))) * 0.08
    save("rune_draw.wav", mix(pad * trem * pad_env, sparkle * pad_env), 0.5)

    notes = [1046.5, 1318.5, 1568.0, 2093.0]
    chime = np.zeros(int(SR * 0.75))
    for i, f in enumerate(notes):
        d = 0.45
        n = sine(f, d) * env(d, 0.003, 0.14) * 0.55 + sine(f * 2, d) * env(d, 0.003, 0.08) * 0.15
        s = int(SR * 0.075 * i)
        chime[s:s + len(n)] += n
    air = highpass(noise(0.5), 0.45) * env(0.5, 0.05, 0.2) * 0.15
    save("rune_success.wav", mix(chime, delay(chime, 0.11, 0.25) * 0.35, air), 0.8)

    dur = 0.34
    fizz = lowpass(noise(dur), 0.2) * env(dur, 0.01, 0.1) * 0.8
    down = sine((260, 110), dur) * env(dur, 0.01, 0.14) * 0.6
    save("rune_fail.wav", mix(fizz, down), 0.6)

    # --- orbs & ui -----------------------------------------------------------
    dur = 0.13
    ping = sine((1150, 1700), dur) * env(dur, 0.002, 0.05) + sine(2300, dur) * env(dur, 0.002, 0.03) * 0.3
    save("orb_pickup.wav", ping, 0.55)

    chime2 = np.zeros(int(SR * 0.5))
    for i, f in enumerate([784.0, 1174.7, 1568.0]):
        d = 0.32
        n = sine(f, d) * env(d, 0.004, 0.12) * 0.5
        s = int(SR * 0.07 * i)
        chime2[s:s + len(n)] += n
    save("orb_power.wav", mix(chime2, delay(chime2, 0.12, 0.3) * 0.35), 0.7)

    dur = 0.05
    save("ui_switch.wav", sine(880, dur) * env(dur, 0.001, 0.02), 0.45)

    dur = 0.7
    low1 = sine((220, 110), dur) * env(dur, 0.01, 0.2) * 0.5
    low2 = sine((165, 82), dur) * env(dur, 0.02, 0.25) * 0.5
    save("death.wav", mix(low1, low2), 0.7)

    dur = 0.6
    up = np.zeros(int(SR * 0.7))
    for i, f in enumerate([392.0, 523.25, 659.25, 784.0]):
        d = 0.35
        n = sine(f, d) * env(d, 0.005, 0.14) * 0.45
        s = int(SR * 0.08 * i)
        up[s:s + len(n)] += n
    save("respawn.wav", up, 0.65)

    dur = 0.1
    sizzle = highpass(noise(dur), 0.45) * env(dur, 0.005, 0.04)
    save("burn.wav", sizzle, 0.35)

    # --- soft loopable ambience (placeholder) ---------------------------------
    dur = 12.0
    n = int(SR * dur)
    tt = np.arange(n) / SR
    # loop-safe frequencies (integer cycles over the loop)
    def lf(f):
        return np.sin(2 * np.pi * round(f * dur) / dur * tt)
    pad = lf(110.0) * 0.22 + lf(164.81) * 0.13 + lf(220.0) * 0.10 + lf(329.63) * 0.05
    pad *= 0.75 + 0.25 * np.sin(2 * np.pi * 3 / dur * tt)
    # wind: circularly filtered noise via periodic low-pass in frequency domain
    wn = rng.uniform(-1.0, 1.0, n)
    spec = np.fft.rfft(wn)
    freqs = np.fft.rfftfreq(n, 1 / SR)
    spec *= 1.0 / (1.0 + (freqs / 480.0) ** 2)
    wind = np.fft.irfft(spec, n)
    wind = wind / np.max(np.abs(wind)) * 0.10
    wind *= 0.7 + 0.3 * np.sin(2 * np.pi * 2 / dur * tt + 1.3)
    # tiny periodic crackle of the fire
    crackle = np.zeros(n)
    for _ in range(26):
        pos = rng.integers(0, n - 2000)
        burst = highpass(noise(0.02), 0.4) * env(0.02, 0.001, 0.006) * rng.uniform(0.05, 0.14)
        crackle[pos:pos + len(burst)] += burst
    save("ambience_clearing.wav", mix(pad, wind, crackle), 0.5)


if __name__ == "__main__":
    main()
