# Pocket TTS Greek (6L) — `sherpa-onnx` 2.0.3 INT8 Export & CPU Benchmark

Reproducible export pipeline converting `myned-ai/pocket-tts-greek` (6-layer student model) into an INT8 ONNX bundle compatible with `sherpa-onnx` 2.0.3 `OfflineTtsPocketModelConfig`, plus a CPU benchmark and side-by-side A/B listening page.

> **Git Hygiene:** Exported `.onnx` graphs, checkpoints, `artifacts/`, and generated WAVs are gitignored and must never be committed.

---

## Exported Bundle Layout

- `lm_flow.int8.onnx` — Flow-matching network (dynamically quantized `QUInt8`)
- `lm_main.int8.onnx` — 6-layer causal FlowLM transformer backbone with fixed-capacity KV cache (dynamically quantized `QUInt8`)
- `decoder.int8.onnx` — Streaming Mimi decoder with sliding-window attention (`context=250`) and `emb_std`/`emb_mean` denormalization (dynamically quantized `QUInt8`)
- `encoder.onnx` — Mimi audio encoder + speaker projection + `bos_before_voice` prefix (kept `FP32`)
- `text_conditioner.onnx` — SentencePiece token embedding lookup (kept `FP32`)
- `vocab.json` & `token_scores.json` — Converted from Greek `tokenizer.model` for `sherpa-onnx` C++ tokenizer
- `voices/*.wav` — Curated Greek reference WAVs verified at 24 kHz mono 16-bit PCM
- `manifest.json` — Exact per-file byte sizes and SHA-256 hashes (ready for plain per-file HTTPS downloads on Android)

---

## Usage (Windows & Linux/Omarchy)

Assuming `tools/tts-eval/.venv` is created per `tools/tts-eval/README.md`:

```bash
# Install ONNX export & quantization dependencies into the shared eval venv
uv pip install --python tools/tts-eval/.venv/bin/python -r tools/tts-eval/pocket-export/requirements-export.txt
# (Windows: tools\tts-eval\.venv\Scripts\python.exe)

# 1. Export FP32 graphs, verify numerical accuracy, quantize to INT8, convert tokenizer, and generate manifest.json
tools/tts-eval/.venv/bin/python tools/tts-eval/pocket-export/export_pocket_greek_int8.py

# 2. Benchmark strictly via sherpa-onnx 2.0.3 OfflineTtsPocketModelConfig and generate A/B listen_pocket_int8.html
tools/tts-eval/.venv/bin/python tools/tts-eval/pocket-export/bench_pocket_int8.py --threads 4
```

Outputs are written to:
- `tools/tts-eval/pocket-export/artifacts/sherpa-onnx-pocket-tts-greek-int8/`
- `tools/tts-eval/output/pocket_int8_results.json`
- `tools/tts-eval/output/listen_pocket_int8.html`

---

## Attribution & License (CC BY 4.0)

- **Greek Fine-Tune & Curated Voices:** `myned-ai/pocket-tts-greek` (Creative Commons Attribution 4.0 International — **CC BY 4.0**).
- **Base Architecture:** Kyutai Labs Pocket TTS (`kyutai/pocket-tts`).
- **ONNX Runtime Integration:** Graph layout follows `k2-fsa/sherpa-onnx` `OfflineTtsPocketModelConfig` (`sherpa-onnx` 2.0.3).
