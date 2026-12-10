#!/usr/bin/env python3
"""Generate ultra-short (~50 ms) soft acoustic wood-pop / muted marimba navigation cues.

Outputs 44.1 kHz 16-bit mono PCM WAV files into `android/app/src/main/res/raw/`:
  - `sfx_folder_open.wav`: ~50 ms gentle warm marimba wood-pop for entering a folder.
  - `sfx_folder_back.wav`: ~52 ms slightly lower-pitched softer wood-pop for manual Back.
"""

from __future__ import annotations

import math
import pathlib
import struct
import wave

REPO_ROOT = pathlib.Path(__file__).resolve().parents[1]
RAW_DIR = REPO_ROOT / "android" / "app" / "src" / "main" / "res" / "raw"
SAMPLE_RATE = 44100


def synthesize_wood_pop(
    duration_ms: float,
    start_freq_hz: float,
    end_freq_hz: float,
    decay_rate: float,
    peak_amplitude: float = 0.72,
) -> bytes:
    num_samples = int(round(SAMPLE_RATE * duration_ms / 1000.0))
    attack_samples = max(1, int(round(SAMPLE_RATE * 0.0028)))  # 2.8 ms soft attack (zero click)
    release_samples = max(1, int(round(SAMPLE_RATE * 0.006)))  # 6 ms smooth tail fade-out

    pcm = bytearray()
    phase1 = 0.0
    phase2 = 0.0

    for i in range(num_samples):
        t = i / SAMPLE_RATE
        progress = i / max(1, num_samples - 1)
        freq = start_freq_hz + (end_freq_hz - start_freq_hz) * (progress ** 0.7)

        phase1 += 2.0 * math.pi * freq / SAMPLE_RATE
        # Muted marimba / wooden bar characteristic: warm fundamental + very soft ~2.76x overtone
        phase2 += 2.0 * math.pi * (freq * 2.756) / SAMPLE_RATE

        attack_env = min(1.0, i / attack_samples)
        attack_env = 0.5 - 0.5 * math.cos(math.pi * attack_env)
        decay_env = math.exp(-decay_rate * t)
        overtone_env = math.exp(-(decay_rate * 2.4) * t)

        tail_env = 1.0
        remaining = num_samples - 1 - i
        if remaining < release_samples:
            tail_env = 0.5 - 0.5 * math.cos(math.pi * (remaining / release_samples))

        sample = (
            0.86 * math.sin(phase1) * decay_env
            + 0.14 * math.sin(phase2) * overtone_env
        ) * attack_env * tail_env * peak_amplitude

        clamped = max(-1.0, min(1.0, sample))
        pcm.extend(struct.pack("<h", int(round(clamped * 32767.0))))

    return bytes(pcm)


def write_wav(path: pathlib.Path, pcm_bytes: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(pcm_bytes)


def main() -> int:
    open_pcm = synthesize_wood_pop(
        duration_ms=48.0,
        start_freq_hz=590.0,
        end_freq_hz=665.0,
        decay_rate=72.0,
        peak_amplitude=0.72,
    )
    back_pcm = synthesize_wood_pop(
        duration_ms=52.0,
        start_freq_hz=505.0,
        end_freq_hz=445.0,
        decay_rate=68.0,
        peak_amplitude=0.64,
    )

    open_path = RAW_DIR / "sfx_folder_open.wav"
    back_path = RAW_DIR / "sfx_folder_back.wav"
    write_wav(open_path, open_pcm)
    write_wav(back_path, back_pcm)
    print(f"Wrote {open_path.relative_to(REPO_ROOT)} ({open_path.stat().st_size} bytes)")
    print(f"Wrote {back_path.relative_to(REPO_ROOT)} ({back_path.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
