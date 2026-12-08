"""ONNX-safe RoPE and causal attention modules for Pocket TTS export."""

from __future__ import annotations

import math

import torch
import torch.nn as nn


@torch.jit.script
def _chunked_sliding_attn(
    q_h: torch.Tensor,
    k_h: torch.Tensor,
    v_h: torch.Tensor,
    context: int,
    scale: float,
) -> torch.Tensor:
    """Memory-efficient O(T * context) causal sliding-window attention exported as ONNX Loop."""
    b, h, t, d = q_h.shape
    out_chunks: list[torch.Tensor] = []
    pos_all = torch.arange(t, device=q_h.device, dtype=torch.long)
    start = 0
    while start < t:
        end = start + context
        if end > t:
            end = t
        k_start = start - context + 1
        if k_start < 0:
            k_start = 0
        q_c = q_h[:, :, start:end, :]
        k_c = k_h[:, :, k_start:end, :]
        v_c = v_h[:, :, k_start:end, :]
        scores = torch.matmul(q_c, k_c.transpose(-2, -1)) * scale
        pq = pos_all[start:end].view(1, 1, end - start, 1)
        pk = pos_all[k_start:end].view(1, 1, 1, end - k_start)
        delta = pq - pk
        mask = (delta >= 0) & (delta < context)
        scores = scores.masked_fill(~mask, -1e9)
        attn = torch.softmax(scores, dim=-1)
        out_chunks.append(torch.matmul(attn, v_c))
        start = end
    return torch.cat(out_chunks, dim=2)


def apply_rope_onnx(
    q: torch.Tensor,
    k: torch.Tensor,
    offset: torch.Tensor,
    max_period: float = 10_000.0,
) -> tuple[torch.Tensor, torch.Tensor]:
    """ONNX-safe interleaved Rotary Position Embedding matching pocket_tts.modules.rope.apply_rope."""
    b, t, h, d = q.shape
    half_d = d // 2
    ds = torch.arange(half_d, device=q.device, dtype=torch.float32)
    freqs = torch.exp(ds * (-math.log(max_period) * 2.0 / float(d)))

    ts = torch.arange(t, device=q.device, dtype=torch.float32) + offset.to(torch.float32).reshape(())
    angles = ts.unsqueeze(-1) * freqs.unsqueeze(0)  # [T, D/2]
    rotr = torch.cos(angles).view(1, t, 1, half_d)
    roti = torch.sin(angles).view(1, t, 1, half_d)

    q_pair = q.view(b, t, h, half_d, 2)
    k_pair = k.view(b, t, h, half_d, 2)
    qr, qi = q_pair[..., 0], q_pair[..., 1]
    kr, ki = k_pair[..., 0], k_pair[..., 1]

    qo = torch.stack([qr * rotr - qi * roti, qr * roti + qi * rotr], dim=-1).view(b, t, h, d)
    ko = torch.stack([kr * rotr - ki * roti, kr * roti + ki * rotr], dim=-1).view(b, t, h, d)
    return qo, ko


class FunctionalLinearAttention(nn.Module):
    """Causal attention with fixed-capacity KV cache [1, max_len, H, D] + int64 offset [1]."""

    def __init__(self, orig_attn: nn.Module, max_len: int = 1000):
        super().__init__()
        self.in_proj = orig_attn.in_proj
        self.out_proj = orig_attn.out_proj
        self.num_heads = int(orig_attn.num_heads)
        self.attn_dim = int(orig_attn.attn_dim)
        self.dim_per_head = int(orig_attn.dim_per_head)
        self.max_period = float(orig_attn.rope.max_period)
        self.max_len = max_len

    def forward(
        self,
        query: torch.Tensor,
        k_cache: torch.Tensor,
        v_cache: torch.Tensor,
        offset: torch.Tensor,
    ) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        b, t, _ = query.shape
        h, d = self.num_heads, self.dim_per_head
        proj = self.in_proj(query)
        q = proj[..., : self.attn_dim].view(b, t, h, d)
        kv = proj[..., self.attn_dim :].view(b, t, 2, h, d)
        k = kv[:, :, 0]
        v = kv[:, :, 1]

        q, k = apply_rope_onnx(q, k, offset, self.max_period)

        pos_q = offset.reshape(1) + torch.arange(t, device=query.device, dtype=torch.long)
        scatter_idx = pos_q.view(1, t, 1, 1).expand(b, t, h, d)
        new_k_cache = torch.scatter(k_cache, 1, scatter_idx, k)
        new_v_cache = torch.scatter(v_cache, 1, scatter_idx, v)

        end_pos = offset.reshape(()) + t
        k_valid = new_k_cache[:, :end_pos, :, :].transpose(1, 2)  # [B, H, end, D]
        v_valid = new_v_cache[:, :end_pos, :, :].transpose(1, 2)
        q_h = q.transpose(1, 2)  # [B, H, T, D]

        scores = torch.matmul(q_h, k_valid.transpose(-2, -1)) * (1.0 / math.sqrt(float(d)))
        pos_k = torch.arange(end_pos, device=query.device, dtype=torch.long).view(1, 1, 1, end_pos)
        causal_mask = pos_k <= pos_q.view(1, 1, t, 1)
        scores = scores.masked_fill(~causal_mask, -1e9)
        attn = torch.softmax(scores, dim=-1)
        out = torch.matmul(attn, v_valid).transpose(1, 2).reshape(b, t, h * d)
        return self.out_proj(out), new_k_cache, new_v_cache


class FunctionalSlidingAttention(nn.Module):
    """Sliding-window causal attention (context=250) with rolling KV cache [1, context, H, D]."""

    def __init__(self, orig_attn: nn.Module):
        super().__init__()
        self.in_proj = orig_attn.in_proj
        self.out_proj = orig_attn.out_proj
        self.num_heads = int(orig_attn.num_heads)
        self.attn_dim = int(orig_attn.attn_dim)
        self.dim_per_head = int(orig_attn.dim_per_head)
        self.context = int(orig_attn.context)
        self.max_period = float(orig_attn.rope.max_period)

    def forward(
        self,
        query: torch.Tensor,
        k_cache: torch.Tensor,
        v_cache: torch.Tensor,
        offset: torch.Tensor,
    ) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        b, t, _ = query.shape
        h, d, ctx = self.num_heads, self.dim_per_head, self.context
        proj = self.in_proj(query)
        q = proj[..., : self.attn_dim].view(b, t, h, d)
        kv = proj[..., self.attn_dim :].view(b, t, 2, h, d)
        k = kv[:, :, 0]
        v = kv[:, :, 1]

        q, k = apply_rope_onnx(q, k, offset, self.max_period)

        k_all = torch.cat([k_cache, k], dim=1)  # [B, ctx + T, H, D]
        v_all = torch.cat([v_cache, v], dim=1)

        offset_scalar = offset.reshape(())
        pos_q = offset_scalar + torch.arange(t, device=query.device, dtype=torch.long)
        pos_k_past = offset_scalar - ctx + torch.arange(ctx, device=query.device, dtype=torch.long)
        pos_k = torch.cat([pos_k_past, pos_q], dim=0)  # [ctx + T]

        q_h = q.transpose(1, 2)
        k_h = k_all.transpose(1, 2)
        v_h = v_all.transpose(1, 2)

        scores = torch.matmul(q_h, k_h.transpose(-2, -1)) * (1.0 / math.sqrt(float(d)))
        pq = pos_q.view(1, 1, t, 1)
        pk = pos_k.view(1, 1, 1, ctx + t)
        delta = pq - pk
        valid_mask = (pk >= 0) & (delta >= 0) & (delta < ctx)
        scores = scores.masked_fill(~valid_mask, -1e9)
        attn = torch.softmax(scores, dim=-1)
        out = torch.matmul(attn, v_h).transpose(1, 2).reshape(b, t, h * d)

        new_k_cache = k_all[:, -ctx:, :, :]
        new_v_cache = v_all[:, -ctx:, :, :]
        return self.out_proj(out), new_k_cache, new_v_cache


class FunctionalStatelessAttention(nn.Module):
    """Dynamic-length stateless causal sliding-window attention for Mimi encoder."""

    def __init__(self, orig_attn: nn.Module):
        super().__init__()
        self.in_proj = orig_attn.in_proj
        self.out_proj = orig_attn.out_proj
        self.num_heads = int(orig_attn.num_heads)
        self.attn_dim = int(orig_attn.attn_dim)
        self.dim_per_head = int(orig_attn.dim_per_head)
        self.context = int(orig_attn.context) if orig_attn.context is not None else None
        self.max_period = float(orig_attn.rope.max_period)

    def forward(self, query: torch.Tensor) -> torch.Tensor:
        b, t, _ = query.shape
        h, d = self.num_heads, self.dim_per_head
        proj = self.in_proj(query)
        q = proj[..., : self.attn_dim].view(b, t, h, d)
        kv = proj[..., self.attn_dim :].view(b, t, 2, h, d)
        k, v = kv[:, :, 0], kv[:, :, 1]
        zero = torch.zeros(1, device=query.device, dtype=torch.long)
        q, k = apply_rope_onnx(q, k, zero, self.max_period)

        q_h, k_h, v_h = q.transpose(1, 2), k.transpose(1, 2), v.transpose(1, 2)
        scale = 1.0 / math.sqrt(float(d))
        if self.context is not None:
            out = _chunked_sliding_attn(q_h, k_h, v_h, self.context, scale)
        else:
            scores = torch.matmul(q_h, k_h.transpose(-2, -1)) * scale
            pos = torch.arange(t, device=query.device, dtype=torch.long)
            delta = pos.view(1, 1, t, 1) - pos.view(1, 1, 1, t)
            scores = scores.masked_fill(~(delta >= 0), -1e9)
            out = torch.matmul(torch.softmax(scores, dim=-1), v_h)
        out = out.transpose(1, 2).reshape(b, t, h * d)
        return self.out_proj(out)
