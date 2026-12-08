# Pocket TTS Greek (6L) — `sherpa-onnx` 2.0.3 Export & CPU Benchmark

Reproducible export pipeline converting `myned-ai/pocket-tts-greek` (6-layer student model) into ONNX bundles compatible with `sherpa-onnx` 2.0.3 `OfflineTtsPocketModelConfig`, plus a CPU benchmark and 4-way A/B listening report.

> **Git Hygiene:** Exported `.onnx` graphs, checkpoints, `artifacts/`, `artifacts-mixed/`, and generated WAVs are gitignored and must never be committed.

---

## Export Modes

- **`--mode mixed` (default, recommended for clean audio):**
  - `lm_main.int8.onnx` — 6-layer causal FlowLM transformer backbone (`QUInt8` dynamic INT8)
  - `lm_flow.onnx` — Flow-matching network (kept `FP32` to avoid latent quantization noise)
  - `decoder.onnx` — Streaming Mimi decoder (`context=250`, kept `FP32` to avoid waveform hiss)
  - `encoder.onnx` — Mimi audio encoder + speaker projection + `bos_before_voice` prefix (`FP32`)
  - `text_conditioner.onnx` — SentencePiece token embedding lookup (`FP32`)
  - Output: `tools/tts-eval/pocket-export/artifacts-mixed/`
- **`--mode full-int8`:**
  - Dynamically quantizes `lm_main.int8.onnx`, `lm_flow.int8.onnx`, and `decoder.int8.onnx` to `QUInt8`, keeping `encoder.onnx` and `text_conditioner.onnx` in `FP32`.
  - Output: `tools/tts-eval/pocket-export/artifacts/sherpa-onnx-pocket-tts-greek-int8/`

Both bundles include `vocab.json`, `token_scores.json`, curated 24 kHz mono PCM_16 `voices/*.wav`, and `manifest.json` with exact byte sizes and SHA-256 hashes.

---

## Usage (Windows & Linux/Omarchy)

Assuming `tools/tts-eval/.venv` is created per `tools/tts-eval/README.md`:

```bash
# Install ONNX export & quantization dependencies into the shared eval venv
uv pip install --python tools/tts-eval/.venv/bin/python -r tools/tts-eval/pocket-export/requirements-export.txt
# (Windows: tools\tts-eval\.venv\Scripts\python.exe)

# 1. Export mixed-precision bundle (default) or --mode full-int8
tools/tts-eval/.venv/bin/python tools/tts-eval/pocket-export/export_pocket_greek_int8.py --mode mixed

# 2. Benchmark strictly via sherpa-onnx 2.0.3 and generate 4-way A/B listen_pocket_int8.html
tools/tts-eval/.venv/bin/python tools/tts-eval/pocket-export/bench_pocket_int8.py --mode mixed --threads 4
```

Outputs are written to:
- `tools/tts-eval/pocket-export/artifacts-mixed/` (mixed mode) or `artifacts/sherpa-onnx-pocket-tts-greek-int8/` (full-int8 mode)
- `tools/tts-eval/output/pocket_mixed_results.json` / `pocket_int8_results.json`
- `tools/tts-eval/output/listen_pocket_int8.html`

---

## Attribution & License (CC BY 4.0)

- **Greek Fine-Tune & Curated Voices:** `myned-ai/pocket-tts-greek` (Creative Commons Attribution 4.0 International — **CC BY 4.0**).
- **Base Architecture:** Kyutai Labs Pocket TTS (`kyutai/pocket-tts`).
- **ONNX Runtime Integration:** Graph layout follows `k2-fsa/sherpa-onnx` `OfflineTtsPocketModelConfig` (`sherpa-onnx` 2.0.3).
