"""Shared types, audio normalization, and resource telemetry for TTS evaluation."""

from __future__ import annotations

import os
import sys
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Any

import numpy as np
import psutil
import soundfile as sf


@dataclass(frozen=True)
class VoiceSpec:
    voice_id: str
    display_name: str
    gender: str  # "female" | "male"
    description: str = ""


@dataclass(frozen=True)
class PhraseItem:
    id: str
    text: str
    category: str


@dataclass
class UtteranceResult:
    engine_id: str
    voice_id: str
    voice_name: str
    gender: str
    phrase_id: str
    phrase_text: str
    latency_ms: float
    audio_duration_ms: float
    rtf: float
    sample_rate: int
    wav_rel_path: str

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class EngineReport:
    engine_id: str
    engine_name: str
    runtime: str
    num_threads: int
    sample_rate: int
    model_disk_mb: float
    cold_start_ms: float
    voice_prep_ms: float
    peak_rss_mb: float
    voices: list[dict[str, Any]]
    summary: dict[str, float]
    utterances: list[dict[str, Any]]
    notes: str = ""

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


def compute_dir_size_mb(path: Path, exclude_names: set[str] | None = None) -> float:
    """Computes total disk size of files under path in MiB."""
    excluded = exclude_names or set()
    total_bytes = 0
    if path.is_file():
        return round(path.stat().st_size / (1024 * 1024), 2)
    for root, dirs, files in os.walk(path):
        dirs[:] = [d for d in dirs if d not in excluded and not d.startswith(".")]
        for fname in files:
            if fname in excluded or fname.startswith("."):
                continue
            fpath = Path(root) / fname
            if fpath.is_file():
                total_bytes += fpath.stat().st_size
    return round(total_bytes / (1024 * 1024), 2)


def normalize_and_save_wav(samples: np.ndarray, sample_rate: int, output_path: Path) -> float:
    """Peak-normalizes mono float audio to -1 dBFS, writes PCM_16 WAV, returns duration in ms."""
    audio = np.asarray(samples, dtype=np.float32).squeeze()
    if audio.ndim > 1:
        audio = audio.mean(axis=-1)

    peak = float(np.max(np.abs(audio))) if audio.size > 0 else 0.0
    if peak > 1e-6:
        target_peak = 0.89125  # -1.0 dBFS
        audio = np.clip(audio * (target_peak / peak), -1.0, 1.0)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(output_path), audio, sample_rate, subtype="PCM_16")
    duration_ms = (len(audio) / float(sample_rate)) * 1000.0 if sample_rate > 0 else 0.0
    return round(duration_ms, 2)


def measure_peak_rss_mb(observed_max_bytes: int = 0) -> float:
    """Returns process peak RSS in MiB using OS peak stats when available."""
    proc = psutil.Process(os.getpid())
    mem = proc.memory_info()
    peak_bytes = max(observed_max_bytes, mem.rss)
    if hasattr(mem, "peak_wset"):
        peak_bytes = max(peak_bytes, int(mem.peak_wset))
    elif sys.platform != "win32":
        try:
            import resource

            ru_max = resource.getrusage(resource.RUSAGE_SELF).ru_maxrss
            # Linux reports KiB, macOS reports bytes
            os_peak = ru_max if sys.platform == "darwin" else ru_max * 1024
            peak_bytes = max(peak_bytes, int(os_peak))
        except Exception:
            pass
    return round(peak_bytes / (1024 * 1024), 2)


def current_rss_bytes() -> int:
    return int(psutil.Process(os.getpid()).memory_info().rss)


def summarize_utterances(utterances: list[UtteranceResult]) -> dict[str, float]:
    """Computes aggregate latency and RTF summary statistics."""
    if not utterances:
        return {}
    latencies = np.array([u.latency_ms for u in utterances], dtype=np.float64)
    rtfs = np.array([u.rtf for u in utterances], dtype=np.float64)
    durations = np.array([u.audio_duration_ms for u in utterances], dtype=np.float64)
    return {
        "count": float(len(utterances)),
        "mean_latency_ms": round(float(np.mean(latencies)), 2),
        "median_latency_ms": round(float(np.median(latencies)), 2),
        "p95_latency_ms": round(float(np.percentile(latencies, 95)), 2),
        "min_latency_ms": round(float(np.min(latencies)), 2),
        "max_latency_ms": round(float(np.max(latencies)), 2),
        "mean_duration_ms": round(float(np.mean(durations)), 2),
        "mean_rtf": round(float(np.mean(rtfs)), 4),
        "median_rtf": round(float(np.median(rtfs)), 4),
        "max_rtf": round(float(np.max(rtfs)), 4),
    }
