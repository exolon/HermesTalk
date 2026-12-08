"""Functional PyTorch->ONNX wrapper modules matching sherpa-onnx 2.0.3 OfflineTtsPocketModelConfig."""

from __future__ import annotations

from typing import Any

import torch
import torch.nn as nn
import torch.nn.functional as F

from onnx_attention import (
    FunctionalLinearAttention,
    FunctionalSlidingAttention,
    FunctionalStatelessAttention,
)


class OnnxTextConditioner(nn.Module):
    def __init__(self, tts_model: Any):
        super().__init__()
        self.embed = tts_model.flow_lm.conditioner.embed

    def forward(self, token_ids: torch.Tensor) -> torch.Tensor:
        return self.embed(token_ids)


class OnnxMimiEncoder(nn.Module):
    """Encodes [1, 1, num_samples] 24kHz audio into FlowLM speaker conditioning embeddings,
    including bos_before_voice when insert_bos_before_voice is enabled in greek.yaml."""

    def __init__(self, tts_model: Any):
        super().__init__()
        self.frame_size = int(tts_model.mimi.frame_size)
        self.encoder_layers = tts_model.mimi.encoder.model
        enc_tr = tts_model.mimi.encoder_transformer
        self.tr_input_proj = enc_tr.input_proj
        self.tr_output_proj = enc_tr.output_projs[0]
        self.tr_layers = nn.ModuleList(
            [
                nn.ModuleDict(
                    {
                        "norm1": layer.norm1,
                        "attn": FunctionalStatelessAttention(layer.self_attn),
                        "ls1": layer.layer_scale_1,
                        "norm2": layer.norm2,
                        "linear1": layer.linear1,
                        "linear2": layer.linear2,
                        "ls2": layer.layer_scale_2,
                    }
                )
                for layer in enc_tr.transformer.layers
            ]
        )
        self.downsample_conv = tts_model.mimi.downsample.conv.conv
        self.downsample_pad = (
            tts_model.mimi.downsample.conv._effective_kernel_size
            - tts_model.mimi.downsample.conv._stride
        )
        self.downsample_pad_mode = str(tts_model.mimi.downsample.conv.pad_mode)
        self.speaker_proj_weight = tts_model.flow_lm.speaker_proj_weight
        self.insert_bos_before_voice = bool(tts_model.flow_lm.insert_bos_before_voice)
        if self.insert_bos_before_voice:
            self.register_buffer("bos_before_voice", tts_model.flow_lm.bos_before_voice.detach().clone())

    def _run_stateless_conv1d(self, module: nn.Module, x: torch.Tensor) -> torch.Tensor:
        tp = module._effective_kernel_size - module._stride
        if tp > 0:
            if getattr(module, "pad_mode", "constant") == "replicate":
                pad = x[..., :1].repeat(1, 1, tp)
                x = torch.cat([pad, x], dim=-1)
            else:
                x = F.pad(x, (tp, 0))
        return module.conv(x)

    def forward(self, audio: torch.Tensor) -> torch.Tensor:
        # Dynamic right-pad to exact multiple of frame_size (1920)
        length = audio.shape[-1]
        rem = length % self.frame_size
        extra = (self.frame_size - rem) % self.frame_size
        pad_zeros = torch.zeros(audio.shape[0], audio.shape[1], extra, dtype=audio.dtype, device=audio.device)
        x = torch.cat([audio, pad_zeros], dim=-1)

        for layer in self.encoder_layers:
            if hasattr(layer, "conv"):
                x = self._run_stateless_conv1d(layer, x)
            elif hasattr(layer, "block"):
                res = x
                h = x
                for sub in layer.block:
                    h = self._run_stateless_conv1d(sub, h) if hasattr(sub, "conv") else sub(h)
                x = res + h
            else:
                x = layer(x)

        # Encoder transformer ([B, C, T] -> [B, T, C])
        z = x.transpose(1, 2)
        if self.tr_input_proj is not None:
            z = self.tr_input_proj(z)
        for blk in self.tr_layers:
            z = z + blk["ls1"](blk["attn"](blk["norm1"](z)))
            z = z + blk["ls2"](blk["linear2"](F.gelu(blk["linear1"](blk["norm2"](z)), approximate="tanh")))
        z = self.tr_output_proj(z).transpose(1, 2)

        if self.downsample_pad > 0:
            if self.downsample_pad_mode == "replicate":
                left_pad = z[..., :1].repeat(1, 1, self.downsample_pad)
                z = torch.cat([left_pad, z], dim=-1)
            else:
                z = F.pad(z, (self.downsample_pad, 0))
        latents = self.downsample_conv(z).transpose(-1, -2)  # [B, T, 32]
        conditioning = F.linear(latents, self.speaker_proj_weight)  # [B, T, 1024]
        if self.insert_bos_before_voice:
            conditioning = torch.cat([self.bos_before_voice, conditioning], dim=1)
        return conditioning


class OnnxLmFlow(nn.Module):
    def __init__(self, tts_model: Any):
        super().__init__()
        self.flow_net = tts_model.flow_lm.flow_net

    def forward(self, c: torch.Tensor, s: torch.Tensor, t: torch.Tensor, x: torch.Tensor) -> torch.Tensor:
        return self.flow_net(c, s, t, x)


class OnnxLmMain(nn.Module):
    """FlowLM autoregressive backbone matching sherpa-onnx RunLmMain(seq, embeddings, *states)."""

    def __init__(self, tts_model: Any, max_len: int = 1000):
        super().__init__()
        flm = tts_model.flow_lm
        self.register_buffer("bos_emb", flm.bos_emb.detach().clone())
        self.input_linear = flm.input_linear
        self.out_norm = flm.out_norm
        self.out_eos = flm.out_eos
        self.num_layers = len(flm.transformer.layers)
        self.layers = nn.ModuleList(
            [
                nn.ModuleDict(
                    {
                        "norm1": layer.norm1,
                        "attn": FunctionalLinearAttention(layer.self_attn, max_len=max_len),
                        "ls1": layer.layer_scale_1,
                        "norm2": layer.norm2,
                        "linear1": layer.linear1,
                        "linear2": layer.linear2,
                        "ls2": layer.layer_scale_2,
                    }
                )
                for layer in flm.transformer.layers
            ]
        )

    def forward(
        self,
        sequence: torch.Tensor,
        text_embeddings: torch.Tensor,
        *states: torch.Tensor,
    ) -> tuple[torch.Tensor, ...]:
        # States layout: [k_0, v_0, ..., k_{L-1}, v_{L-1}, offset]
        seq_clean = torch.where(torch.isnan(sequence), self.bos_emb, sequence)
        seq_emb = self.input_linear(seq_clean)
        x = torch.cat([text_embeddings, seq_emb], dim=1)

        offset = states[-1]
        new_kv_states: list[torch.Tensor] = []
        for i, blk in enumerate(self.layers):
            k_in = states[2 * i]
            v_in = states[2 * i + 1]
            sa_out, k_out, v_out = blk["attn"](blk["norm1"](x), k_in, v_in, offset)
            x = x + blk["ls1"](sa_out)
            x = x + blk["ls2"](blk["linear2"](F.gelu(blk["linear1"](blk["norm2"](x)), approximate="tanh")))
            new_kv_states.append(k_out)
            new_kv_states.append(v_out)

        h = self.out_norm(x)
        last_hidden = h[:, -1, :]  # [1, 1024]
        eos_logit = self.out_eos(last_hidden)  # [1, 1]
        new_offset = offset + x.shape[1]
        return (last_hidden, eos_logit, *new_kv_states, new_offset)


class OnnxMimiDecoder(nn.Module):
    """Streaming Mimi decoder matching sherpa-onnx RunMimiDecoder(latent, *states).
    Applies emb_std / emb_mean denormalization before quantizer -> upsample -> transformer -> SEANet."""

    def __init__(self, tts_model: Any):
        super().__init__()
        self.register_buffer("emb_mean", tts_model.flow_lm.emb_mean.detach().clone())
        self.register_buffer("emb_std", tts_model.flow_lm.emb_std.detach().clone())
        self.quantizer = tts_model.mimi.quantizer
        self.upsample_convtr = tts_model.mimi.upsample.convtr.convtr
        self.upsample_pt = (
            tts_model.mimi.upsample.convtr._kernel_size - tts_model.mimi.upsample.convtr._stride
        )

        dec_tr = tts_model.mimi.decoder_transformer
        self.tr_input_proj = dec_tr.input_proj
        self.tr_output_proj = dec_tr.output_projs[0]
        self.tr_layers = nn.ModuleList(
            [
                nn.ModuleDict(
                    {
                        "norm1": layer.norm1,
                        "attn": FunctionalSlidingAttention(layer.self_attn),
                        "ls1": layer.layer_scale_1,
                        "norm2": layer.norm2,
                        "linear1": layer.linear1,
                        "linear2": layer.linear2,
                        "ls2": layer.layer_scale_2,
                    }
                )
                for layer in dec_tr.transformer.layers
            ]
        )
        self.seanet_layers = tts_model.mimi.decoder.model

    def _run_convtr(
        self, convtr: nn.ConvTranspose1d, pt: int, x: torch.Tensor, partial: torch.Tensor
    ) -> tuple[torch.Tensor, torch.Tensor]:
        y = convtr(x)
        head = y[..., :pt] + partial
        middle = y[..., pt:-pt]
        out = torch.cat([head, middle], dim=-1)
        new_partial = y[..., -pt:]
        if convtr.bias is not None:
            new_partial = new_partial - convtr.bias.view(1, -1, 1)
        return out, new_partial

    def _run_conv1d(
        self, conv: nn.Conv1d, tp: int, x: torch.Tensor, prev: torch.Tensor
    ) -> tuple[torch.Tensor, torch.Tensor]:
        x_cat = torch.cat([prev, x], dim=-1)
        y = conv(x_cat)
        new_prev = x_cat[..., -tp:]
        return y, new_prev

    def forward(self, latent: torch.Tensor, *states: torch.Tensor) -> tuple[torch.Tensor, ...]:
        # Denormalize FlowLM latent [1, T, 32] -> [1, 32, T]
        x = (latent * self.emb_std + self.emb_mean).transpose(-1, -2)
        x = self.quantizer(x)

        idx = 0
        new_states: list[torch.Tensor] = []

        # 1. Upsample ConvTranspose1d (k=32, s=16, pt=16)
        x, s_up = self._run_convtr(self.upsample_convtr, self.upsample_pt, x, states[idx])
        idx += 1
        new_states.append(s_up)

        # 2. Decoder transformer (2 layers, sliding window context=250) + offset
        z = x.transpose(1, 2)
        if self.tr_input_proj is not None:
            z = self.tr_input_proj(z)
        offset = states[idx]
        idx += 1
        tr_new_kv: list[torch.Tensor] = []
        for blk in self.tr_layers:
            k_in = states[idx]
            v_in = states[idx + 1]
            idx += 2
            sa_out, k_out, v_out = blk["attn"](blk["norm1"](z), k_in, v_in, offset)
            z = z + blk["ls1"](sa_out)
            z = z + blk["ls2"](blk["linear2"](F.gelu(blk["linear1"](blk["norm2"](z)), approximate="tanh")))
            tr_new_kv.append(k_out)
            tr_new_kv.append(v_out)
        new_offset = offset + z.shape[1]
        new_states.append(new_offset)
        new_states.extend(tr_new_kv)
        x = self.tr_output_proj(z).transpose(1, 2)

        # 3. SEANetDecoder layers
        for layer in self.seanet_layers:
            if hasattr(layer, "conv"):
                tp = layer._effective_kernel_size - layer._stride
                if tp > 0:
                    x, s_prev = self._run_conv1d(layer.conv, tp, x, states[idx])
                    idx += 1
                    new_states.append(s_prev)
                else:
                    x = layer.conv(x)
            elif hasattr(layer, "convtr"):
                pt = layer._kernel_size - layer._stride
                x, s_part = self._run_convtr(layer.convtr, pt, x, states[idx])
                idx += 1
                new_states.append(s_part)
            elif hasattr(layer, "block"):
                res = x
                h = x
                for sub in layer.block:
                    if hasattr(sub, "conv"):
                        tp = sub._effective_kernel_size - sub._stride
                        if tp > 0:
                            h, s_prev = self._run_conv1d(sub.conv, tp, h, states[idx])
                            idx += 1
                            new_states.append(s_prev)
                        else:
                            h = sub.conv(h)
                    else:
                        h = sub(h)
                x = res + h
            else:
                x = layer(x)

        # Output shape [1, 1, N_samples] -> matches sherpa-onnx GetShape().back()
        return (x, *new_states)
