"""Supertonic 3 INT8 CPU evaluator using sherpa-onnx OfflineTts."""

from __future__ import annotations

import time
from pathlib import Path

import sherpa_onnx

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

# sherpa-onnx voice.bin packs styles in sorted order: sid 0..4 = F1..F5, sid 5..9 = M1..M5
SUPERTONIC_VOICES: list[tuple[int, VoiceSpec]] = [
    (0, VoiceSpec("f1", "Supertonic F1", "female", "Built-in preset F1 (sid=0)")),
    (1, VoiceSpec("f2", "Supertonic F2", "female", "Built-in preset F2 (sid=1)")),
    (5, VoiceSpec("m1", "Supertonic M1", "male", "Built-in preset M1 (sid=5)")),
    (6, VoiceSpec("m2", "Supertonic M2", "male", "Built-in preset M2 (sid=6)")),
]


def run_supertonic_eval(
    model_dir: Path,
    phrases: list[PhraseItem],
    wav_root: Path,
    num_threads: int = 4,
    num_steps: int = 5,
) -> EngineReport:
    """Benchmarks Supertonic 3 INT8 on CPU across 2 female and 2 male built-in voices."""
    if not model_dir.exists():
        raise FileNotFoundError(f"Supertonic model dir missing: {model_dir}. Run download_models.py first.")

    model_disk_mb = compute_dir_size_mb(model_dir)
    max_rss = current_rss_bytes()

    config = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(
            supertonic=sherpa_onnx.OfflineTtsSupertonicModelConfig(
                duration_predictor=str(model_dir / "duration_predictor.int8.onnx"),
                text_encoder=str(model_dir / "text_encoder.int8.onnx"),
                vector_estimator=str(model_dir / "vector_estimator.int8.onnx"),
                vocoder=str(model_dir / "vocoder.int8.onnx"),
                tts_json=str(model_dir / "tts.json"),
                unicode_indexer=str(model_dir / "unicode_indexer.bin"),
                voice_style=str(model_dir / "voice.bin"),
            ),
            num_threads=num_threads,
            provider="cpu",
            debug=False,
        )
    )

    t_load_start = time.perf_counter()
    tts = sherpa_onnx.OfflineTts(config)
    cold_start_ms = round((time.perf_counter() - t_load_start) * 1000.0, 2)
    max_rss = max(max_rss, current_rss_bytes())

    sample_rate = int(tts.sample_rate)
    num_speakers = int(tts.num_speakers)
    out_dir = wav_root / "supertonic"
    out_dir.mkdir(parents=True, exist_ok=True)

    utterances: list[UtteranceResult] = []
    selected_voices_meta: list[dict[str, object]] = []

    for sid, voice in SUPERTONIC_VOICES:
        if num_speakers > 0 and sid >= num_speakers:
            raise ValueError(f"Speaker id {sid} out of range (num_speakers={num_speakers})")
        selected_voices_meta.append(
            {
                "voice_id": voice.voice_id,
                "display_name": voice.display_name,
                "gender": voice.gender,
                "sid": sid,
                "description": voice.description,
            }
        )

        for phrase in phrases:
            gen_cfg = sherpa_onnx.GenerationConfig()
            gen_cfg.sid = sid
            gen_cfg.speed = 1.0
            gen_cfg.num_steps = num_steps
            gen_cfg.extra = {"lang": "el"}

            t0 = time.perf_counter()
            audio = tts.generate(phrase.text, gen_cfg)
            latency_ms = round((time.perf_counter() - t0) * 1000.0, 2)
            max_rss = max(max_rss, current_rss_bytes())

            wav_name = f"supertonic_{voice.voice_id}_{phrase.id}.wav"
            wav_path = out_dir / wav_name
            duration_ms = normalize_and_save_wav(audio.samples, int(audio.sample_rate), wav_path)
            rtf = round(latency_ms / duration_ms, 4) if duration_ms > 0 else 0.0

            utterances.append(
                UtteranceResult(
                    engine_id="supertonic",
                    voice_id=voice.voice_id,
                    voice_name=voice.display_name,
                    gender=voice.gender,
                    phrase_id=phrase.id,
                    phrase_text=phrase.text,
                    latency_ms=latency_ms,
                    audio_duration_ms=duration_ms,
                    rtf=rtf,
                    sample_rate=int(audio.sample_rate),
                    wav_rel_path=f"wav/supertonic/{wav_name}",
                )
            )
            print(
                f"[supertonic] {voice.voice_id} | {phrase.id} ({phrase.text}): "
                f"{latency_ms:.1f} ms / {duration_ms:.1f} ms (RTF {rtf:.3f})"
            )

    peak_rss_mb = measure_peak_rss_mb(max_rss)
    return EngineReport(
        engine_id="supertonic",
        engine_name="Supertonic 3 INT8",
        runtime=f"sherpa-onnx {sherpa_onnx.__version__} (ONNX Runtime CPU)",
        num_threads=num_threads,
        sample_rate=sample_rate,
        model_disk_mb=model_disk_mb,
        cold_start_ms=cold_start_ms,
        voice_prep_ms=0.0,
        peak_rss_mb=peak_rss_mb,
        voices=selected_voices_meta,
        summary=summarize_utterances(utterances),
        utterances=[u.to_dict() for u in utterances],
        notes=f"num_speakers={num_speakers}, num_steps={num_steps}, lang=el, INT8 quantized ONNX.",
    )
