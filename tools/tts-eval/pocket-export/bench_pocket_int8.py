"""Benchmarks exported Pocket TTS Greek (mixed or full-INT8) strictly via sherpa-onnx 2.0.3."""

from __future__ import annotations

import argparse
import json
import platform
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import numpy as np
import sherpa_onnx
import soundfile as sf

EXPORT_DIR = Path(__file__).resolve().parent
EVAL_ROOT = EXPORT_DIR.parent
sys.path.insert(0, str(EVAL_ROOT))

from engines.common import (
    current_rss_bytes,
    measure_peak_rss_mb,
    normalize_and_save_wav,
)
from report_ab_html import generate_pocket_ab_html

FULL_INT8_BUNDLE_DIR = EXPORT_DIR / "artifacts" / "sherpa-onnx-pocket-tts-greek-int8"
MIXED_BUNDLE_DIR = EXPORT_DIR / "artifacts-mixed"
PHRASES_PATH = EVAL_ROOT / "phrases.json"
OUTPUT_DIR = EVAL_ROOT / "output"

MIXED_VOICES: list[tuple[str, str, str]] = [
    ("athina", "Pocket Mixed Athina", "female"),
    ("kostas", "Pocket Mixed Kostas", "male"),
    ("giorgos", "Pocket Mixed Giorgos", "male"),
    ("eleni", "Pocket Mixed Eleni", "female"),
]

FULL_INT8_VOICES: list[tuple[str, str, str]] = [
    ("athina", "Pocket INT8 Athina", "female"),
    ("kostas", "Pocket INT8 Kostas", "male"),
    ("giorgos", "Pocket INT8 Giorgos", "male"),
    ("eleni", "Pocket INT8 Eleni", "female"),
    ("spyros", "Pocket INT8 Spyros", "male"),
]


def collect_bundle_file_sizes(bundle_dir: Path) -> tuple[float, list[dict[str, Any]]]:
    entries: list[dict[str, Any]] = []
    total_bytes = 0
    for path in sorted(bundle_dir.rglob("*")):
        if not path.is_file() or path.name == "manifest.json":
            continue
        size = path.stat().st_size
        total_bytes += size
        entries.append(
            {
                "path": path.relative_to(bundle_dir).as_posix(),
                "bytes": size,
                "mb": round(size / (1024 * 1024), 3),
            }
        )
    return round(total_bytes / (1024 * 1024), 2), entries


def _load_json_if_exists(path: Path) -> dict[str, Any] | None:
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    return None


def main() -> None:
    parser = argparse.ArgumentParser(description="Benchmark Pocket TTS Greek ONNX bundles via sherpa-onnx.")
    parser.add_argument("--mode", choices=("mixed", "full-int8"), default="mixed")
    parser.add_argument("--threads", type=int, default=4)
    parser.add_argument("--num-steps", type=int, default=1)
    parser.add_argument("--temperature", type=float, default=0.3)
    args = parser.parse_args()

    is_mixed = args.mode == "mixed"
    bundle_dir = MIXED_BUNDLE_DIR if is_mixed else FULL_INT8_BUNDLE_DIR
    engine_id = "pocket_mixed" if is_mixed else "pocket_int8"
    engine_name = "Pocket Mixed (FP32 decoder/flow)" if is_mixed else "Pocket Full INT8"
    wav_subdir = "pocket_mixed" if is_mixed else "pocket_int8"
    wav_out_dir = OUTPUT_DIR / "wav" / wav_subdir
    results_path = OUTPUT_DIR / ("pocket_mixed_results.json" if is_mixed else "pocket_int8_results.json")
    eval_voices = MIXED_VOICES if is_mixed else FULL_INT8_VOICES

    lm_flow_path = bundle_dir / ("lm_flow.onnx" if is_mixed else "lm_flow.int8.onnx")
    lm_main_path = bundle_dir / "lm_main.int8.onnx"
    decoder_path = bundle_dir / ("decoder.onnx" if is_mixed else "decoder.int8.onnx")

    if not lm_main_path.exists() or not decoder_path.exists() or not lm_flow_path.exists():
        raise FileNotFoundError(
            f"Exported {args.mode} bundle missing at {bundle_dir}. "
            f"Run export_pocket_greek_int8.py --mode {args.mode} first."
        )

    phrases = json.loads(PHRASES_PATH.read_text(encoding="utf-8"))
    model_disk_mb, file_sizes = collect_bundle_file_sizes(bundle_dir)
    max_rss = current_rss_bytes()

    config = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(
            pocket=sherpa_onnx.OfflineTtsPocketModelConfig(
                lm_flow=str(lm_flow_path),
                lm_main=str(lm_main_path),
                encoder=str(bundle_dir / "encoder.onnx"),
                decoder=str(decoder_path),
                text_conditioner=str(bundle_dir / "text_conditioner.onnx"),
                vocab_json=str(bundle_dir / "vocab.json"),
                token_scores_json=str(bundle_dir / "token_scores.json"),
                voice_embedding_cache_capacity=16,
            ),
            num_threads=args.threads,
            provider="cpu",
            debug=False,
        )
    )

    t_load = time.perf_counter()
    tts = sherpa_onnx.OfflineTts(config)
    cold_start_ms = round((time.perf_counter() - t_load) * 1000.0, 2)
    max_rss = max(max_rss, current_rss_bytes())

    sample_rate = int(tts.sample_rate)
    wav_out_dir.mkdir(parents=True, exist_ok=True)

    utterances: list[dict[str, Any]] = []
    first_latencies: list[float] = []
    first_rtfs: list[float] = []
    warm_latencies: list[float] = []
    warm_rtfs: list[float] = []

    log_tag = "pocket-mixed" if is_mixed else "pocket-int8"
    for voice_id, display_name, gender in eval_voices:
        ref_wav_path = bundle_dir / "voices" / f"{voice_id}.wav"
        ref_samples, ref_sr = sf.read(ref_wav_path, dtype="float32")
        if ref_samples.ndim > 1:
            ref_samples = ref_samples.mean(axis=-1)
        ref_list = ref_samples.astype(np.float32).tolist()

        for idx, phrase in enumerate(phrases):
            gen_cfg = sherpa_onnx.GenerationConfig()
            gen_cfg.reference_audio = ref_list
            gen_cfg.reference_sample_rate = int(ref_sr)
            gen_cfg.num_steps = args.num_steps
            gen_cfg.speed = 1.0
            gen_cfg.extra = {
                "temperature": str(args.temperature),
                "frames_after_eos": "3",
                "seed": "42",
            }

            t0 = time.perf_counter()
            audio = tts.generate(phrase["text"], gen_cfg)
            latency_ms = round((time.perf_counter() - t0) * 1000.0, 2)
            max_rss = max(max_rss, current_rss_bytes())

            wav_name = f"{engine_id}_{voice_id}_{phrase['id']}.wav"
            wav_path = wav_out_dir / wav_name
            duration_ms = normalize_and_save_wav(audio.samples, int(audio.sample_rate), wav_path)
            rtf = round(latency_ms / duration_ms, 4) if duration_ms > 0 else 0.0
            is_first = idx == 0

            if is_first:
                first_latencies.append(latency_ms)
                first_rtfs.append(rtf)
            else:
                warm_latencies.append(latency_ms)
                warm_rtfs.append(rtf)

            tag = "1st" if is_first else "warm"
            print(
                f"[{log_tag}] {voice_id:7s} ({tag:4s}) | {phrase['id']} ({phrase['text']}): "
                f"{latency_ms:.1f} ms / {duration_ms:.1f} ms (RTF {rtf:.3f})"
            )

            utterances.append(
                {
                    "engine_id": engine_id,
                    "voice_id": voice_id,
                    "voice_name": display_name,
                    "gender": gender,
                    "phrase_id": phrase["id"],
                    "phrase_text": phrase["text"],
                    "is_first_for_voice": is_first,
                    "latency_ms": latency_ms,
                    "audio_duration_ms": duration_ms,
                    "rtf": rtf,
                    "sample_rate": int(audio.sample_rate),
                    "wav_rel_path": f"wav/{wav_subdir}/{wav_name}",
                }
            )

    peak_rss_mb = measure_peak_rss_mb(max_rss)
    all_lat = np.array([u["latency_ms"] for u in utterances], dtype=np.float64)
    all_rtf = np.array([u["rtf"] for u in utterances], dtype=np.float64)
    warm_lat_arr = np.array(warm_latencies, dtype=np.float64)
    warm_rtf_arr = np.array(warm_rtfs, dtype=np.float64)
    first_lat_arr = np.array(first_latencies, dtype=np.float64)

    summary = {
        "total_utterances": len(utterances),
        "first_utterance_mean_ms": round(float(np.mean(first_lat_arr)), 2),
        "first_utterance_max_ms": round(float(np.max(first_lat_arr)), 2),
        "first_utterance_mean_rtf": round(float(np.mean(first_rtfs)), 4),
        "warm_mean_latency_ms": round(float(np.mean(warm_lat_arr)), 2),
        "warm_median_latency_ms": round(float(np.median(warm_lat_arr)), 2),
        "warm_p95_latency_ms": round(float(np.percentile(warm_lat_arr, 95)), 2),
        "warm_mean_rtf": round(float(np.mean(warm_rtf_arr)), 4),
        "warm_max_rtf": round(float(np.max(warm_rtf_arr)), 4),
        "overall_mean_latency_ms": round(float(np.mean(all_lat)), 2),
        "overall_mean_rtf": round(float(np.mean(all_rtf)), 4),
    }

    results = {
        "metadata": {
            "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "platform": f"{platform.system()} {platform.release()} ({platform.machine()})",
            "python": platform.python_version(),
            "cpu": platform.processor() or "CPU",
            "num_threads": args.threads,
            "num_steps": args.num_steps,
            "temperature": args.temperature,
            "precision_mode": args.mode,
        },
        "engine_id": engine_id,
        "engine_name": engine_name,
        "runtime": f"sherpa-onnx {sherpa_onnx.__version__} (ONNX Runtime CPU)",
        "sample_rate": sample_rate,
        "model_disk_mb": model_disk_mb,
        "cold_start_ms": cold_start_ms,
        "peak_rss_mb": peak_rss_mb,
        "file_sizes": file_sizes,
        "voices": [
            {"voice_id": vid, "display_name": name, "gender": gender}
            for vid, name, gender in eval_voices
        ],
        "summary": summary,
        "phrases": phrases,
        "utterances": utterances,
    }

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    results_path.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")

    mixed_res = results if is_mixed else _load_json_if_exists(OUTPUT_DIR / "pocket_mixed_results.json")
    full_int8_res = results if not is_mixed else _load_json_if_exists(OUTPUT_DIR / "pocket_int8_results.json")
    baseline = _load_json_if_exists(OUTPUT_DIR / "results.json")
    html_path = generate_pocket_ab_html(
        mixed_results=mixed_res,
        int8_results=full_int8_res,
        baseline_results=baseline,
        output_dir=OUTPUT_DIR,
        html_path=OUTPUT_DIR / "listen_pocket_int8.html",
    )

    print(f"\n=== {engine_name} (sherpa-onnx {sherpa_onnx.__version__}) Summary ===")
    print(f"Model disk footprint : {model_disk_mb:.2f} MB")
    print(f"Cold-start load time : {cold_start_ms:.1f} ms")
    print(f"1st-utt mean (cold)  : {summary['first_utterance_mean_ms']:.1f} ms (RTF {summary['first_utterance_mean_rtf']:.4f})")
    print(f"Warm mean latency    : {summary['warm_mean_latency_ms']:.1f} ms (P95 {summary['warm_p95_latency_ms']:.1f} ms)")
    print(f"Warm mean RTF        : {summary['warm_mean_rtf']:.4f}")
    print(f"Peak RSS             : {peak_rss_mb:.1f} MB")
    print(f"Saved JSON           : {results_path}")
    print(f"Saved A/B HTML       : {html_path}")


if __name__ == "__main__":
    main()
