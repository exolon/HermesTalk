# HermesTalk — Offline Greek Multi-Voice TTS CPU Evaluation Harness

Standalone local Python harness for benchmarking offline Greek TTS candidates on CPU before integrating any neural voice runtime into Android:

1. **Supertonic 3 INT8** via `sherpa-onnx` (`OfflineTtsSupertonicModelConfig`, `lang="el"`, 2 female + 2 male built-in presets: `F1`, `F2`, `M1`, `M2`).
2. **Pocket TTS Greek (6-layer)** via `pocket-tts` against `myned-ai/pocket-tts-greek/greek.yaml` (2 female + 2 male built-in curated voices: `Eleni`, `Athina`, `Spyros`, `Kostas`).

> **Git Hygiene:** `.venv/`, `models/`, and `output/` are gitignored. Never commit downloaded ONNX/safetensors weights or generated WAV audio files.

---

## Setup

Use Python **3.12** (recommended for prebuilt CPU wheels).

### Windows (PowerShell)

```powershell
cd tools/tts-eval
uv venv --python 3.12 .venv
# Or: py -3.12 -m venv .venv
uv pip install --python .venv\Scripts\python.exe --index-strategy unsafe-best-match -r requirements.txt
# Or with pip: .\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

### Linux / Omarchy (bash / zsh)

```bash
cd tools/tts-eval
uv venv --python 3.12 .venv
# Or: python3.12 -m venv .venv
uv pip install --python .venv/bin/python --index-strategy unsafe-best-match -r requirements.txt
# Or with pip: ./.venv/bin/python -m pip install -r requirements.txt
```

---

## Run Evaluation

### 1. Download Models (once)

```bash
# Windows
.venv\Scripts\python.exe download_models.py

# Linux / Omarchy
.venv/bin/python download_models.py
```

### 2. Run CPU Benchmarks & Generate Listening Page

```bash
# Windows
.venv\Scripts\python.exe run_eval.py --threads 4

# Linux / Omarchy
.venv/bin/python run_eval.py --threads 4
```

Optional single-engine run: `--engine supertonic` or `--engine pocket`.

### Outputs

- `output/wav/<engine>/*.wav` — Peak-normalized (`-1 dBFS`, 16-bit PCM) WAV files for all 8 phrases × 4 voices per engine.
- `output/results.json` — Model disk size (MB), cold-start time (ms), voice prep time (ms), per-phrase latency/duration/RTF, and isolated subprocess Peak RSS (MB).
- `output/listen.html` — Self-contained offline listening report with summary table and side-by-side `<audio controls>` players.
