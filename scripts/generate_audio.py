#!/usr/bin/env python3
"""
Deterministic 22050 Hz 16-bit mono PCM WAV synthesizer for Orbit Duel.
- 22 SFX in app/src/main/assets/sfx/ peak-normalized to -0.7 dB.
- 3 BGM tracks in app/src/main/assets/music/ peak-normalized to -6.0 dB.
"""

from __future__ import annotations

import os
import wave
import numpy as np
from scipy import signal

SR = 22050
SFX_PEAK = 10.0 ** (-0.7 / 20.0)   # ~0.9226 (-0.7 dB)
BGM_PEAK = 10.0 ** (-6.0 / 20.0)   # ~0.5012 (-6.0 dB)

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SFX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sfx")
MUSIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "music")


def t_axis(dur_sec: float) -> np.ndarray:
    n = int(round(dur_sec * SR))
    return np.arange(n, dtype=np.float64) / SR


def bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    lo = max(20.0, min(lo_hz, nyq - 150.0)) / nyq
    hi = max(lo + 0.005, min(hi_hz, nyq - 50.0) / nyq)
    sos = signal.butter(order, [lo, hi], btype="bandpass", output="sos")
    return signal.sosfilt(sos, x)


def lowpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    c = max(20.0, min(cutoff_hz, nyq - 50.0)) / nyq
    sos = signal.butter(order, c, btype="lowpass", output="sos")
    return signal.sosfilt(sos, x)


def highpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    c = max(20.0, min(cutoff_hz, nyq - 50.0)) / nyq
    sos = signal.butter(order, c, btype="highpass", output="sos")
    return signal.sosfilt(sos, x)


def sine_sweep(f_start: float, f_end: float, dur_sec: float, exp_curve: bool = True) -> np.ndarray:
    t = t_axis(dur_sec)
    u = t / max(dur_sec, 1e-6)
    freq = f_start * ((f_end / f_start) ** u) if exp_curve else (f_start + (f_end - f_start) * u)
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def pulse_wave(freq: float, dur_sec: float, duty: float = 0.25) -> np.ndarray:
    t = t_axis(dur_sec)
    phase = (t * freq) % 1.0
    return np.where(phase < duty, 1.0, -1.0)


def saw_wave(freq: float, dur_sec: float) -> np.ndarray:
    t = t_axis(dur_sec)
    return 2.0 * ((t * freq) % 1.0) - 1.0


def triangle_wave(freq: float, dur_sec: float) -> np.ndarray:
    t = t_axis(dur_sec)
    return 2.0 * np.abs(2.0 * ((t * freq) % 1.0) - 1.0) - 1.0


def pulse_sweep(
    f_start: float,
    f_end: float,
    dur_sec: float,
    duty: float = 0.25,
    exp_curve: bool = True,
) -> np.ndarray:
    t = t_axis(dur_sec)
    u = t / max(dur_sec, 1e-6)
    freq = f_start * ((f_end / f_start) ** u) if exp_curve else (f_start + (f_end - f_start) * u)
    phase = np.cumsum(freq / SR) % 1.0
    return np.where(phase < duty, 1.0, -1.0)


def chip_noise(dur_sec: float, step_div: int = 4, seed: int = 2026) -> np.ndarray:
    n = int(round(dur_sec * SR))
    if n <= 0:
        return np.zeros(0, dtype=np.float64)
    rng = np.random.default_rng(seed)
    div = max(1, int(step_div))
    m = (n + div - 1) // div
    raw = np.where(rng.random(m) >= 0.5, 1.0, -1.0)
    return np.repeat(raw, div)[:n]


def adsr_env(n: int, attack_s: float = 0.003, decay_s: float = 0.04, sustain: float = 0.5, release_s: float = 0.025) -> np.ndarray:
    env = np.ones(n, dtype=np.float64) * sustain
    a_n = min(n, max(1, int(round(attack_s * SR))))
    d_n = min(max(0, n - a_n), int(round(decay_s * SR)))
    r_n = min(n, max(1, int(round(release_s * SR))))
    env[:a_n] = np.linspace(0.0, 1.0, a_n)
    if d_n > 0:
        env[a_n : a_n + d_n] = np.linspace(1.0, sustain, d_n)
    env[-r_n:] *= np.linspace(1.0, 0.0, r_n)
    return env


def make_seamless_loop(buf: np.ndarray, fade_sec: float = 0.04) -> np.ndarray:
    fade_n = min(len(buf) // 4, int(round(fade_sec * SR)))
    if fade_n <= 4:
        return buf
    w = np.linspace(0.0, 1.0, fade_n)
    head = buf[:fade_n] * w + buf[-fade_n:] * (1.0 - w)
    out = buf.copy()
    out[:fade_n] = head
    return out[:-fade_n]


def save_wav(path: str, data: np.ndarray, target_peak: float) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    x = np.asarray(data, dtype=np.float64)
    x = x - np.mean(x)
    peak = float(np.max(np.abs(x))) if len(x) > 0 else 0.0
    if peak > 1e-9:
        x = x * (target_peak / peak)
    x = np.clip(x, -1.0, 1.0)
    pcm = np.round(x * 32767.0).astype("<i2")
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


# --- 22 Distinct Per-Ship & Arena SFX ---

def sfx_vanguard_torpedo() -> np.ndarray:
    dur = 0.34
    t = t_axis(dur)
    thump = sine_sweep(210.0, 68.0, dur) * np.exp(-t * 14.0)
    whoosh = bandpass(chip_noise(dur, step_div=3, seed=101), 350.0, 2400.0) * (1.0 - np.exp(-t * 25.0)) * np.exp(-t * 6.0)
    tail = pulse_sweep(420.0, 190.0, dur, duty=0.3) * 0.25 * np.exp(-t * 8.0)
    return (thump * 0.9 + whoosh * 0.8 + tail) * adsr_env(len(t), 0.004, 0.08, 0.45, 0.06)


def sfx_vanguard_pd_laser() -> np.ndarray:
    dur = 0.14
    t = t_axis(dur)
    zap = pulse_sweep(2600.0, 640.0, dur, duty=0.22)
    snap = highpass(chip_noise(dur, step_div=2, seed=102), 1800.0) * np.exp(-t * 32.0)
    return (zap * 0.8 + snap * 0.45) * adsr_env(len(t), 0.002, 0.03, 0.35, 0.025)


def sfx_aegis_ion_cannon() -> np.ndarray:
    dur = 0.16
    t = t_axis(dur)
    p1 = pulse_sweep(1380.0, 420.0, dur, duty=0.30) * np.exp(-t * 16.0)
    p2 = sine_sweep(1760.0, 610.0, dur) * np.exp(-t * 14.0)
    # Twin-pulse modulation
    mod = 0.65 + 0.35 * np.cos(2.0 * np.pi * 45.0 * t)
    return (p1 * 0.55 + p2 * 0.55) * mod * adsr_env(len(t), 0.002, 0.03, 0.4, 0.03)


def sfx_aegis_shield_on() -> np.ndarray:
    dur = 0.36
    t = t_axis(dur)
    h1 = sine_sweep(280.0, 560.0, dur)
    h2 = sine_sweep(420.0, 840.0, dur) * 0.55
    shimmer = np.sin(2.0 * np.pi * 24.0 * t) * 0.25 + 0.75
    return (h1 + h2) * shimmer * adsr_env(len(t), 0.015, 0.08, 0.65, 0.09)


def sfx_aegis_shield_block() -> np.ndarray:
    dur = 0.20
    t = t_axis(dur)
    ping = sine_sweep(980.0, 1480.0, dur) * np.exp(-t * 13.0)
    ring = np.sin(2.0 * np.pi * 1120.0 * t) * 0.5 * np.exp(-t * 15.0)
    return (ping + ring) * adsr_env(len(t), 0.002, 0.04, 0.3, 0.04)


def sfx_titan_plasma_lance() -> np.ndarray:
    dur = 0.42
    t = t_axis(dur)
    sub = sine_sweep(165.0, 44.0, dur) * np.exp(-t * 7.5)
    rail = lowpass(saw_wave(145.0, dur) + pulse_sweep(580.0, 130.0, dur, duty=0.35), 2200.0) * np.exp(-t * 6.5)
    crack = bandpass(chip_noise(dur, step_div=2, seed=106), 900.0, 3800.0) * np.exp(-t * 20.0)
    return (sub * 1.1 + rail * 0.65 + crack * 0.45) * adsr_env(len(t), 0.003, 0.09, 0.45, 0.07)


def sfx_titan_drone_launch() -> np.ndarray:
    dur = 0.28
    t = t_axis(dur)
    clunk = lowpass(chip_noise(dur, step_div=5, seed=107), 900.0) * np.exp(-t * 18.0)
    chirp1 = sine_sweep(520.0, 1040.0, dur) * (t < 0.13)
    chirp2 = sine_sweep(680.0, 1360.0, dur) * (t >= 0.12)
    return (clunk * 0.7 + chirp1 * 0.5 + chirp2 * 0.5) * adsr_env(len(t), 0.004, 0.06, 0.5, 0.05)


def sfx_titan_drone_zap() -> np.ndarray:
    dur = 0.10
    t = t_axis(dur)
    tick = pulse_sweep(3100.0, 1180.0, dur, duty=0.20)
    return tick * adsr_env(len(t), 0.002, 0.02, 0.3, 0.02)


def sfx_mirage_arc_beam() -> np.ndarray:
    dur = 0.17
    t = t_axis(dur)
    buzz = pulse_wave(290.0, dur, duty=0.18) * (0.6 + 0.4 * np.sin(2.0 * np.pi * 62.0 * t))
    crackle = bandpass(chip_noise(dur, step_div=2, seed=109), 1400.0, 5200.0)
    return (buzz * 0.55 + crackle * 0.65) * adsr_env(len(t), 0.003, 0.03, 0.55, 0.03)


def sfx_mirage_blink() -> np.ndarray:
    dur = 0.28
    t = t_axis(dur)
    up = sine_sweep(420.0, 2400.0, dur) * np.exp(-t * 5.0)
    harm = sine_sweep(840.0, 3200.0, dur) * 0.45 * np.exp(-t * 6.5)
    sparkle = highpass(chip_noise(dur, step_div=2, seed=110), 2800.0) * 0.35 * np.exp(-t * 11.0)
    return (up + harm + sparkle) * adsr_env(len(t), 0.003, 0.05, 0.45, 0.06)


def sfx_viper_dart() -> np.ndarray:
    dur = 0.11
    t = t_axis(dur)
    zip_wave = pulse_sweep(1950.0, 540.0, dur, duty=0.16)
    return zip_wave * adsr_env(len(t), 0.001, 0.025, 0.35, 0.02)


def sfx_viper_tail_torpedo() -> np.ndarray:
    dur = 0.25
    t = t_axis(dur)
    whistle = sine_sweep(1320.0, 390.0, dur) * 0.75
    boost = bandpass(chip_noise(dur, step_div=3, seed=112), 500.0, 2600.0) * 0.55 * np.exp(-t * 7.0)
    return (whistle + boost) * adsr_env(len(t), 0.004, 0.06, 0.5, 0.04)


def sfx_leech_beam() -> np.ndarray:
    dur = 0.19
    t = t_axis(dur)
    core = saw_wave(220.0, dur) * 0.55 + np.sin(2.0 * np.pi * 660.0 * t) * 0.55
    mod = 0.8 + 0.2 * np.sin(2.0 * np.pi * 32.0 * t)
    return lowpass(core * mod, 2600.0) * adsr_env(len(t), 0.004, 0.03, 0.7, 0.03)


def sfx_leech_snare_launch() -> np.ndarray:
    dur = 0.20
    t = t_axis(dur)
    thump = sine_sweep(260.0, 95.0, dur) * np.exp(-t * 12.0)
    hollow = bandpass(pulse_wave(180.0, dur, 0.4), 200.0, 900.0) * 0.5
    return (thump + hollow) * adsr_env(len(t), 0.003, 0.04, 0.4, 0.04)


def sfx_leech_snare_attach() -> np.ndarray:
    dur = 0.24
    t = t_axis(dur)
    clamp = highpass(chip_noise(dur, step_div=3, seed=115), 1100.0) * np.exp(-t * 28.0)
    drop = sine_sweep(680.0, 190.0, dur) * (0.7 + 0.3 * np.sin(2.0 * np.pi * 28.0 * t))
    return (clamp * 0.7 + drop * 0.75) * adsr_env(len(t), 0.002, 0.05, 0.45, 0.05)


def sfx_thruster_loop() -> np.ndarray:
    dur = 0.68
    raw = chip_noise(dur, step_div=4, seed=116)
    rumble = lowpass(raw, 420.0, order=3) * 0.75 + bandpass(raw, 220.0, 900.0, order=2) * 0.35
    t = t_axis(dur)
    hum = np.sin(2.0 * np.pi * 78.0 * t) * 0.28 + np.sin(2.0 * np.pi * 117.0 * t) * 0.14
    return make_seamless_loop(rumble + hum, fade_sec=0.06)


def sfx_gravity_whip() -> np.ndarray:
    dur = 0.42
    t = t_axis(dur)
    sweep1 = sine_sweep(220.0, 1180.0, dur)
    sweep2 = sine_sweep(330.0, 1770.0, dur) * 0.45
    air = bandpass(chip_noise(dur, step_div=3, seed=117), 450.0, 3200.0) * np.sin(np.pi * t / dur) * 0.45
    return (sweep1 + sweep2 + air) * adsr_env(len(t), 0.02, 0.08, 0.65, 0.09)


def sfx_planet_bounce() -> np.ndarray:
    dur = 0.36
    t = t_axis(dur)
    thud = sine_sweep(140.0, 42.0, dur) * np.exp(-t * 9.0)
    warn = pulse_wave(520.0, dur, duty=0.35) * 0.35 * np.exp(-t * 7.5)
    crunch = lowpass(chip_noise(dur, step_div=5, seed=118), 800.0) * np.exp(-t * 14.0) * 0.55
    return (thud * 1.0 + warn + crunch) * adsr_env(len(t), 0.002, 0.08, 0.4, 0.07)


def sfx_asteroid_hit() -> np.ndarray:
    dur = 0.22
    t = t_axis(dur)
    crunch = bandpass(chip_noise(dur, step_div=5, seed=119), 180.0, 1800.0) * np.exp(-t * 15.0)
    knock = sine_sweep(190.0, 62.0, dur) * np.exp(-t * 18.0)
    return (crunch * 0.85 + knock * 0.65) * adsr_env(len(t), 0.002, 0.04, 0.35, 0.04)


def sfx_ship_explode() -> np.ndarray:
    dur = 0.85
    t = t_axis(dur)
    boom1 = lowpass(chip_noise(dur, step_div=6, seed=120), 650.0) * np.exp(-t * 3.8)
    boom2 = bandpass(chip_noise(dur, step_div=3, seed=121), 400.0, 2600.0) * np.exp(-np.maximum(0.0, t - 0.14) * 5.2) * (t >= 0.12)
    sub = sine_sweep(135.0, 28.0, dur) * np.exp(-t * 3.4)
    return (boom1 * 0.85 + boom2 * 0.65 + sub * 0.9) * adsr_env(len(t), 0.004, 0.15, 0.45, 0.16)


def sfx_surge_warning() -> np.ndarray:
    dur = 0.72
    t = t_axis(dur)
    # Urgent 3-pulse Gravity Surge klaxon
    gate = ((t % 0.24) < 0.15).astype(np.float64)
    tone = pulse_wave(440.0, dur, duty=0.35) * 0.6 + saw_wave(660.0, dur) * 0.4
    return lowpass(tone * gate, 2400.0) * adsr_env(len(t), 0.005, 0.05, 0.8, 0.05)


def sfx_ui_click() -> np.ndarray:
    dur = 0.065
    t = t_axis(dur)
    blip = sine_sweep(1150.0, 1520.0, dur) * 0.8 + pulse_wave(760.0, dur, 0.25) * 0.25
    return blip * adsr_env(len(t), 0.001, 0.015, 0.25, 0.015)


# --- 3 Synth/Tracker 16-Bit Music Tracks ---

def midi_to_hz(midi: int) -> float:
    return 440.0 * (2.0 ** ((midi - 69) / 12.0))


def synth_tracker_loop(
    bpm: float,
    lead_notes: list[int | None],
    bass_notes: list[int | None],
    arp_notes: list[int | None],
    with_drums: bool = True,
    seamless: bool = True,
) -> np.ndarray:
    step_sec = 60.0 / bpm / 4.0  # 16th-note grid
    total_steps = len(lead_notes)
    total_n = int(round(total_steps * step_sec * SR))
    mix = np.zeros(total_n, dtype=np.float64)

    for idx in range(total_steps):
        start = int(round(idx * step_sec * SR))
        end = min(total_n, int(round((idx + 1) * step_sec * SR)))
        n = end - start
        if n <= 4:
            continue
        dur = n / SR

        ln = lead_notes[idx]
        if ln is not None:
            f = midi_to_hz(ln)
            sig = pulse_wave(f, dur, duty=0.25)[:n] * 0.42 + triangle_wave(f * 2.0, dur)[:n] * 0.14
            mix[start:end] += sig * adsr_env(n, 0.004, 0.035, 0.55, 0.025)

        bn = bass_notes[idx % len(bass_notes)]
        if bn is not None:
            f = midi_to_hz(bn)
            sig = lowpass(saw_wave(f, dur)[:n], 620.0) * 0.50
            mix[start:end] += sig * adsr_env(n, 0.003, 0.03, 0.60, 0.02)

        an = arp_notes[idx % len(arp_notes)]
        if an is not None:
            f = midi_to_hz(an)
            sig = triangle_wave(f, dur)[:n] * 0.24
            mix[start:end] += sig * adsr_env(n, 0.002, 0.02, 0.30, 0.02)

        if with_drums:
            beat_pos = idx % 8
            if beat_pos == 0 or beat_pos == 6:
                # Punchy kick
                t = np.arange(n, dtype=np.float64) / SR
                kick = np.sin(2.0 * np.pi * np.cumsum(130.0 * np.exp(-t * 28.0) + 42.0) / SR) * np.exp(-t * 16.0)
                mix[start:end] += kick * 0.52
            elif beat_pos == 4:
                # Crisp 16-bit snare
                t = np.arange(n, dtype=np.float64) / SR
                sn = bandpass(chip_noise(dur, step_div=3, seed=500 + idx)[:n], 700.0, 4200.0) * np.exp(-t * 22.0)
                mix[start:end] += sn * 0.36
            elif idx % 2 == 1:
                t = np.arange(n, dtype=np.float64) / SR
                hh = highpass(chip_noise(dur, step_div=2, seed=700 + idx)[:n], 3600.0) * np.exp(-t * 45.0)
                mix[start:end] += hh * 0.14

    return make_seamless_loop(mix, fade_sec=0.035) if seamless else mix


def bgm_menu_theme() -> np.ndarray:
    # Heroic 16-bit command-deck loop in D minor / F major (116 BPM, 64 steps)
    lead = [
        62, None, 65, None, 69, None, 67, 65, 62, None, 60, None, 62, None, None, None,
        65, None, 69, None, 72, None, 70, 69, 67, None, 65, None, 67, None, None, None,
        69, None, 72, None, 74, None, 72, 70, 69, None, 65, None, 67, None, 65, None,
        64, None, 62, None, 60, None, 62, None, 62, None, None, None, None, None, None, None,
    ]
    bass = [
        38, None, 38, None, 38, None, 45, None, 38, None, 38, None, 41, None, 43, None,
        41, None, 41, None, 41, None, 48, None, 43, None, 43, None, 43, None, 45, None,
        46, None, 46, None, 46, None, 48, None, 41, None, 41, None, 43, None, 43, None,
        45, None, 45, None, 43, None, 41, None, 38, None, 38, None, 45, None, 38, None,
    ]
    arp = [
        50, 53, 57, 62, 50, 53, 57, 62, 50, 53, 57, 60, 50, 53, 57, 62,
        53, 57, 60, 65, 53, 57, 60, 65, 55, 58, 62, 67, 55, 58, 62, 67,
        58, 62, 65, 70, 58, 62, 65, 70, 53, 57, 60, 65, 55, 58, 62, 67,
        57, 61, 64, 69, 55, 58, 62, 67, 50, 53, 57, 62, 50, 53, 57, 62,
    ]
    return synth_tracker_loop(116.0, lead, bass, arp, with_drums=True, seamless=True)


def bgm_duel_theme() -> np.ndarray:
    # Driving high-tempo arcade orbital dogfight loop in E minor (144 BPM, 64 steps)
    lead = [
        64, None, 67, 69, 71, None, 69, 67, 64, 67, 69, None, 67, None, 64, None,
        67, None, 71, 72, 74, None, 72, 71, 69, None, 67, 69, 71, None, None, None,
        76, None, 74, 71, 72, None, 71, 69, 67, 69, 71, None, 69, None, 67, None,
        66, None, 67, 69, 71, None, 66, None, 64, None, 64, None, None, None, None, None,
    ]
    bass = [
        40, 40, 52, 40, 40, 40, 52, 40, 40, 40, 52, 40, 43, 43, 45, 45,
        43, 43, 55, 43, 43, 43, 55, 43, 45, 45, 57, 45, 47, 47, 45, 43,
        48, 48, 60, 48, 45, 45, 57, 45, 43, 43, 55, 43, 45, 45, 43, 42,
        47, 47, 59, 47, 47, 47, 54, 47, 40, 40, 52, 40, 40, 43, 45, 47,
    ]
    arp = [
        52, 55, 59, 64, 52, 55, 59, 64, 52, 55, 59, 64, 55, 59, 62, 67,
        55, 59, 62, 67, 55, 59, 62, 67, 57, 60, 64, 69, 59, 62, 66, 71,
        60, 64, 67, 72, 57, 60, 64, 69, 55, 59, 62, 67, 57, 60, 64, 69,
        59, 63, 66, 71, 59, 63, 66, 71, 52, 55, 59, 64, 52, 55, 59, 64,
    ]
    return synth_tracker_loop(144.0, lead, bass, arp, with_drums=True, seamless=True)


def bgm_victory_fanfare() -> np.ndarray:
    # Punchy ~4-second victory stinger in C major (136 BPM, 36 steps)
    lead = [
        60, None, 64, None, 67, None, 72, None,
        None, 71, 72, None, 74, None, 76, None,
        72, None, 76, None, 79, None, 79, None,
        79, None, 79, None, None, None, None, None,
        None, None, None, None,
    ]
    bass = [
        48, None, 48, None, 48, None, 48, None,
        43, None, 43, None, 43, None, 43, None,
        48, None, 48, None, 48, None, 48, None,
        48, None, 48, None, None, None, None, None,
        None, None, None, None,
    ]
    arp = [
        52, 55, 60, 64, 52, 55, 60, 64,
        55, 59, 62, 67, 55, 59, 62, 67,
        52, 55, 60, 64, 60, 64, 67, 72,
        60, 64, 67, 72, None, None, None, None,
        None, None, None, None,
    ]
    buf = synth_tracker_loop(136.0, lead, bass, arp, with_drums=True, seamless=False)
    fade_n = min(len(buf) // 3, int(round(0.45 * SR)))
    buf[-fade_n:] *= np.linspace(1.0, 0.0, fade_n)
    return buf


def main() -> None:
    sfx_map = {
        "vanguard_torpedo.wav": sfx_vanguard_torpedo,
        "vanguard_pd_laser.wav": sfx_vanguard_pd_laser,
        "aegis_ion_cannon.wav": sfx_aegis_ion_cannon,
        "aegis_shield_on.wav": sfx_aegis_shield_on,
        "aegis_shield_block.wav": sfx_aegis_shield_block,
        "titan_plasma_lance.wav": sfx_titan_plasma_lance,
        "titan_drone_launch.wav": sfx_titan_drone_launch,
        "titan_drone_zap.wav": sfx_titan_drone_zap,
        "mirage_arc_beam.wav": sfx_mirage_arc_beam,
        "mirage_blink.wav": sfx_mirage_blink,
        "viper_dart.wav": sfx_viper_dart,
        "viper_tail_torpedo.wav": sfx_viper_tail_torpedo,
        "leech_beam.wav": sfx_leech_beam,
        "leech_snare_launch.wav": sfx_leech_snare_launch,
        "leech_snare_attach.wav": sfx_leech_snare_attach,
        "thruster_loop.wav": sfx_thruster_loop,
        "gravity_whip.wav": sfx_gravity_whip,
        "planet_bounce.wav": sfx_planet_bounce,
        "asteroid_hit.wav": sfx_asteroid_hit,
        "ship_explode.wav": sfx_ship_explode,
        "surge_warning.wav": sfx_surge_warning,
        "ui_click.wav": sfx_ui_click,
    }

    music_map = {
        "menu_theme.wav": bgm_menu_theme,
        "duel_theme.wav": bgm_duel_theme,
        "victory_fanfare.wav": bgm_victory_fanfare,
    }

    for name, fn in sfx_map.items():
        save_wav(os.path.join(SFX_DIR, name), fn(), SFX_PEAK)
    for name, fn in music_map.items():
        save_wav(os.path.join(MUSIC_DIR, name), fn(), BGM_PEAK)

    print(f"Generated {len(sfx_map)} SFX (-0.7 dB) and {len(music_map)} music tracks (-6.0 dB).")


if __name__ == "__main__":
    main()
