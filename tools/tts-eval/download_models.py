"""Downloads offline Greek TTS candidate models into tools/tts-eval/models/."""

from __future__ import annotations

import json
import os
import shutil
import tarfile
import urllib.request
from pathlib import Path

os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")

from huggingface_hub import HfApi, hf_hub_download, snapshot_download

ROOT_DIR = Path(__file__).resolve().parent
MODELS_DIR = ROOT_DIR / "models"

SUPERTONIC_DIR = MODELS_DIR / "supertonic-3-int8"
SUPERTONIC_TAR_URL = (
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"
    "sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
)
SUPERTONIC_HF_REPO = "csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
SUPERTONIC_REQUIRED_FILES = [
    "duration_predictor.int8.onnx",
    "text_encoder.int8.onnx",
    "vector_estimator.int8.onnx",
    "vocoder.int8.onnx",
    "tts.json",
    "unicode_indexer.bin",
    "voice.bin",
]

POCKET_DIR = MODELS_DIR / "pocket-tts-greek"
POCKET_HF_REPO = "myned-ai/pocket-tts-greek"
POCKET_ONNX_REPO = "MaTsaou/pocket-tts-greek-onnx"
SELECTED_POCKET_VOICES = [
    ("eleni", "female"),
    ("athina", "female"),
    ("spyros", "male"),
    ("kostas", "male"),
]


def download_supertonic() -> Path:
    """Downloads Supertonic 3 INT8 (sherpa-onnx) from GitHub Releases or HF mirror."""
    if all((SUPERTONIC_DIR / f).exists() for f in SUPERTONIC_REQUIRED_FILES):
        print(f"[supertonic] Already downloaded at {SUPERTONIC_DIR}")
        return SUPERTONIC_DIR

    SUPERTONIC_DIR.mkdir(parents=True, exist_ok=True)
    archive_path = MODELS_DIR / "sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"

    try:
        print(f"[supertonic] Downloading tarball from {SUPERTONIC_TAR_URL} ...")
        urllib.request.urlretrieve(SUPERTONIC_TAR_URL, archive_path)
        print("[supertonic] Extracting tar.bz2 archive ...")
        with tarfile.open(archive_path, "r:bz2") as tar:
            tar.extractall(path=MODELS_DIR, filter="data")
        extracted_dir = MODELS_DIR / "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
        if extracted_dir.exists():
            for item in extracted_dir.iterdir():
                target = SUPERTONIC_DIR / item.name
                if target.exists():
                    if target.is_dir():
                        shutil.rmtree(target)
                    else:
                        target.unlink()
                shutil.move(str(item), str(target))
            extracted_dir.rmdir()
    except Exception as exc:
        print(f"[supertonic] GitHub tarball download failed ({exc}); falling back to HF mirror {SUPERTONIC_HF_REPO} ...")
        snapshot_download(
            repo_id=SUPERTONIC_HF_REPO,
            local_dir=str(SUPERTONIC_DIR),
        )
    finally:
        if archive_path.exists():
            archive_path.unlink()

    missing = [f for f in SUPERTONIC_REQUIRED_FILES if not (SUPERTONIC_DIR / f).exists()]
    if missing:
        raise RuntimeError(f"Supertonic download incomplete; missing files: {missing}")

    print(f"[supertonic] Ready at {SUPERTONIC_DIR}")
    return SUPERTONIC_DIR


def inspect_pocket_onnx_repo() -> str:
    """Checks whether MaTsaou/pocket-tts-greek-onnx matches sherpa-onnx INT8 Pocket schema."""
    api = HfApi()
    try:
        files = set(api.list_repo_files(POCKET_ONNX_REPO))
        sherpa_required = {"lm_flow.int8.onnx", "lm_main.int8.onnx", "vocab.json", "token_scores.json"}
        if sherpa_required.issubset(files):
            note = f"{POCKET_ONNX_REPO} has sherpa-onnx INT8 weights."
        else:
            note = (
                f"Checked {POCKET_ONNX_REPO}: ships custom FP32 ONNX graphs "
                f"({sorted(f for f in files if f.endswith('.onnx'))}) without sherpa-onnx "
                f"OfflineTtsPocketModelConfig INT8/vocab_json files; using official pocket-tts CPU runtime "
                f"with {POCKET_HF_REPO}/greek.yaml."
            )
    except Exception as exc:
        note = f"Could not inspect {POCKET_ONNX_REPO} ({exc}); using official pocket-tts CPU runtime."
    print(f"[pocket] {note}")
    return note


def download_pocket_greek() -> Path:
    """Downloads myned-ai/pocket-tts-greek model weights, tokenizer, yaml, and curated voices."""
    inspect_pocket_onnx_repo()
    POCKET_DIR.mkdir(parents=True, exist_ok=True)

    snapshot_download(
        repo_id=POCKET_HF_REPO,
        local_dir=str(POCKET_DIR),
        allow_patterns=[
            "greek.yaml",
            "model.safetensors",
            "tokenizer.model",
            "README.md",
            "voices/*",
        ],
    )

    voices_json_path = POCKET_DIR / "voices" / "voices.json"
    if voices_json_path.exists():
        voices = json.loads(voices_json_path.read_text(encoding="utf-8"))
        print(f"[pocket] Found {len(voices)} curated Greek voices in {POCKET_HF_REPO}/voices/:")
        for v in voices:
            print(f"  - {v['name']:10s} ({v.get('seconds', '?')}s): {v['description']}")

    # Generate an offline local YAML copy referencing downloaded local files for 100% offline benchmarking
    upstream_yaml = (POCKET_DIR / "greek.yaml").read_text(encoding="utf-8")
    local_weights = (POCKET_DIR / "model.safetensors").resolve().as_posix()
    local_tokenizer = (POCKET_DIR / "tokenizer.model").resolve().as_posix()
    local_yaml = (
        upstream_yaml
        .replace("hf://myned-ai/pocket-tts-greek/model.safetensors", local_weights)
        .replace("hf://myned-ai/pocket-tts-greek/tokenizer.model", local_tokenizer)
    )
    (POCKET_DIR / "greek_local.yaml").write_text(local_yaml, encoding="utf-8")

    selected_names = [v for v, _ in SELECTED_POCKET_VOICES]
    for voice_id in selected_names:
        wav_file = POCKET_DIR / "voices" / f"{voice_id}.wav"
        if not wav_file.exists():
            hf_hub_download(POCKET_HF_REPO, f"voices/{voice_id}.wav", local_dir=str(POCKET_DIR))

    print(f"[pocket] Ready at {POCKET_DIR} (selected 2F + 2M: {', '.join(selected_names)})")
    return POCKET_DIR


def main() -> None:
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    download_supertonic()
    download_pocket_greek()
    print("\nAll TTS evaluation models downloaded successfully.")


if __name__ == "__main__":
    main()
