"""Stages the 15 Mixed-Precision Pocket TTS Greek assets for GitHub Releases (excluding giorgos.wav)."""

from __future__ import annotations

import hashlib
import json
import shutil
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

EXPORT_DIR = Path(__file__).resolve().parent
MIXED_SRC_DIR = EXPORT_DIR / "artifacts-mixed"
RELEASE_DIR = EXPORT_DIR / "release-v1"

EXCLUDED_VOICES = {"giorgos"}
INCLUDED_VOICES = ("athina", "kostas", "eleni", "katerina", "nikos", "sophia", "spyros")
MODEL_FILES = (
    "lm_flow.onnx",
    "lm_main.int8.onnx",
    "encoder.onnx",
    "decoder.onnx",
    "text_conditioner.onnx",
    "vocab.json",
    "token_scores.json",
)


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> None:
    if not MIXED_SRC_DIR.exists():
        raise FileNotFoundError(
            f"Mixed-precision bundle not found at {MIXED_SRC_DIR}. "
            "Run export_pocket_greek_int8.py --mode mixed first."
        )

    if RELEASE_DIR.exists():
        shutil.rmtree(RELEASE_DIR)
    RELEASE_DIR.mkdir(parents=True, exist_ok=True)

    staged: list[Path] = []

    # 1. Copy the 5 ONNX graphs + 2 tokenizer JSONs
    for name in MODEL_FILES:
        src = MIXED_SRC_DIR / name
        if not src.exists():
            raise FileNotFoundError(f"Missing required model file: {src}")
        dst = RELEASE_DIR / name
        shutil.copy2(src, dst)
        staged.append(dst)

    # 2. Filter giorgos out of voices.json
    src_voices_json = MIXED_SRC_DIR / "voices" / "voices.json"
    voices_data = json.loads(src_voices_json.read_text(encoding="utf-8"))
    filtered_voices = [
        entry for entry in voices_data if str(entry.get("name", "")).strip().lower() not in EXCLUDED_VOICES
    ]
    if len(filtered_voices) != len(INCLUDED_VOICES):
        raise ValueError(
            f"Expected {len(INCLUDED_VOICES)} voices after filtering, got {len(filtered_voices)}"
        )
    dst_voices_json = RELEASE_DIR / "voices.json"
    dst_voices_json.write_text(json.dumps(filtered_voices, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    staged.append(dst_voices_json)

    # 3. Copy the 7 curated 24 kHz mono Greek reference WAVs (never giorgos.wav)
    for voice_id in INCLUDED_VOICES:
        src_wav = MIXED_SRC_DIR / "voices" / f"{voice_id}.wav"
        if not src_wav.exists():
            raise FileNotFoundError(f"Missing required voice WAV: {src_wav}")
        dst_wav = RELEASE_DIR / f"{voice_id}.wav"
        shutil.copy2(src_wav, dst_wav)
        staged.append(dst_wav)

    assert len(staged) == 15, f"Expected exactly 15 staged release assets, got {len(staged)}"

    files_meta: list[dict[str, Any]] = []
    total_bytes = 0
    for path in sorted(staged, key=lambda p: p.name):
        size = path.stat().st_size
        total_bytes += size
        files_meta.append(
            {
                "filename": path.name,
                "bytes": size,
                "mb": round(size / (1024 * 1024), 3),
                "sha256": sha256_file(path),
            }
        )

    manifest = {
        "release_tag": "voice-pack-pocket-greek-v1",
        "pack_id": "pocket-greek-mixed",
        "source_repo": "myned-ai/pocket-tts-greek",
        "license": "CC-BY-4.0",
        "sherpa_onnx_target": "2.0.3",
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "voices": list(INCLUDED_VOICES),
        "file_count": len(files_meta),
        "total_bytes": total_bytes,
        "total_mb": round(total_bytes / (1024 * 1024), 2),
        "files": files_meta,
    }
    manifest_path = RELEASE_DIR / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(
        f"[release-v1] Staged {len(files_meta)} assets ({manifest['total_mb']:.2f} MB) into {RELEASE_DIR}"
    )
    for entry in files_meta:
        print(f"  {entry['filename']:24s} {entry['bytes']:10,d} B  {entry['sha256']}")


if __name__ == "__main__":
    main()
