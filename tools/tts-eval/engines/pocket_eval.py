"""Pocket TTS Greek CPU evaluator using the official pocket-tts library."""

from __future__ import annotations

import json
import time
from pathlib import Path

import torch
from pocket_tts import TTSModel

from engines.common import (
    EngineReport,
    PhraseItem,
    UtteranceResult,
    VoiceSpec,
    compute_dir_size_mb,
    current_rss_bytes,
    measure_peak_rss_mb,
    normalize_and_save_wav,
    summarize_utterances,
)

# 2 female + 2 male built-in curated Standard Greek voices from myned-ai/pocket-tts-greek/voices/
POCKET_VOICES: list[VoiceSpec] = [
    VoiceSpec("eleni", "Pocket Eleni", "female", "female, young adult, calm and warm"),
    VoiceSpec("athina", "Pocket Athina", "female", "female, young adult, clear and professional"),
    VoiceSpec("spyros", "Pocket Spyros", "male", "male, adult, deep, calm and warm"),
    VoiceSpec("kostas", "Pocket Kostas", "male", "male, young adult, clear and professional"),
]


def _load_voice_descriptions(model_dir: Path) -> dict[str, str]:
    voices_json = model_dir / "voices" / "voices.json"
    if not voices_json.exists():
        return {}
    entries = json.loads(voices_json.read_text(encoding="utf-8"))
    return {entry["name"].lower(): entry.get("description", "") for entry in entries}


def run_pocket_eval(
    model_dir: Path,
    phrases: list[PhraseItem],
    wav_root: Path,
    num_threads: int = 4,
) -> EngineReport:
    """Benchmarks Pocket TTS Greek on CPU across 2 female and 2 male curated voices."""
    if not model_dir.exists():
        raise FileNotFoundError(f"Pocket TTS model dir missing: {model_dir}. Run download_models.py first.")

    torch.set_num_threads(num_threads)
    try:
        torch.set_num_interop_threads(1)
    except RuntimeError:
        pass

    config_path = model_dir / "greek_local.yaml"
    if not config_path.exists():
        config_path = model_dir / "greek.yaml"

    model_disk_mb = compute_dir_size_mb(model_dir, exclude_names={"teacher_24l", "samples"})
    max_rss = current_rss_bytes()

    t_load_start = time.perf_counter()
    model = TTSModel.load_model(config=config_path)
    cold_start_ms = round((time.perf_counter() - t_load_start) * 1000.0, 2)
    max_rss = max(max_rss, current_rss_bytes())

    sample_rate = int(model.sample_rate)
    out_dir = wav_root / "pocket"
    out_dir.mkdir(parents=True, exist_ok=True)
    descriptions = _load_voice_descriptions(model_dir)

    # Pre-encode the 4 built-in voice conditioning states (equivalent to cached voice states in an app)
    t_prep_start = time.perf_counter()
    voice_states: dict[str, object] = {}
    selected_voices_meta: list[dict[str, object]] = []
    for voice in POCKET_VOICES:
        voice_wav = model_dir / "voices" / f"{voice.voice_id}.wav"
        if not voice_wav.exists():
            raise FileNotFoundError(f"Missing curated Greek voice prompt: {voice_wav}")
        voice_states[voice.voice_id] = model.get_state_for_audio_prompt(voice_wav)
        max_rss = max(max_rss, current_rss_bytes())
        selected_voices_meta.append(
            {
                "voice_id": voice.voice_id,
                "display_name": voice.display_name,
                "gender": voice.gender,
                "description": descriptions.get(voice.voice_id, voice.description),
            }
        )
    voice_prep_ms = round((time.perf_counter() - t_prep_start) * 1000.0, 2)

    utterances: list[UtteranceResult] = []
    for voice in POCKET_VOICES:
        state = voice_states[voice.voice_id]
        for phrase in phrases:
            t0 = time.perf_counter()
            audio_tensor = model.generate_audio(state, phrase.text, copy_state=True)
            latency_ms = round((time.perf_counter() - t0) * 1000.0, 2)
            max_rss = max(max_rss, current_rss_bytes())

            wav_name = f"pocket_{voice.voice_id}_{phrase.id}.wav"
            wav_path = out_dir / wav_name
            samples = audio_tensor.detach().cpu().numpy()
            duration_ms = normalize_and_save_wav(samples, sample_rate, wav_path)
            rtf = round(latency_ms / duration_ms, 4) if duration_ms > 0 else 0.0

            utterances.append(
                UtteranceResult(
                    engine_id="pocket",
                    voice_id=voice.voice_id,
                    voice_name=voice.display_name,
                    gender=voice.gender,
                    phrase_id=phrase.id,
                    phrase_text=phrase.text,
                    latency_ms=latency_ms,
                    audio_duration_ms=duration_ms,
                    rtf=rtf,
                    sample_rate=sample_rate,
                    wav_rel_path=f"wav/pocket/{wav_name}",
                )
            )
            print(
                f"[pocket]     {voice.voice_id:6s} | {phrase.id} ({phrase.text}): "
                f"{latency_ms:.1f} ms / {duration_ms:.1f} ms (RTF {rtf:.3f})"
            )

    peak_rss_mb = measure_peak_rss_mb(max_rss)
    return EngineReport(
        engine_id="pocket",
        engine_name="Pocket TTS Greek (6L)",
        runtime=f"pocket-tts (PyTorch {torch.__version__} CPU)",
        num_threads=num_threads,
        sample_rate=sample_rate,
        model_disk_mb=model_disk_mb,
        cold_start_ms=cold_start_ms,
        voice_prep_ms=voice_prep_ms,
        peak_rss_mb=peak_rss_mb,
        voices=selected_voices_meta,
        summary=summarize_utterances(utterances),
        utterances=[u.to_dict() for u in utterances],
        notes=(
            "Official pocket-tts CPU runtime against myned-ai/pocket-tts-greek/greek.yaml "
            "(MaTsaou/pocket-tts-greek-onnx is FP32 custom ONNX, not sherpa-onnx INT8)."
        ),
    )
