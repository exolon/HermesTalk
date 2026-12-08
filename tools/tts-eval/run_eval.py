"""Runs CPU benchmarks for offline Greek TTS candidates and writes results.json + listen.html."""

from __future__ import annotations

import argparse
import json
import os
import platform
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")

from engines.common import PhraseItem
from report_html import generate_listen_html

ROOT_DIR = Path(__file__).resolve().parent
MODELS_DIR = ROOT_DIR / "models"
OUTPUT_DIR = ROOT_DIR / "output"
WAV_DIR = OUTPUT_DIR / "wav"
PHRASES_PATH = ROOT_DIR / "phrases.json"


def load_phrases() -> list[PhraseItem]:
    raw = json.loads(PHRASES_PATH.read_text(encoding="utf-8"))
    return [PhraseItem(id=item["id"], text=item["text"], category=item["category"]) for item in raw]


def run_single_engine_in_process(engine: str, num_threads: int) -> dict[str, Any]:
    phrases = load_phrases()
    if engine == "supertonic":
        from engines.supertonic_eval import run_supertonic_eval

        report = run_supertonic_eval(
            model_dir=MODELS_DIR / "supertonic-3-int8",
            phrases=phrases,
            wav_root=WAV_DIR,
            num_threads=num_threads,
        )
        return report.to_dict()

    if engine == "pocket":
        from engines.pocket_eval import run_pocket_eval

        report = run_pocket_eval(
            model_dir=MODELS_DIR / "pocket-tts-greek",
            phrases=phrases,
            wav_root=WAV_DIR,
            num_threads=num_threads,
        )
        return report.to_dict()

    raise ValueError(f"Unknown engine: {engine}")


def run_engine_isolated(engine: str, num_threads: int) -> dict[str, Any]:
    """Runs one engine in a fresh subprocess so Peak RSS and cold-start timings are unpolluted."""
    partial_path = OUTPUT_DIR / f"_partial_{engine}.json"
    partial_path.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        sys.executable,
        str(Path(__file__).resolve()),
        "--engine",
        engine,
        "--threads",
        str(num_threads),
        "--worker-output",
        str(partial_path),
    ]
    subprocess.run(cmd, check=True)
    data = json.loads(partial_path.read_text(encoding="utf-8"))
    partial_path.unlink(missing_ok=True)
    return data


def print_summary_table(engines: list[dict[str, Any]]) -> None:
    print("\n=== Greek Offline TTS CPU Benchmark Summary ===")
    header = (
        f"{'Engine':<24} | {'Disk MB':>8} | {'Cold ms':>8} | {'Prep ms':>8} | "
        f"{'Mean ms':>8} | {'P95 ms':>8} | {'Mean RTF':>8} | {'Peak RSS':>9}"
    )
    print(header)
    print("-" * len(header))
    for eng in engines:
        s = eng["summary"]
        print(
            f"{eng['engine_name']:<24} | "
            f"{eng['model_disk_mb']:>8.1f} | "
            f"{eng['cold_start_ms']:>8.1f} | "
            f"{eng.get('voice_prep_ms', 0.0):>8.1f} | "
            f"{s['mean_latency_ms']:>8.1f} | "
            f"{s['p95_latency_ms']:>8.1f} | "
            f"{s['mean_rtf']:>8.4f} | "
            f"{eng['peak_rss_mb']:>7.1f} MB"
        )


def main() -> None:
    parser = argparse.ArgumentParser(description="Benchmark offline Greek TTS engines on CPU.")
    parser.add_argument(
        "--engine",
        choices=["all", "supertonic", "pocket"],
        default="all",
        help="Which engine(s) to evaluate.",
    )
    parser.add_argument(
        "--threads",
        type=int,
        default=4,
        help="CPU thread count per engine (default: 4).",
    )
    parser.add_argument(
        "--worker-output",
        type=Path,
        default=None,
        help=argparse.SUPPRESS,
    )
    args = parser.parse_args()

    if args.worker_output is not None:
        report_dict = run_single_engine_in_process(args.engine, args.threads)
        args.worker_output.write_text(json.dumps(report_dict, ensure_ascii=False, indent=2), encoding="utf-8")
        return

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    WAV_DIR.mkdir(parents=True, exist_ok=True)

    target_engines = ["supertonic", "pocket"] if args.engine == "all" else [args.engine]
    engine_reports = [run_engine_isolated(eng, args.threads) for eng in target_engines]

    phrases_raw = json.loads(PHRASES_PATH.read_text(encoding="utf-8"))
    results = {
        "metadata": {
            "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "platform": f"{platform.system()} {platform.release()} ({platform.machine()})",
            "python": platform.python_version(),
            "cpu": platform.processor() or "CPU",
            "num_threads": args.threads,
        },
        "phrases": phrases_raw,
        "engines": engine_reports,
    }

    results_path = OUTPUT_DIR / "results.json"
    results_path.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")

    html_path = generate_listen_html(results, OUTPUT_DIR / "listen.html")
    print_summary_table(engine_reports)
    print(f"\nSaved metrics JSON: {results_path}")
    print(f"Saved listening UI: {html_path}")


if __name__ == "__main__":
    main()
