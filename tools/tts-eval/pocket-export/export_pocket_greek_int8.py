"""Exports myned-ai/pocket-tts-greek (6L) into sherpa-onnx 2.0.3 mixed or full-INT8 bundles."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")

import numpy as np
import onnx
import sentencepiece as spm
import soundfile as sf
import torch
from huggingface_hub import snapshot_download
from onnxruntime.quantization import QuantType, quantize_dynamic
from pocket_tts import TTSModel
from scipy.signal import resample_poly

from onnx_wrappers import (
    OnnxLmFlow,
    OnnxLmMain,
    OnnxMimiDecoder,
    OnnxMimiEncoder,
    OnnxTextConditioner,
)
from verify_export import verify_fp32_graphs

EXPORT_DIR = Path(__file__).resolve().parent
EVAL_ROOT = EXPORT_DIR.parent
SOURCE_MODEL_DIR = EVAL_ROOT / "models" / "pocket-tts-greek"
ARTIFACTS_DIR = EXPORT_DIR / "artifacts"
FP32_STAGE_DIR = ARTIFACTS_DIR / "fp32_stage"
FULL_INT8_BUNDLE_DIR = ARTIFACTS_DIR / "sherpa-onnx-pocket-tts-greek-int8"
MIXED_BUNDLE_DIR = EXPORT_DIR / "artifacts-mixed"

POCKET_HF_REPO = "myned-ai/pocket-tts-greek"
TARGET_SAMPLE_RATE = 24_000
LM_MAX_SEQ_LEN = 1000
MIMI_CTX = 250


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def ensure_source_model() -> Path:
    """Ensures myned-ai/pocket-tts-greek weights, tokenizer, yaml, and voices exist locally."""
    required = ["greek.yaml", "model.safetensors", "tokenizer.model", "voices/voices.json"]
    if not all((SOURCE_MODEL_DIR / rel).exists() for rel in required):
        SOURCE_MODEL_DIR.mkdir(parents=True, exist_ok=True)
        print(f"[source] Downloading {POCKET_HF_REPO} into {SOURCE_MODEL_DIR} ...")
        snapshot_download(
            repo_id=POCKET_HF_REPO,
            local_dir=str(SOURCE_MODEL_DIR),
            allow_patterns=["greek.yaml", "model.safetensors", "tokenizer.model", "README.md", "voices/*"],
        )

    local_yaml = SOURCE_MODEL_DIR / "greek_local.yaml"
    upstream_yaml = (SOURCE_MODEL_DIR / "greek.yaml").read_text(encoding="utf-8")
    rewritten = (
        upstream_yaml
        .replace("hf://myned-ai/pocket-tts-greek/model.safetensors", (SOURCE_MODEL_DIR / "model.safetensors").resolve().as_posix())
        .replace("hf://myned-ai/pocket-tts-greek/tokenizer.model", (SOURCE_MODEL_DIR / "tokenizer.model").resolve().as_posix())
    )
    local_yaml.write_text(rewritten, encoding="utf-8")
    return SOURCE_MODEL_DIR


def convert_tokenizer(tokenizer_model: Path, out_dir: Path) -> None:
    """Converts SentencePiece tokenizer.model to sherpa-onnx vocab.json and token_scores.json."""
    sp = spm.SentencePieceProcessor(model_file=str(tokenizer_model))
    token2id: dict[str, int] = {}
    token2score: dict[str, float] = {}
    for i in range(sp.get_piece_size()):
        tok = sp.id_to_piece(i)
        token2id[tok] = i
        token2score[tok] = float(sp.get_score(i))

    (out_dir / "vocab.json").write_text(json.dumps(token2id, indent=2, ensure_ascii=False), encoding="utf-8")
    (out_dir / "token_scores.json").write_text(json.dumps(token2score, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"[tokenizer] Exported {len(token2id)} pieces -> vocab.json & token_scores.json")


def prepare_reference_voices(src_voices_dir: Path, dst_voices_dir: Path) -> list[Path]:
    """Copies/verifies all curated Greek reference WAVs as 24 kHz mono 16-bit PCM."""
    dst_voices_dir.mkdir(parents=True, exist_ok=True)
    exported: list[Path] = []
    for wav_path in sorted(src_voices_dir.glob("*.wav")):
        audio, sr = sf.read(wav_path, dtype="float32")
        if audio.ndim > 1:
            audio = audio.mean(axis=-1)
        if sr != TARGET_SAMPLE_RATE:
            gcd = int(np.gcd(sr, TARGET_SAMPLE_RATE))
            audio = resample_poly(audio, TARGET_SAMPLE_RATE // gcd, sr // gcd).astype(np.float32)
        out_wav = dst_voices_dir / wav_path.name
        sf.write(str(out_wav), np.clip(audio, -1.0, 1.0), TARGET_SAMPLE_RATE, subtype="PCM_16")
        exported.append(out_wav)
    voices_json = src_voices_dir / "voices.json"
    if voices_json.exists():
        shutil.copy2(voices_json, dst_voices_dir / "voices.json")
    print(f"[voices] Verified {len(exported)} curated Greek reference WAVs (24 kHz mono PCM_16)")
    return exported


def _export_onnx(
    module: torch.nn.Module,
    args: tuple[Any, ...],
    out_path: Path,
    input_names: list[str],
    output_names: list[str],
    dynamic_axes: dict[str, dict[int, str]],
) -> None:
    module.eval()
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with torch.no_grad():
        torch.onnx.export(
            module,
            args,
            str(out_path),
            export_params=True,
            opset_version=17,
            do_constant_folding=True,
            input_names=input_names,
            output_names=output_names,
            dynamic_axes=dynamic_axes,
            dynamo=False,
        )
    # Consolidate into a single self-contained ONNX file (no external .data sidecar)
    model_proto = onnx.load(str(out_path), load_external_data=True)
    onnx.save_model(model_proto, str(out_path), save_as_external_data=False)
    sidecar = Path(f"{out_path}.data")
    if sidecar.exists():
        sidecar.unlink()
    print(f"[export] Wrote {out_path.name} ({out_path.stat().st_size / (1024 * 1024):.2f} MB)")


def _make_mimi_decoder_dummy_states(tts_model: TTSModel) -> tuple[list[str], list[str], list[torch.Tensor]]:
    in_names: list[str] = []
    out_names: list[str] = []
    tensors: list[torch.Tensor] = []

    def add(name: str, tensor: torch.Tensor) -> None:
        in_names.append(f"in_{name}")
        out_names.append(f"out_{name}")
        tensors.append(tensor)

    # 1. Upsample convtr partial (1, 512, 16)
    up_pt = tts_model.mimi.upsample.convtr._kernel_size - tts_model.mimi.upsample.convtr._stride
    add("upsample_partial", torch.zeros(1, 512, up_pt, dtype=torch.float32))

    # 2. Decoder transformer offset + 2 layers sliding KV caches
    add("tr_offset", torch.zeros(1, dtype=torch.long))
    for i, layer in enumerate(tts_model.mimi.decoder_transformer.transformer.layers):
        h = int(layer.self_attn.num_heads)
        d = int(layer.self_attn.dim_per_head)
        add(f"tr_k_{i}", torch.zeros(1, MIMI_CTX, h, d, dtype=torch.float32))
        add(f"tr_v_{i}", torch.zeros(1, MIMI_CTX, h, d, dtype=torch.float32))

    # 3. SEANetDecoder conv & convtr states in exact traversal order
    for idx, layer in enumerate(tts_model.mimi.decoder.model):
        if hasattr(layer, "conv"):
            tp = layer._effective_kernel_size - layer._stride
            if tp > 0:
                add(f"dec_{idx}_prev", torch.zeros(1, layer.conv.in_channels, tp, dtype=torch.float32))
        elif hasattr(layer, "convtr"):
            pt = layer._kernel_size - layer._stride
            add(f"dec_{idx}_part", torch.zeros(1, layer.convtr.out_channels, pt, dtype=torch.float32))
        elif hasattr(layer, "block"):
            for sidx, sub in enumerate(layer.block):
                if hasattr(sub, "conv"):
                    tp = sub._effective_kernel_size - sub._stride
                    if tp > 0:
                        add(
                            f"dec_{idx}_b{sidx}_prev",
                            torch.zeros(1, sub.conv.in_channels, tp, dtype=torch.float32),
                        )
    return in_names, out_names, tensors


def finalize_bundle_weights(mode: str, bundle_dir: Path) -> None:
    """Quantizes selected ONNX graphs to INT8 and copies any FP32-retained graphs into bundle_dir."""
    quant_stems = ("lm_main",) if mode == "mixed" else ("lm_flow", "lm_main", "decoder")
    fp32_stems = ("lm_flow", "decoder") if mode == "mixed" else ()

    for stem in quant_stems:
        src = FP32_STAGE_DIR / f"{stem}.onnx"
        dst = bundle_dir / f"{stem}.int8.onnx"
        print(f"[quantize] {src.name} -> {dst.name} ...")
        quantize_dynamic(
            model_input=str(src),
            model_output=str(dst),
            weight_type=QuantType.QUInt8,
        )
        print(
            f"[quantize] {dst.name}: "
            f"{src.stat().st_size / (1024 * 1024):.2f} MB -> {dst.stat().st_size / (1024 * 1024):.2f} MB"
        )

    for stem in fp32_stems:
        src = FP32_STAGE_DIR / f"{stem}.onnx"
        dst = bundle_dir / f"{stem}.onnx"
        shutil.copy2(src, dst)
        print(f"[keep-fp32] Copied {dst.name} ({dst.stat().st_size / (1024 * 1024):.2f} MB)")


def write_bundle_manifest(bundle_dir: Path, mode: str) -> Path:
    """Writes manifest.json listing every release artifact with exact byte sizes and SHA-256."""
    files_meta: list[dict[str, Any]] = []
    total_bytes = 0
    for path in sorted(bundle_dir.rglob("*")):
        if not path.is_file() or path.name == "manifest.json":
            continue
        rel = path.relative_to(bundle_dir).as_posix()
        size = path.stat().st_size
        total_bytes += size
        files_meta.append(
            {
                "path": rel,
                "bytes": size,
                "mb": round(size / (1024 * 1024), 3),
                "sha256": sha256_file(path),
            }
        )

    bundle_id = (
        "sherpa-onnx-pocket-tts-greek-mixed" if mode == "mixed" else "sherpa-onnx-pocket-tts-greek-int8"
    )
    manifest = {
        "bundle_id": bundle_id,
        "precision_mode": mode,
        "source_repo": POCKET_HF_REPO,
        "license": "CC-BY-4.0",
        "sherpa_onnx_target": "2.0.3",
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sample_rate": TARGET_SAMPLE_RATE,
        "recommended_generation_config": {
            "num_steps": 1,
            "temperature": 0.3,
            "frames_after_eos": 3,
        },
        "total_bytes": total_bytes,
        "total_mb": round(total_bytes / (1024 * 1024), 2),
        "files": files_meta,
    }
    manifest_path = bundle_dir / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"[manifest] Wrote {manifest_path} (total {manifest['total_mb']:.2f} MB across {len(files_meta)} files)")
    return manifest_path


def main() -> None:
    parser = argparse.ArgumentParser(description="Export Pocket TTS Greek (6L) for sherpa-onnx 2.0.3.")
    parser.add_argument(
        "--mode",
        choices=("mixed", "full-int8"),
        default="mixed",
        help="mixed = INT8 lm_main + FP32 decoder/lm_flow/encoder/text_conditioner; full-int8 = INT8 lm_main/lm_flow/decoder.",
    )
    args = parser.parse_args()
    bundle_dir = MIXED_BUNDLE_DIR if args.mode == "mixed" else FULL_INT8_BUNDLE_DIR

    torch.manual_seed(42)
    src_dir = ensure_source_model()
    FP32_STAGE_DIR.mkdir(parents=True, exist_ok=True)
    if bundle_dir.exists():
        shutil.rmtree(bundle_dir)
    bundle_dir.mkdir(parents=True, exist_ok=True)

    print(f"[load] Mode={args.mode} | Loading {src_dir / 'greek_local.yaml'} ...")
    tts_model = TTSModel.load_model(config=src_dir / "greek_local.yaml")
    tts_model.eval()

    # 1. text_conditioner.onnx (kept FP32)
    _export_onnx(
        OnnxTextConditioner(tts_model),
        (torch.tensor([[1, 2, 3, 4]], dtype=torch.long),),
        bundle_dir / "text_conditioner.onnx",
        input_names=["token_ids"],
        output_names=["embeddings"],
        dynamic_axes={"token_ids": {1: "text_len"}, "embeddings": {1: "text_len"}},
    )

    # 2. encoder.onnx (kept FP32; includes bos_before_voice; non-multiple of 1920 traces dynamic pad)
    _export_onnx(
        OnnxMimiEncoder(tts_model),
        (torch.randn(1, 1, TARGET_SAMPLE_RATE + 1000, dtype=torch.float32),),
        bundle_dir / "encoder.onnx",
        input_names=["audio"],
        output_names=["embeddings"],
        dynamic_axes={"audio": {2: "num_samples"}, "embeddings": {1: "num_frames"}},
    )

    # 3. lm_flow.onnx (FP32 stage -> FP32 in mixed, INT8 in full-int8)
    _export_onnx(
        OnnxLmFlow(tts_model),
        (
            torch.randn(1, 1024, dtype=torch.float32),
            torch.zeros(1, 1, dtype=torch.float32),
            torch.ones(1, 1, dtype=torch.float32),
            torch.randn(1, 32, dtype=torch.float32),
        ),
        FP32_STAGE_DIR / "lm_flow.onnx",
        input_names=["c", "s", "t", "x"],
        output_names=["flow_dir"],
        dynamic_axes={},
    )

    # 4. lm_main.onnx (FP32 stage -> INT8 in both modes)
    lm_main = OnnxLmMain(tts_model, max_len=LM_MAX_SEQ_LEN)
    lm_in_names = ["sequence", "text_embeddings"]
    lm_out_names = ["conditioning", "eos_logit"]
    lm_states: list[torch.Tensor] = []
    for i in range(lm_main.num_layers):
        lm_in_names.extend([f"in_k_{i}", f"in_v_{i}"])
        lm_out_names.extend([f"out_k_{i}", f"out_v_{i}"])
        lm_states.append(torch.zeros(1, LM_MAX_SEQ_LEN, 16, 64, dtype=torch.float32))
        lm_states.append(torch.zeros(1, LM_MAX_SEQ_LEN, 16, 64, dtype=torch.float32))
    lm_in_names.append("in_offset")
    lm_out_names.append("out_offset")
    lm_states.append(torch.zeros(1, dtype=torch.long))

    _export_onnx(
        lm_main,
        (
            torch.randn(1, 1, 32, dtype=torch.float32),
            torch.randn(1, 4, 1024, dtype=torch.float32),
            *lm_states,
        ),
        FP32_STAGE_DIR / "lm_main.onnx",
        input_names=lm_in_names,
        output_names=lm_out_names,
        dynamic_axes={
            "sequence": {1: "seq_len"},
            "text_embeddings": {1: "emb_len"},
        },
    )

    # 5. decoder.onnx (FP32 stage -> FP32 in mixed, INT8 in full-int8)
    dec_in_names, dec_out_names, dec_states = _make_mimi_decoder_dummy_states(tts_model)
    _export_onnx(
        OnnxMimiDecoder(tts_model),
        (torch.randn(1, 15, 32, dtype=torch.float32), *dec_states),
        FP32_STAGE_DIR / "decoder.onnx",
        input_names=["latent", *dec_in_names],
        output_names=["audio", *dec_out_names],
        dynamic_axes={"latent": {1: "num_frames"}, "audio": {2: "num_samples"}},
    )

    verify_fp32_graphs(tts_model, bundle_dir, FP32_STAGE_DIR)
    finalize_bundle_weights(args.mode, bundle_dir)
    convert_tokenizer(src_dir / "tokenizer.model", bundle_dir)
    prepare_reference_voices(src_dir / "voices", bundle_dir / "voices")
    write_bundle_manifest(bundle_dir, args.mode)

    print(f"\nExport complete ({args.mode})! sherpa-onnx bundle ready at: {bundle_dir}")


if __name__ == "__main__":
    main()
