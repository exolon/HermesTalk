"""Numerical parity checks comparing exported FP32 ONNX graphs against PyTorch TTSModel."""

from __future__ import annotations

from pathlib import Path
from typing import Any

import numpy as np
import onnxruntime as ort
import torch
from pocket_tts.modules.stateful_module import increment_steps, init_states


def _ort_session(path: Path) -> ort.InferenceSession:
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    return ort.InferenceSession(str(path), opts, providers=["CPUExecutionProvider"])


def _zero_states_for_session(sess: ort.InferenceSession, start_idx: int) -> dict[str, np.ndarray]:
    feeds: dict[str, np.ndarray] = {}
    for inp in sess.get_inputs()[start_idx:]:
        shape = [1 if (not isinstance(d, int) or d < 0) else d for d in inp.shape]
        dtype = np.int64 if inp.type == "tensor(int64)" else np.float32
        feeds[inp.name] = np.zeros(shape, dtype=dtype)
    return feeds


def verify_fp32_graphs(tts_model: Any, bundle_dir: Path, fp32_stage_dir: Path) -> None:
    """Verifies all 5 exported FP32 graphs against live PyTorch TTSModel outputs."""
    # 1. text_conditioner
    tok = torch.tensor([[1, 25, 102, 7]], dtype=torch.long)
    with torch.no_grad():
        pt_text = tts_model.flow_lm.conditioner.embed(tok).numpy()
    ox_text = _ort_session(bundle_dir / "text_conditioner.onnx").run(None, {"token_ids": tok.numpy()})[0]
    diff_tc = float(np.max(np.abs(pt_text - ox_text)))
    print(f"[verify] text_conditioner max_abs_diff = {diff_tc:.2e}")
    assert diff_tc < 1e-4, f"text_conditioner mismatch: {diff_tc}"

    # 2. encoder (non-multiple and exact-multiple of 1920 samples, with bos_before_voice)
    s_enc = _ort_session(bundle_dir / "encoder.onnx")
    for n_samples in (24_000, 48_000, 31_234):
        wav = torch.randn(1, 1, n_samples, dtype=torch.float32) * 0.1
        with torch.no_grad():
            pt_enc = tts_model._encode_audio(wav)
            if tts_model.flow_lm.insert_bos_before_voice:
                pt_enc = torch.cat([tts_model.flow_lm.bos_before_voice, pt_enc], dim=1)
            pt_enc_np = pt_enc.numpy()
        ox_enc = s_enc.run(None, {"audio": wav.numpy()})[0]
        diff_enc = float(np.max(np.abs(pt_enc_np - ox_enc)))
        print(f"[verify] encoder({n_samples:5d})   max_abs_diff = {diff_enc:.2e}, shape={ox_enc.shape}")
        assert diff_enc < 5e-4, f"encoder({n_samples}) mismatch: {diff_enc}"

    # 3. lm_flow
    c = torch.randn(1, 1024)
    s = torch.zeros(1, 1)
    t = torch.ones(1, 1)
    x = torch.randn(1, 32)
    with torch.no_grad():
        pt_flow = tts_model.flow_lm.flow_net(c, s, t, x).numpy()
    ox_flow = _ort_session(fp32_stage_dir / "lm_flow.onnx").run(
        None, {"c": c.numpy(), "s": s.numpy(), "t": t.numpy(), "x": x.numpy()}
    )[0]
    diff_flow = float(np.max(np.abs(pt_flow - ox_flow)))
    print(f"[verify] lm_flow          max_abs_diff = {diff_flow:.2e}")
    assert diff_flow < 1e-4, f"lm_flow mismatch: {diff_flow}"

    # 4. lm_main: 3-stage sherpa-onnx sequence (voice emb -> text emb -> BOS NaN step -> latent step)
    s_lm = _ort_session(fp32_stage_dir / "lm_main.onnx")
    lm_states = _zero_states_for_session(s_lm, 2)
    state_in_names = [inp.name for inp in s_lm.get_inputs()[2:]]

    voice_emb = torch.randn(1, 6, 1024)
    text_emb = torch.randn(1, 4, 1024)
    bos_seq = torch.full((1, 1, 32), float("nan"))
    step1_seq = torch.randn(1, 1, 32)

    with torch.no_grad():
        flm = tts_model.flow_lm
        pt_state = init_states(flm, batch_size=1, sequence_length=1000)

        def pt_step(seq_t: torch.Tensor, emb_t: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
            clean = torch.where(torch.isnan(seq_t), flm.bos_emb, seq_t)
            inp = flm.input_linear(clean)
            x = torch.cat([emb_t, inp], dim=1)
            out = flm.transformer(x, pt_state)
            increment_steps(flm, pt_state, increment=x.shape[1])
            if flm.out_norm:
                out = flm.out_norm(out)
            last = out[:, -1, :]
            return last, flm.out_eos(last)

        pt_step(torch.empty(1, 0, 32), voice_emb)
        pt_step(torch.empty(1, 0, 32), text_emb)
        pt_c0, pt_e0 = pt_step(bos_seq, torch.empty(1, 0, 1024))
        pt_c1, pt_e1 = pt_step(step1_seq, torch.empty(1, 0, 1024))

    def run_lm(seq_t: torch.Tensor, emb_t: torch.Tensor) -> tuple[np.ndarray, np.ndarray]:
        nonlocal lm_states
        outs = s_lm.run(None, {"sequence": seq_t.numpy(), "text_embeddings": emb_t.numpy(), **lm_states})
        lm_states = dict(zip(state_in_names, outs[2:]))
        return outs[0], outs[1]

    run_lm(torch.empty(1, 0, 32), voice_emb)
    run_lm(torch.empty(1, 0, 32), text_emb)
    ox_c0, ox_e0 = run_lm(bos_seq, torch.empty(1, 0, 1024))
    ox_c1, ox_e1 = run_lm(step1_seq, torch.empty(1, 0, 1024))
    diff_lm = max(
        float(np.max(np.abs(pt_c0.numpy() - ox_c0))),
        float(np.max(np.abs(pt_e0.numpy() - ox_e0))),
        float(np.max(np.abs(pt_c1.numpy() - ox_c1))),
        float(np.max(np.abs(pt_e1.numpy() - ox_e1))),
    )
    print(f"[verify] lm_main(4 steps) max_abs_diff = {diff_lm:.2e}")
    assert diff_lm < 5e-4, f"lm_main mismatch: {diff_lm}"

    # 5. decoder: 2 consecutive streaming chunks (15 frames + 7 frames)
    s_dec = _ort_session(fp32_stage_dir / "decoder.onnx")
    dec_states = _zero_states_for_session(s_dec, 1)
    dec_in_names = [inp.name for inp in s_dec.get_inputs()[1:]]

    chunk1 = torch.randn(1, 15, 32)
    chunk2 = torch.randn(1, 7, 32)
    with torch.no_grad():
        mimi_state = init_states(tts_model.mimi, batch_size=1, sequence_length=1000)
        d1 = chunk1 * tts_model.flow_lm.emb_std + tts_model.flow_lm.emb_mean
        d2 = chunk2 * tts_model.flow_lm.emb_std + tts_model.flow_lm.emb_mean
        pt_wav1 = tts_model.mimi.decode_from_latent(d1, mimi_state).numpy()
        increment_steps(tts_model.mimi, mimi_state, increment=16 * chunk1.shape[1])
        pt_wav2 = tts_model.mimi.decode_from_latent(d2, mimi_state).numpy()

    out1 = s_dec.run(None, {"latent": chunk1.numpy(), **dec_states})
    dec_states = dict(zip(dec_in_names, out1[1:]))
    out2 = s_dec.run(None, {"latent": chunk2.numpy(), **dec_states})
    diff_dec = max(
        float(np.max(np.abs(pt_wav1 - out1[0]))),
        float(np.max(np.abs(pt_wav2 - out2[0]))),
    )
    print(f"[verify] decoder(2 chks)  max_abs_diff = {diff_dec:.2e}")
    assert diff_dec < 5e-4, f"decoder mismatch: {diff_dec}"
